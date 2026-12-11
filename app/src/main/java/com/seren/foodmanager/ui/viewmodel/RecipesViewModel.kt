package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.repository.RecipeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ordinamento della lista ricette. */
enum class RecipeSort(val label: String) {
    NAME("A-Z"),
    RECENT("Più recenti"),
    MOST_USED("Più usate"),
    RATING("Voto"),
    FASTEST("Più veloci")
}

data class RecipesUiState(
    val recipes: List<Recipe> = emptyList(),
    val filteredRecipes: List<Recipe> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String = "",
    val sort: RecipeSort = RecipeSort.NAME,
    val quickOnly: Boolean = false,         // solo ricette pronte in 30 minuti o meno
    val lastDeleted: Recipe? = null,        // per il pulsante "Annulla" dopo l'eliminazione
    val categories: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val totalToUpdate: Int = 0,
    val updatedCount: Int = 0
)

@HiltViewModel
class RecipesViewModel @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val menuRepository: com.seren.foodmanager.data.repository.MenuRepository,
    private val aiParser: com.seren.foodmanager.data.ai.GeminiRecipeParser,
    private val imageRepository: com.seren.foodmanager.data.repository.ImageRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RecipesUiState())
    val uiState: StateFlow<RecipesUiState> = _uiState.asStateFlow()

    private var loadJob: kotlinx.coroutines.Job? = null

    private var currentFamilyId: String? = null

    fun loadRecipes(familyId: String) {
        currentFamilyId = familyId
        // Sposta nel database le foto rimaste su Firebase Storage (una volta per avvio)
        viewModelScope.launch { imageRepository.migrateStorageImages(familyId) }
        // Evita più ascoltatori Firestore in parallelo se la schermata viene ricreata
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            
            val recipesFlow = recipeRepository.getRecipes(familyId)
            val menuHistoryFlow = menuRepository.getMenuHistory(familyId)
            
            kotlinx.coroutines.flow.combine(recipesFlow, menuHistoryFlow) { recipes, plans ->
                val counts = mutableMapOf<String, Int>()
                plans.forEach { plan ->
                    if (plan.status != com.seren.foodmanager.data.model.WeekStatus.PLANNING) {
                        // Conteggio da liste moderne
                        listOf(plan.breakfastList, plan.snackList, plan.lunchList, plan.dinnerList).forEach { mealMap ->
                            mealMap.values.forEach { slots ->
                                slots.forEach { slot ->
                                    if (slot.recipeId.isNotEmpty()) {
                                        counts[slot.recipeId] = counts.getOrDefault(slot.recipeId, 0) + 1
                                    }
                                }
                            }
                        }
                        // Conteggio da liste legacy (per sicurezza)
                        listOf(plan.breakfastSlots, plan.snackSlots, plan.lunchSlots, plan.dinnerSlots).forEach { slotMap ->
                            slotMap.values.forEach { slot ->
                                if (slot.recipeId.isNotEmpty()) {
                                    counts[slot.recipeId] = counts.getOrDefault(slot.recipeId, 0) + 1
                                }
                            }
                        }
                    }
                }
                recipes.map { it.copy(usageCount = counts.getOrDefault(it.id, 0)) }
            }.collect { recipesWithCounts ->
                val categories = recipesWithCounts.map { it.category }.distinct().sorted()
                _uiState.update { state ->
                    state.copy(
                        recipes = recipesWithCounts,
                        filteredRecipes = applyFilters(recipesWithCounts, state),
                        categories = categories,
                        isLoading = false
                    )
                }
            }
        }
    }

    private fun updateFilters(change: (RecipesUiState) -> RecipesUiState) {
        _uiState.update { old ->
            val s = change(old)
            s.copy(filteredRecipes = applyFilters(s.recipes, s))
        }
    }

    fun setSearch(query: String) = updateFilters { it.copy(searchQuery = query) }

    fun setCategory(category: String) = updateFilters { it.copy(selectedCategory = category) }

    fun setSort(sort: RecipeSort) = updateFilters { it.copy(sort = sort) }

    fun toggleQuickOnly() = updateFilters { it.copy(quickOnly = !it.quickOnly) }

    fun deleteRecipe(recipeId: String) {
        val familyId = currentFamilyId ?: return
        val recipe = _uiState.value.recipes.firstOrNull { it.id == recipeId }
        _uiState.update { it.copy(lastDeleted = recipe) }
        viewModelScope.launch { recipeRepository.deleteRecipe(familyId, recipeId) }
    }

    /** Ripristina l'ultima ricetta eliminata (pulsante "Annulla"). */
    fun undoDelete() {
        val recipe = _uiState.value.lastDeleted ?: return
        _uiState.update { it.copy(lastDeleted = null) }
        viewModelScope.launch { recipeRepository.saveRecipe(recipe) }
    }

    fun clearLastDeleted() {
        _uiState.update { it.copy(lastDeleted = null) }
    }

    private val _isUpdating = MutableStateFlow(false)
    val isUpdating: StateFlow<Boolean> = _isUpdating.asStateFlow()

    fun bulkUpdateNutritionalInfo(familyId: String) {
        viewModelScope.launch {
            _isUpdating.value = true
            
            // Support situational loading if not yet loaded
            if (_uiState.value.recipes.isEmpty()) {
                recipeRepository.getRecipes(familyId).firstOrNull()?.let { directRecipes ->
                    _uiState.update { it.copy(recipes = directRecipes) }
                }
            }
            
            val recipesToProcess = _uiState.value.recipes.filter { recipe ->
                recipe.calories == 0 && recipe.nutritionalIndex == 0
            }
            
            _uiState.update { it.copy(totalToUpdate = recipesToProcess.size, updatedCount = 0) }

            var processed = 0
            recipesToProcess.forEach { recipe ->
                val recipeText = "Nome: ${recipe.name}\n" +
                        "Ingredienti: ${recipe.ingredients.joinToString { "${it.quantity} ${it.unit} ${it.name}" }}\n" +
                        "Istruzioni: ${recipe.instructions}"
                
                aiParser.parseFromText(recipeText).onSuccess { parsed ->
                    val updatedRecipe = recipe.copy(
                        calories = parsed.calories,
                        carbohydrates = parsed.carbohydrates,
                        fats = parsed.fats,
                        proteins = parsed.proteins,
                        nutritionalIndex = parsed.nutritionalIndex
                    )
                    recipeRepository.saveRecipe(updatedRecipe)
                    processed++
                    _uiState.update { it.copy(updatedCount = processed) }
                }
            }
            _isUpdating.value = false
        }
    }

    private fun applyFilters(recipes: List<Recipe>, state: RecipesUiState): List<Recipe> {
        val query = state.searchQuery.trim()
        val category = state.selectedCategory
        val filtered = recipes.filter { recipe ->
            (query.isBlank() ||
                recipe.name.contains(query, ignoreCase = true) ||
                recipe.ingredients.any { it.name.contains(query, ignoreCase = true) }
            ) &&
            (category.isBlank() || recipe.category == category) &&
            (!state.quickOnly || (recipe.prepTimeMinutes in 1..30))
        }
        val byName = compareBy<Recipe, String>(String.CASE_INSENSITIVE_ORDER) { it.name.trim() }
        val comparator = when (state.sort) {
            RecipeSort.NAME -> byName
            RecipeSort.RECENT -> compareByDescending<Recipe> { it.createdAt }.then(byName)
            RecipeSort.MOST_USED -> compareByDescending<Recipe> { it.usageCount }.then(byName)
            RecipeSort.RATING -> compareByDescending<Recipe> { it.rating }.then(byName)
            // Le ricette senza tempo indicato vanno in fondo
            RecipeSort.FASTEST -> compareBy<Recipe> { if (it.prepTimeMinutes > 0) it.prepTimeMinutes else Int.MAX_VALUE }.then(byName)
        }
        return filtered.sortedWith(comparator)
    }
}

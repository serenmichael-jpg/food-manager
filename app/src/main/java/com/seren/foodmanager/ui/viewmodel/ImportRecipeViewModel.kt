package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.ai.GeminiRecipeParser
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.repository.RecipeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class ImportState {
    object Idle : ImportState()
    object Loading : ImportState()
    /** duplicateName: nome della ricetta già presente con lo stesso nome (se c'è). */
    data class Preview(val recipe: Recipe, val duplicateName: String? = null) : ImportState()
    data class Error(val message: String) : ImportState()
    object Saved : ImportState()
}

@HiltViewModel
class ImportRecipeViewModel @Inject constructor(
    private val parser: GeminiRecipeParser,
    private val recipeRepository: RecipeRepository,
    private val settingsRepository: com.seren.foodmanager.data.repository.SettingsRepository,
    private val appLogger: com.seren.foodmanager.utils.AppLogger
) : ViewModel() {

    /** Esegue l'import, registra esito e durata nel log e aggiorna lo stato. */
    private suspend fun runImport(source: String, familyId: String, block: suspend (List<String>) -> Result<Recipe>) {
        _importState.value = ImportState.Loading
        val start = System.currentTimeMillis()
        val existingIngredients = settingsRepository.ingredientsFlow.first()
        val result = block(existingIngredients)
        val params = mutableMapOf<String, Any>(
            "source" to source,
            "success" to result.isSuccess,
            "durationMs" to (System.currentTimeMillis() - start)
        )
        result.exceptionOrNull()?.message?.let { params["error"] = it.take(200) }
        appLogger.logEvent("import_recipe", params)
        _importState.value = result.fold(
            onSuccess = { ImportState.Preview(it, findDuplicate(familyId, it.name)) },
            onFailure = { ImportState.Error(it.message ?: "Errore sconosciuto") }
        )
    }

    /** Cerca nel ricettario una ricetta con lo stesso nome (maiuscole e spazi non contano). */
    private suspend fun findDuplicate(familyId: String, name: String): String? {
        if (familyId.isBlank() || name.isBlank()) return null
        val key = normalizeName(name)
        return runCatching {
            recipeRepository.getRecipes(familyId).first()
                .firstOrNull { normalizeName(it.name) == key }?.name
        }.getOrNull()
    }

    private fun normalizeName(name: String) =
        name.trim().lowercase().replace(Regex("\\s+"), " ")

    private val _importState = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _importState.asStateFlow()

    fun importFromUrl(url: String, familyId: String) {
        if (url.isBlank()) {
            _importState.value = ImportState.Error("Inserisci un URL valido")
            return
        }
        viewModelScope.launch {
            runImport("url", familyId) { existingIngredients -> parser.parseFromUrl(url, existingIngredients) }
        }
    }

    fun importFromText(text: String, familyId: String) {
        if (text.isBlank()) {
            _importState.value = ImportState.Error("Incolla il testo della ricetta")
            return
        }
        viewModelScope.launch {
            runImport("text", familyId) { existingIngredients -> parser.parseFromText(text, existingIngredients) }
        }
    }

    fun importFromImage(bitmap: android.graphics.Bitmap, familyId: String) {
        viewModelScope.launch {
            runImport("image", familyId) { existingIngredients -> parser.parseFromImage(bitmap, existingIngredients) }
        }
    }

    /** Called when user edits the preview before saving */
    fun updatePreview(recipe: Recipe) {
        val duplicate = (_importState.value as? ImportState.Preview)?.duplicateName
        _importState.value = ImportState.Preview(recipe, duplicate)
    }

    fun confirmImport(recipe: Recipe, familyId: String, userId: String) {
        viewModelScope.launch {
            _importState.value = ImportState.Loading
            try {
                // Add any new ingredients to settings
                val currentIngredients = settingsRepository.ingredientsFlow.first()
                recipe.ingredients.forEach { ing ->
                    val cleanName = ing.name.trim().replaceFirstChar { it.uppercase() }
                    if (cleanName.isNotBlank() && !currentIngredients.any { it.equals(cleanName, ignoreCase = true) }) {
                        settingsRepository.addIngredient(cleanName)
                    }
                }
                
                val currentNickname = settingsRepository.nicknameFlow.first()
                val currentName = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName ?: ""
                val authorN = recipe.authorName.ifEmpty { currentName }
                val authorNick = recipe.authorNickname.ifEmpty { currentNickname ?: "" }
                
                val toSave = recipe.copy(
                    familyId = familyId, 
                    createdBy = userId,
                    authorName = authorN,
                    authorNickname = authorNick,
                    createdAt = if (recipe.createdAt == 0L) System.currentTimeMillis() else recipe.createdAt
                )
                // Categoria nuova scritta a mano: la aggiungo all'elenco delle categorie
                val cat = recipe.category.trim()
                if (cat.isNotBlank() && settingsRepository.categoriesFlow.first().none { it.equals(cat, ignoreCase = true) }) {
                    settingsRepository.addCategory(cat)
                }
                recipeRepository.saveRecipe(toSave)
                _importState.value = ImportState.Saved
            } catch (e: Exception) {
                _importState.value = ImportState.Error("Errore salvataggio: ${e.message}")
            }
        }
    }

    fun reset() {
        _importState.value = ImportState.Idle
    }
}

package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.model.WeeklyPlan
import com.seren.foodmanager.data.model.WeekStatus
import com.seren.foodmanager.data.repository.MenuRepository
import com.seren.foodmanager.data.repository.SettingsRepository
import com.seren.foodmanager.data.repository.ShoppingListRepository
import com.seren.foodmanager.data.repository.MenuImportPreview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.time.DayOfWeek
import javax.inject.Inject

data class WeeklyMenuUiState(
    val currentWeek: Int = 0,
    val currentYear: Int = 0,
    val days: List<LocalDate> = emptyList(),
    val plan: WeeklyPlan = WeeklyPlan(),
    val allRecipes: List<com.seren.foodmanager.data.model.Recipe> = emptyList(),
    val isLoading: Boolean = false,
    // recipeId -> date in cui la ricetta compare nei menù (ordinate)
    val recipeHistory: Map<String, List<LocalDate>> = emptyMap(),
    // Anteprima "Aggiungi alla spesa" aperta (null = chiusa)
    val shoppingPreview: ShoppingPreviewState? = null,
    // Proposte dell'IA per i pasti vuoti (null = chiuso)
    val aiSuggest: AiSuggestState? = null
)

data class AiSuggestState(
    val isLoading: Boolean = false,
    val suggestions: List<com.seren.foodmanager.data.ai.MenuSuggestion> = emptyList(),
    val error: String? = null
)

data class ShoppingPreviewState(
    val isLoading: Boolean = false,
    val preview: MenuImportPreview? = null,
    val includeAlreadyAdded: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class WeeklyMenuViewModel @Inject constructor(
    private val menuRepository: MenuRepository,
    private val settingsRepository: SettingsRepository,
    private val shoppingListRepository: ShoppingListRepository,
    private val menuPlanner: com.seren.foodmanager.data.ai.GeminiMenuPlanner
) : ViewModel() {

    // Un giorno qualsiasi della settimana mostrata. Settimana e anno si ricavano da qui,
    // così gli anni con 53 settimane (es. il 2026) funzionano senza saltare nulla.
    private val _anchor = MutableStateFlow<LocalDate?>(null)

    private val _uiState = MutableStateFlow(WeeklyMenuUiState())
    val uiState: StateFlow<WeeklyMenuUiState> = _uiState.asStateFlow()

    private var currentFamilyId: String = ""
    private var initialized = false

    fun init(familyId: String, recipes: List<com.seren.foodmanager.data.model.Recipe>) {
        currentFamilyId = familyId
        _uiState.update { it.copy(allRecipes = recipes) }

        if (!initialized) {
            initialized = true
            _anchor.value = LocalDate.now()
            observePlan()
            observeHistory()
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observePlan() {
        viewModelScope.launch {
            combine(
                _anchor.filterNotNull(), settingsRepository.firstDayOfWeekFlow
            ) { anchor, fday ->
                val weekFields = WeekFields.of(DayOfWeek.of(fday), 4)
                Triple(
                    anchor.get(weekFields.weekOfWeekBasedYear()),
                    anchor.get(weekFields.weekBasedYear()),
                    anchor.with(weekFields.dayOfWeek(), 1)
                )
            }.distinctUntilChanged().collectLatest { (week, year, startDay) ->
                val days = (0..6).map { startDay.plusDays(it.toLong()) }

                _uiState.update { it.copy(currentWeek = week, currentYear = year, days = days, isLoading = true) }
                menuRepository.getWeeklyPlan(currentFamilyId, year, week).collect { plan ->
                    _uiState.update { it.copy(plan = plan ?: WeeklyPlan(), isLoading = false) }
                    // Aggiorna usageCount delle ricette quando la settimana transisce da PLANNING a CURRENT/PAST
                    plan?.let {
                        if (it.status != WeekStatus.PLANNING && !it.usageCountUpdated) {
                            viewModelScope.launch { menuRepository.updateUsageCountsIfNeeded(it) }
                        }
                    }
                }
            }
        }
    }

    /**
     * Legge tutte le settimane salvate per sapere, per ogni ricetta,
     * quante volte è stata messa nel menù e quando l'ultima volta.
     */
    private fun observeHistory() {
        viewModelScope.launch {
            menuRepository.getMenuHistory(currentFamilyId)
                .catch { /* lo storico è solo un aiuto nella scelta: se manca si va avanti */ }
                .collect { plans ->
                    val dates = mutableMapOf<String, MutableList<LocalDate>>()
                    plans.forEach { plan ->
                        plan.allEntries().forEach { (_, date, slot) ->
                            if (slot.recipeId.isNotEmpty()) {
                                runCatching { LocalDate.parse(date) }.getOrNull()?.let {
                                    dates.getOrPut(slot.recipeId) { mutableListOf() }.add(it)
                                }
                            }
                        }
                    }
                    _uiState.update { it.copy(recipeHistory = dates.mapValues { (_, d) -> d.sorted() }) }
                }
        }
    }

    fun nextWeek() { _anchor.value = (_anchor.value ?: LocalDate.now()).plusWeeks(1) }
    fun prevWeek() { _anchor.value = (_anchor.value ?: LocalDate.now()).minusWeeks(1) }

    fun jumpToTab(tabIndex: Int) {
        val today = LocalDate.now()
        _anchor.value = when (tabIndex) {
            0 -> today.minusWeeks(1) // Storico: la UI mostra il calendario
            2 -> today.plusWeeks(1)  // Prossima
            else -> today            // Corrente
        }
    }

    fun jumpToDate(date: LocalDate) {
        _anchor.value = date
    }

    fun moveRecipe(fromDate: LocalDate, fromMeal: String, slot: com.seren.foodmanager.data.model.MealSlot, toDate: LocalDate, toMeal: String, newServings: Int? = null) {
        if (fromDate == toDate && fromMeal == toMeal) return
        viewModelScope.launch {
            runCatching {
                menuRepository.moveRecipe(_uiState.value.plan, fromDate.toString(), fromMeal, slot, toDate.toString(), toMeal, newServings)
            }
        }
    }

    fun updateServings(date: LocalDate, mealType: String, slot: com.seren.foodmanager.data.model.MealSlot, servings: Int) {
        if (servings <= 0 || servings == slot.servings) return
        viewModelScope.launch {
            runCatching {
                menuRepository.updateServings(_uiState.value.plan, date.toString(), mealType, slot, servings)
            }
        }
    }

    // ---------- Riempi i pasti vuoti con l'IA ----------

    /** Pasti attivi e vuoti della settimana mostrata, da oggi in poi. */
    fun emptyMeals(): List<com.seren.foodmanager.data.ai.EmptyMeal> {
        val state = _uiState.value
        val plan = state.plan
        val today = LocalDate.now()
        val meals = buildList {
            if (plan.breakfastEnabled) add("breakfast")
            if (plan.snackEnabled) add("snack")
            if (plan.lunchEnabled) add("lunch")
            if (plan.dinnerEnabled) add("dinner")
        }
        return state.days.filter { !it.isBefore(today) }.flatMap { day ->
            meals.filter { plan.getMealsFor(it, day.toString()).isEmpty() }
                .map { com.seren.foodmanager.data.ai.EmptyMeal(day, it) }
        }
    }

    fun requestAiSuggestions() {
        val state = _uiState.value
        val empty = emptyMeals()
        if (empty.isEmpty()) {
            _uiState.update { it.copy(aiSuggest = AiSuggestState(error = "Non ci sono pasti vuoti da riempire in questa settimana.")) }
            return
        }
        _uiState.update { it.copy(aiSuggest = AiSuggestState(isLoading = true)) }
        viewModelScope.launch {
            val today = LocalDate.now()
            val lastUsed = state.recipeHistory.mapNotNull { (id, dates) ->
                dates.lastOrNull { !it.isAfter(today) }?.let { id to it }
            }.toMap()
            val inWeek = state.plan.allEntries().map { it.third.recipeName }
            val result = menuPlanner.suggest(empty, state.allRecipes, inWeek, lastUsed, today)
            _uiState.update {
                it.copy(aiSuggest = result.fold(
                    onSuccess = { list ->
                        if (list.isEmpty()) AiSuggestState(error = "L'IA non ha trovato ricette adatte. Riprova o aggiungi più ricette.")
                        else AiSuggestState(suggestions = list)
                    },
                    onFailure = { e -> AiSuggestState(error = e.message ?: "Errore sconosciuto") }
                ))
            }
        }
    }

    fun dismissAiSuggestions() {
        _uiState.update { it.copy(aiSuggest = null) }
    }

    fun applyAiSuggestions(chosen: List<com.seren.foodmanager.data.ai.MenuSuggestion>, servings: Int) {
        _uiState.update { it.copy(aiSuggest = null) }
        viewModelScope.launch {
            for (s in chosen) {
                runCatching {
                    menuRepository.assignRecipe(
                        plan = _uiState.value.plan,
                        date = s.date.toString(),
                        mealType = s.mealType,
                        recipeId = s.recipe.id,
                        recipeName = s.recipe.name,
                        servings = servings
                    )
                }
            }
        }
    }

    // ---------- Lista della spesa dal menù ----------

    /** Prepara l'anteprima degli ingredienti dei piatti non ancora portati nella spesa. */
    fun openShoppingPreview(includeAlreadyAdded: Boolean = false) {
        val plan = _uiState.value.plan
        if (plan.id.isEmpty()) return
        _uiState.update { it.copy(shoppingPreview = ShoppingPreviewState(isLoading = true)) }
        viewModelScope.launch {
            try {
                val preview = shoppingListRepository.previewMenuImport(plan.familyId, plan.id, includeAlreadyAdded)
                _uiState.update { it.copy(shoppingPreview = ShoppingPreviewState(preview = preview, includeAlreadyAdded = includeAlreadyAdded)) }
            } catch (e: Exception) {
                _uiState.update { it.copy(shoppingPreview = ShoppingPreviewState(error = "Impossibile leggere il menù: ${e.message}")) }
            }
        }
    }

    fun dismissShoppingPreview() {
        _uiState.update { it.copy(shoppingPreview = null) }
    }

    /** Aggiunge alla spesa solo gli ingredienti scelti. Chiama onDone(true) se è andato a buon fine. */
    fun confirmShoppingImport(selectedNames: Set<String>, userId: String, onDone: (Boolean) -> Unit) {
        val plan = _uiState.value.plan
        val state = _uiState.value.shoppingPreview ?: return
        val preview = state.preview ?: return
        _uiState.update { it.copy(shoppingPreview = state.copy(isLoading = true)) }
        viewModelScope.launch {
            try {
                val ok = shoppingListRepository.confirmMenuImport(
                    familyId = plan.familyId,
                    weekId = plan.id,
                    preview = preview,
                    selectedNames = selectedNames,
                    addedBy = userId,
                    allowAlreadyAdded = state.includeAlreadyAdded
                )
                if (ok) {
                    _uiState.update { it.copy(shoppingPreview = null) }
                    onDone(true)
                } else {
                    _uiState.update {
                        it.copy(shoppingPreview = ShoppingPreviewState(
                            error = "Nel frattempo l'altro telefono ha già aggiunto questi piatti alla spesa. Riapri per vedere cosa manca."
                        ))
                    }
                    onDone(false)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(shoppingPreview = ShoppingPreviewState(error = "Errore durante l'aggiunta: ${e.message}")) }
                onDone(false)
            }
        }
    }

    fun assignRecipe(date: LocalDate, mealType: String, recipeId: String, recipeName: String, servings: Int? = null) {
        viewModelScope.launch {
            menuRepository.assignRecipe(
                plan = _uiState.value.plan,
                date = date.toString(),
                mealType = mealType,
                recipeId = recipeId,
                recipeName = recipeName,
                servings = servings
            )
        }
    }

    fun removeRecipe(date: LocalDate, mealType: String, slot: com.seren.foodmanager.data.model.MealSlot) {
        viewModelScope.launch {
            menuRepository.removeRecipe(
                plan = _uiState.value.plan,
                date = date.toString(),
                mealType = mealType,
                slot = slot
            )
        }
    }
}

package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.model.WeeklyPlan
import com.seren.foodmanager.data.model.WeekStatus
import com.seren.foodmanager.data.repository.MenuRepository
import com.seren.foodmanager.data.repository.SettingsRepository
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
    val isLoading: Boolean = false
)

@HiltViewModel
class WeeklyMenuViewModel @Inject constructor(
    private val menuRepository: MenuRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _week = MutableStateFlow<Int>(1)
    private val _year = MutableStateFlow<Int>(2024)

    private val _uiState = MutableStateFlow(WeeklyMenuUiState())
    val uiState: StateFlow<WeeklyMenuUiState> = _uiState.asStateFlow()

    private var currentFamilyId: String = ""
    private var initialized = false

    fun init(familyId: String, recipes: List<com.seren.foodmanager.data.model.Recipe>) {
        currentFamilyId = familyId
        _uiState.update { it.copy(allRecipes = recipes) }
        
        if (!initialized) {
            initialized = true
            viewModelScope.launch {
                // Initialize week/year with current settings
                val fday = settingsRepository.firstDayOfWeekFlow.first()
                val weekFields = WeekFields.of(DayOfWeek.of(fday), 4)
                val today = LocalDate.now()
                _week.value = today.get(weekFields.weekOfWeekBasedYear())
                _year.value = today.get(weekFields.weekBasedYear())
                
                observePlan()
            }
        }
    }

    private fun observePlan() {
        viewModelScope.launch {
            combine(
                _week, _year, settingsRepository.firstDayOfWeekFlow
            ) { w, y, fday -> Triple(w, y, fday) }.collectLatest { (week, year, fday) ->
                val weekFields = WeekFields.of(DayOfWeek.of(fday), 4)
                val startDay = getStartOfWeek(year, week, weekFields)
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

    fun nextWeek() { _week.value = nextWeekVal(_week.value, _year) }
    fun prevWeek() { _week.value = prevWeekVal(_week.value, _year) }

    fun jumpToTab(tabIndex: Int) {
        viewModelScope.launch {
            val fday = settingsRepository.firstDayOfWeekFlow.first()
            val weekFields = WeekFields.of(DayOfWeek.of(fday), 4)
            
            val today = LocalDate.now()
            val currentWeek = today.get(weekFields.weekOfWeekBasedYear())
            val currentYear = today.get(weekFields.weekBasedYear())
            
            when (tabIndex) {
                0 -> { // Storico
                    // Lasciamo che sia la UI a mostrare il calendario, ma facciamo 
                    // un salto iniziale a settimana - 1 per avere qualcosa nel back.
                    var w = currentWeek - 1
                    var y = currentYear
                    if (w <= 0) {
                        w = 52
                        y -= 1
                    }
                    _week.value = w
                    _year.value = y
                }
                1 -> { // Corrente
                    _week.value = currentWeek
                    _year.value = currentYear
                }
                2 -> { // Prossima
                    var w = currentWeek + 1
                    var y = currentYear
                    if (w > 52) {
                        w = 1
                        y += 1
                    }
                    _week.value = w
                    _year.value = y
                }
            }
        }
    }

    fun jumpToDate(date: LocalDate) {
        viewModelScope.launch {
            val fday = settingsRepository.firstDayOfWeekFlow.first()
            val weekFields = WeekFields.of(DayOfWeek.of(fday), 4)

            val targetWeek = date.get(weekFields.weekOfWeekBasedYear())
            val targetYear = date.get(weekFields.weekBasedYear())
            
            _week.value = targetWeek
            _year.value = targetYear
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

    private fun getStartOfWeek(year: Int, week: Int, weekFields: WeekFields): LocalDate {
        return LocalDate.now()
            .with(weekFields.weekBasedYear(), year.toLong())
            .with(weekFields.weekOfWeekBasedYear(), week.toLong())
            .with(weekFields.dayOfWeek(), 1)
    }

    private fun nextWeekVal(week: Int, yearFlow: MutableStateFlow<Int>): Int {
        return if (week >= 52) { yearFlow.value++; 1 } else week + 1
    }

    private fun prevWeekVal(week: Int, yearFlow: MutableStateFlow<Int>): Int {
        return if (week <= 1) { yearFlow.value--; 52 } else week - 1
    }
}

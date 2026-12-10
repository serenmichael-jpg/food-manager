package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.repository.RecipeRepository
import com.seren.foodmanager.data.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import com.seren.foodmanager.data.model.FamilyGroup
import com.seren.foodmanager.data.repository.FamilyRepository
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val recipeRepository: RecipeRepository,
    private val familyRepository: FamilyRepository
) : ViewModel() {

    val darkMode: StateFlow<Boolean?> = settingsRepository.darkModeFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    private val _familyGroup = MutableStateFlow<FamilyGroup?>(null)
    val familyGroup: StateFlow<FamilyGroup?> = _familyGroup.asStateFlow()

    fun loadFamily(familyId: String) {
        viewModelScope.launch {
            familyRepository.getFamilyById(familyId).collect {
                _familyGroup.value = it
            }
        }
    }

    val nickname: StateFlow<String?> = settingsRepository.nicknameFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    fun setDarkMode(enabled: Boolean?) {
        viewModelScope.launch {
            settingsRepository.setDarkMode(enabled)
        }
    }

    fun setNickname(name: String?) {
        viewModelScope.launch {
            settingsRepository.setNickname(name)
        }
    }

    val showRecipeImage: StateFlow<Boolean> = settingsRepository.showRecipeImageFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val showRecipeCategory: StateFlow<Boolean> = settingsRepository.showRecipeCategoryFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val showRecipePrepTime: StateFlow<Boolean> = settingsRepository.showRecipePrepTimeFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val showRecipeServings: StateFlow<Boolean> = settingsRepository.showRecipeServingsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val showRecipeRating: StateFlow<Boolean> = settingsRepository.showRecipeRatingFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val showRecipeUsageCount: StateFlow<Boolean> = settingsRepository.showRecipeUsageCountFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val showNutritionalIndex: StateFlow<Boolean> = settingsRepository.showNutritionalIndexFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    fun setShowRecipeImage(show: Boolean) { viewModelScope.launch { settingsRepository.setShowRecipeImage(show) } }
    fun setShowRecipeCategory(show: Boolean) { viewModelScope.launch { settingsRepository.setShowRecipeCategory(show) } }
    fun setShowRecipePrepTime(show: Boolean) { viewModelScope.launch { settingsRepository.setShowRecipePrepTime(show) } }
    fun setShowRecipeServings(show: Boolean) { viewModelScope.launch { settingsRepository.setShowRecipeServings(show) } }
    fun setShowRecipeRating(show: Boolean) { viewModelScope.launch { settingsRepository.setShowRecipeRating(show) } }
    fun setShowRecipeUsageCount(show: Boolean) { viewModelScope.launch { settingsRepository.setShowRecipeUsageCount(show) } }
    fun setShowNutritionalIndex(show: Boolean) { viewModelScope.launch { settingsRepository.setShowNutritionalIndex(show) } }

    val defaultMenuServings: StateFlow<Int> = settingsRepository.defaultMenuServingsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 4
    )
    fun setDefaultMenuServings(servings: Int) { viewModelScope.launch { settingsRepository.setDefaultMenuServings(servings) } }

    val breakfastEnabled: StateFlow<Boolean> = settingsRepository.breakfastEnabledFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )
    val snackEnabled: StateFlow<Boolean> = settingsRepository.snackEnabledFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )
    val lunchEnabled: StateFlow<Boolean> = settingsRepository.lunchEnabledFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val dinnerEnabled: StateFlow<Boolean> = settingsRepository.dinnerEnabledFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    fun setBreakfastEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepository.setBreakfastEnabled(enabled) } }
    fun setSnackEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepository.setSnackEnabled(enabled) } }
    fun setLunchEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepository.setLunchEnabled(enabled) } }
    fun setDinnerEnabled(enabled: Boolean) { viewModelScope.launch { settingsRepository.setDinnerEnabled(enabled) } }

    val firstDayOfWeek: StateFlow<Int> = settingsRepository.firstDayOfWeekFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 1
    )

    fun setFirstDayOfWeek(day: Int) {
        if (day in 1..7) {
            viewModelScope.launch { settingsRepository.setFirstDayOfWeek(day) }
        }
    }

    val categories: StateFlow<List<String>> = settingsRepository.categoriesFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    fun addCategory(category: String) {
        viewModelScope.launch {
            if (category.isNotBlank() && !categories.value.contains(category)) {
                settingsRepository.addCategory(category)
            }
        }
    }

    suspend fun removeCategoryIfUnused(category: String, familyId: String): Boolean {
        return try {
            val isUsed = recipeRepository.getRecipes(familyId).first().any { it.category == category }
            if (isUsed) {
                false // Category is in use
            } else {
                settingsRepository.removeCategory(category)
                true // Successfully removed
            }
        } catch (e: Exception) {
            false
        }
    }

    val ingredients: StateFlow<List<String>> = settingsRepository.ingredientsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    fun addIngredient(ingredient: String) {
        viewModelScope.launch {
            if (ingredient.isNotBlank() && !ingredients.value.contains(ingredient)) {
                settingsRepository.addIngredient(ingredient)
            }
        }
    }

    suspend fun removeIngredientIfUnused(ingredient: String, familyId: String): Boolean {
        return try {
            val isUsed = recipeRepository.getRecipes(familyId).first().any { recipe ->
                recipe.ingredients.any { it.name.trim().equals(ingredient.trim(), ignoreCase = true) }
            }
            if (isUsed) {
                false // Ingredient is in use
            } else {
                settingsRepository.removeIngredient(ingredient)
                true // Successfully removed
            }
        } catch (e: Exception) {
            false
        }
    }
}

package com.seren.foodmanager.data.repository

import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val darkModeFlow: Flow<Boolean?>
    val nicknameFlow: Flow<String?>
    
    val showRecipeImageFlow: Flow<Boolean>
    val showRecipeCategoryFlow: Flow<Boolean>
    val showRecipePrepTimeFlow: Flow<Boolean>
    val showRecipeServingsFlow: Flow<Boolean>
    val showRecipeRatingFlow: Flow<Boolean>
    val showRecipeUsageCountFlow: Flow<Boolean>
    val showNutritionalIndexFlow: Flow<Boolean>

    val defaultMenuServingsFlow: Flow<Int>
    suspend fun setDefaultMenuServings(servings: Int)

    val categoriesFlow: Flow<List<String>>
    val ingredientsFlow: Flow<List<String>>

    suspend fun setDarkMode(enabled: Boolean?)
    suspend fun setNickname(nickname: String?)
    
    suspend fun setShowRecipeImage(show: Boolean)
    suspend fun setShowRecipeCategory(show: Boolean)
    suspend fun setShowRecipePrepTime(show: Boolean)
    suspend fun setShowRecipeServings(show: Boolean)
    suspend fun setShowRecipeRating(show: Boolean)
    suspend fun setShowRecipeUsageCount(show: Boolean)
    suspend fun setShowNutritionalIndex(show: Boolean)

    suspend fun addCategory(category: String)
    suspend fun removeCategory(category: String)

    suspend fun addIngredient(ingredient: String)
    suspend fun removeIngredient(ingredient: String)

    val breakfastEnabledFlow: Flow<Boolean>
    val snackEnabledFlow: Flow<Boolean>
    val lunchEnabledFlow: Flow<Boolean>
    val dinnerEnabledFlow: Flow<Boolean>

    fun isBreakfastEnabled(): Boolean
    fun isSnackEnabled(): Boolean
    fun isLunchEnabled(): Boolean
    fun isDinnerEnabled(): Boolean

    suspend fun setBreakfastEnabled(enabled: Boolean)
    suspend fun setSnackEnabled(enabled: Boolean)
    suspend fun setLunchEnabled(enabled: Boolean)
    suspend fun setDinnerEnabled(enabled: Boolean)

    val firstDayOfWeekFlow: Flow<Int>
    fun getFirstDayOfWeek(): Int
    suspend fun setFirstDayOfWeek(day: Int)
}

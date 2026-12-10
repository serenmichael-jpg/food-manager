package com.seren.foodmanager.data.repository.impl

import android.content.Context
import android.content.SharedPreferences
import com.seren.foodmanager.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository {

    private val prefs: SharedPreferences = context.getSharedPreferences("foodmanager_settings", Context.MODE_PRIVATE)

    private val _darkModeFlow = MutableStateFlow<Boolean?>(
        if (prefs.contains("dark_mode")) prefs.getBoolean("dark_mode", false) else null
    )
    override val darkModeFlow: Flow<Boolean?> = _darkModeFlow

    private val _nicknameFlow = MutableStateFlow<String?>(
        prefs.getString("nickname", null)
    )
    override val nicknameFlow: Flow<String?> = _nicknameFlow

    override suspend fun setDarkMode(enabled: Boolean?) {
        if (enabled == null) {
            prefs.edit().remove("dark_mode").apply()
        } else {
            prefs.edit().putBoolean("dark_mode", enabled).apply()
        }
        _darkModeFlow.value = enabled
    }

    override suspend fun setNickname(nickname: String?) {
        if (nickname == null) {
            prefs.edit().remove("nickname").apply()
        } else {
            prefs.edit().putString("nickname", nickname).apply()
        }
        _nicknameFlow.value = nickname
    }

    private val _showRecipeImageFlow = MutableStateFlow(prefs.getBoolean("show_recipe_image", true))
    override val showRecipeImageFlow: Flow<Boolean> = _showRecipeImageFlow

    private val _showRecipeCategoryFlow = MutableStateFlow(prefs.getBoolean("show_recipe_category", true))
    override val showRecipeCategoryFlow: Flow<Boolean> = _showRecipeCategoryFlow

    private val _showRecipePrepTimeFlow = MutableStateFlow(prefs.getBoolean("show_recipe_prep_time", true))
    override val showRecipePrepTimeFlow: Flow<Boolean> = _showRecipePrepTimeFlow

    private val _showRecipeServingsFlow = MutableStateFlow(prefs.getBoolean("show_recipe_servings", true))
    override val showRecipeServingsFlow: Flow<Boolean> = _showRecipeServingsFlow

    private val _showRecipeRatingFlow = MutableStateFlow(prefs.getBoolean("show_recipe_rating", true))
    override val showRecipeRatingFlow: Flow<Boolean> = _showRecipeRatingFlow

    private val _showRecipeUsageCountFlow = MutableStateFlow(prefs.getBoolean("show_recipe_usage_count", true))
    override val showRecipeUsageCountFlow: Flow<Boolean> = _showRecipeUsageCountFlow

    private val _showNutritionalIndexFlow = MutableStateFlow(prefs.getBoolean("show_nutritional_index", true))
    override val showNutritionalIndexFlow: Flow<Boolean> = _showNutritionalIndexFlow

    private val _defaultMenuServingsFlow = MutableStateFlow(prefs.getInt("default_menu_servings", 4))
    override val defaultMenuServingsFlow: Flow<Int> = _defaultMenuServingsFlow

    override suspend fun setDefaultMenuServings(servings: Int) {
        prefs.edit().putInt("default_menu_servings", servings).apply()
        _defaultMenuServingsFlow.value = servings
    }

    override suspend fun setShowRecipeImage(show: Boolean) {
        prefs.edit().putBoolean("show_recipe_image", show).apply()
        _showRecipeImageFlow.value = show
    }

    override suspend fun setShowRecipeCategory(show: Boolean) {
        prefs.edit().putBoolean("show_recipe_category", show).apply()
        _showRecipeCategoryFlow.value = show
    }

    override suspend fun setShowRecipePrepTime(show: Boolean) {
        prefs.edit().putBoolean("show_recipe_prep_time", show).apply()
        _showRecipePrepTimeFlow.value = show
    }

    override suspend fun setShowRecipeServings(show: Boolean) {
        prefs.edit().putBoolean("show_recipe_servings", show).apply()
        _showRecipeServingsFlow.value = show
    }

    override suspend fun setShowRecipeRating(show: Boolean) {
        prefs.edit().putBoolean("show_recipe_rating", show).apply()
        _showRecipeRatingFlow.value = show
    }

    override suspend fun setShowRecipeUsageCount(show: Boolean) {
        prefs.edit().putBoolean("show_recipe_usage_count", show).apply()
        _showRecipeUsageCountFlow.value = show
    }

    override suspend fun setShowNutritionalIndex(show: Boolean) {
        prefs.edit().putBoolean("show_nutritional_index", show).apply()
        _showNutritionalIndexFlow.value = show
    }

    private val defaultCategories = setOf("Antipasti", "Primi", "Secondi", "Contorni", "Dolci", "Pizze", "Zuppe", "Altro")
    private val _categoriesFlow = MutableStateFlow(
        prefs.getStringSet("categories", defaultCategories)?.toList()?.sorted() ?: defaultCategories.toList().sorted()
    )
    override val categoriesFlow: Flow<List<String>> = _categoriesFlow

    override suspend fun addCategory(category: String) {
        val currentCategories = prefs.getStringSet("categories", defaultCategories) ?: defaultCategories
        val newCategories = currentCategories.toMutableSet().apply { add(category) }
        prefs.edit().putStringSet("categories", newCategories).apply()
        _categoriesFlow.value = newCategories.toList().sorted()
    }

    override suspend fun removeCategory(category: String) {
        val currentCategories = prefs.getStringSet("categories", defaultCategories) ?: defaultCategories
        val newCategories = currentCategories.toMutableSet().apply { remove(category) }
        prefs.edit().putStringSet("categories", newCategories).apply()
        _categoriesFlow.value = newCategories.toList().sorted()
    }

    private val defaultIngredients = setOf("Sale", "Olio extravergine d'oliva", "Pepe", "Burro", "Zucchero", "Aglio", "Cipolla", "Uova", "Latte", "Farina")
    private val _ingredientsFlow = MutableStateFlow(
        prefs.getStringSet("ingredients", defaultIngredients)?.toList()?.sorted() ?: defaultIngredients.toList().sorted()
    )
    override val ingredientsFlow: Flow<List<String>> = _ingredientsFlow

    override suspend fun addIngredient(ingredient: String) {
        val currentIngredients = prefs.getStringSet("ingredients", defaultIngredients) ?: defaultIngredients
        val newIngredients = currentIngredients.toMutableSet().apply { add(ingredient) }
        prefs.edit().putStringSet("ingredients", newIngredients).apply()
        _ingredientsFlow.value = newIngredients.toList().sorted()
    }

    override suspend fun removeIngredient(ingredient: String) {
        val currentIngredients = prefs.getStringSet("ingredients", defaultIngredients) ?: defaultIngredients
        val newIngredients = currentIngredients.toMutableSet().apply { remove(ingredient) }
        prefs.edit().putStringSet("ingredients", newIngredients).apply()
        _ingredientsFlow.value = newIngredients.toList().sorted()
    }

    private val _breakfastEnabledFlow = MutableStateFlow(prefs.getBoolean("breakfast_enabled", false))
    override val breakfastEnabledFlow: Flow<Boolean> = _breakfastEnabledFlow
    override fun isBreakfastEnabled(): Boolean = prefs.getBoolean("breakfast_enabled", false)
    override suspend fun setBreakfastEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("breakfast_enabled", enabled).apply()
        _breakfastEnabledFlow.value = enabled
    }

    private val _snackEnabledFlow = MutableStateFlow(prefs.getBoolean("snack_enabled", false))
    override val snackEnabledFlow: Flow<Boolean> = _snackEnabledFlow
    override fun isSnackEnabled(): Boolean = prefs.getBoolean("snack_enabled", false)
    override suspend fun setSnackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("snack_enabled", enabled).apply()
        _snackEnabledFlow.value = enabled
    }

    private val _lunchEnabledFlow = MutableStateFlow(prefs.getBoolean("lunch_enabled", true))
    override val lunchEnabledFlow: Flow<Boolean> = _lunchEnabledFlow
    override fun isLunchEnabled(): Boolean = prefs.getBoolean("lunch_enabled", true)
    override suspend fun setLunchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("lunch_enabled", enabled).apply()
        _lunchEnabledFlow.value = enabled
    }

    private val _dinnerEnabledFlow = MutableStateFlow(prefs.getBoolean("dinner_enabled", true))
    override val dinnerEnabledFlow: Flow<Boolean> = _dinnerEnabledFlow
    override fun isDinnerEnabled(): Boolean = prefs.getBoolean("dinner_enabled", true)
    override suspend fun setDinnerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("dinner_enabled", enabled).apply()
        _dinnerEnabledFlow.value = enabled
    }

    // Default to Monday (1)
    private val _firstDayOfWeekFlow = MutableStateFlow(prefs.getInt("first_day_of_week", 1))
    override val firstDayOfWeekFlow: Flow<Int> = _firstDayOfWeekFlow
    override fun getFirstDayOfWeek(): Int = prefs.getInt("first_day_of_week", 1)
    override suspend fun setFirstDayOfWeek(day: Int) {
        prefs.edit().putInt("first_day_of_week", day).apply()
        _firstDayOfWeekFlow.value = day
    }
}

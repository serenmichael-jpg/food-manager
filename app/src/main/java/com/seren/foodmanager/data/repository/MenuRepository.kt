package com.seren.foodmanager.data.repository

import com.seren.foodmanager.data.model.WeeklyPlan
import kotlinx.coroutines.flow.Flow

interface MenuRepository {
    fun getWeeklyPlan(familyId: String, year: Int, weekNumber: Int): Flow<WeeklyPlan?>
    fun getMenuHistory(familyId: String): Flow<List<WeeklyPlan>>
    suspend fun saveWeeklyPlan(plan: WeeklyPlan)
    suspend fun assignRecipe(plan: WeeklyPlan, date: String, mealType: String, recipeId: String, recipeName: String, servings: Int? = null)
    suspend fun removeRecipe(plan: WeeklyPlan, date: String, mealType: String, slot: com.seren.foodmanager.data.model.MealSlot)
    suspend fun updateUsageCountsIfNeeded(plan: WeeklyPlan)
}

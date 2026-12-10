package com.seren.foodmanager.data.repository

import com.seren.foodmanager.data.model.Recipe
import kotlinx.coroutines.flow.Flow

interface RecipeRepository {
    fun getRecipes(familyId: String): Flow<List<Recipe>>
    fun getRecipe(familyId: String, id: String): Flow<Recipe?>
    suspend fun saveRecipe(recipe: Recipe)
    suspend fun deleteRecipe(familyId: String, id: String)
}

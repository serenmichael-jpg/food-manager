package com.seren.foodmanager.data.repository

import com.seren.foodmanager.data.model.ShoppingItem
import kotlinx.coroutines.flow.Flow

interface ShoppingListRepository {
    fun getShoppingList(familyId: String): Flow<List<ShoppingItem>>
    suspend fun addItem(item: ShoppingItem)
    suspend fun toggleItem(familyId: String, itemId: String, checked: Boolean)
    suspend fun deleteItem(familyId: String, itemId: String)
    suspend fun clearCheckedItems(familyId: String)
    suspend fun addItemsFromRecipe(familyId: String, recipe: com.seren.foodmanager.data.model.Recipe, addedBy: String)
    suspend fun addItemsFromMenu(familyId: String, weekId: String, addedBy: String)
    suspend fun updateItem(item: ShoppingItem)
}

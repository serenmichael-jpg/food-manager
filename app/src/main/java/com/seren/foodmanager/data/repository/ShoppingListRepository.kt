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
    /** Ingredienti dei piatti del menù non ancora portati nella spesa (o di tutti, se includeAlreadyAdded). */
    suspend fun previewMenuImport(familyId: String, weekId: String, includeAlreadyAdded: Boolean): MenuImportPreview
    /**
     * Aggiunge alla spesa gli ingredienti scelti dell'anteprima e segna i piatti come "già in lista".
     * Restituisce false se nel frattempo un altro telefono li aveva già aggiunti (non aggiunge nulla).
     */
    suspend fun confirmMenuImport(
        familyId: String, weekId: String, preview: MenuImportPreview,
        selectedNames: Set<String>, addedBy: String, allowAlreadyAdded: Boolean
    ): Boolean
    suspend fun updateItem(item: ShoppingItem)
}

/** Una riga dell'anteprima: ingrediente (nome normalizzato in key), quantità totale e piatti da cui viene. */
data class MenuImportItem(
    val key: String,
    val name: String,
    val quantity: String,
    val recipes: List<String>
)

data class MenuImportPreview(
    val items: List<MenuImportItem> = emptyList(),
    val ingredients: List<com.seren.foodmanager.data.model.RecipeIngredient> = emptyList(),
    val slotKeys: List<String> = emptyList(),
    val dishCount: Int = 0,
    val alreadyAddedCount: Int = 0
)

package com.seren.foodmanager.data.repository.impl

import com.google.firebase.firestore.FirebaseFirestore
import com.seren.foodmanager.data.model.ItemSource
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.model.ShoppingItem
import com.seren.foodmanager.data.repository.ShoppingListRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.seren.foodmanager.data.repository.SettingsRepository
import com.seren.foodmanager.utils.NotificationHelper
import com.seren.foodmanager.utils.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull

class ShoppingListRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val settingsRepository: SettingsRepository,
    private val appLogger: AppLogger,
    @ApplicationContext private val context: Context
) : ShoppingListRepository {

    private suspend fun triggerNotification(familyId: String) {
        val user = auth.currentUser ?: return
        val nick = settingsRepository.nicknameFlow.firstOrNull()
        val name = nick?.takeIf { it.isNotBlank() } ?: user.displayName ?: "Utente"
        NotificationHelper.scheduleShoppingNotification(context, familyId, user.uid, name)
    }

    private fun listCollection(familyId: String) =
        firestore.collection("families").document(familyId).collection("shoppingList")

    override fun getShoppingList(familyId: String): Flow<List<ShoppingItem>> = callbackFlow {
        val listener = listCollection(familyId)
            .orderBy("category")
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val items = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(ShoppingItem::class.java)?.copy(id = doc.id)
                } ?: emptyList()
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    override suspend fun addItem(item: ShoppingItem) {
        val id = item.id.ifEmpty { UUID.randomUUID().toString() }
        val toSave = item.copy(id = id, createdAt = System.currentTimeMillis())
        listCollection(item.familyId).document(id).set(toSave).await()
        appLogger.logEvent("add_shopping_item", mapOf("itemName" to item.name, "source" to item.source.name))
        triggerNotification(item.familyId)
    }

    override suspend fun toggleItem(familyId: String, itemId: String, checked: Boolean) {
        listCollection(familyId).document(itemId).update("checked", checked).await()
    }

    override suspend fun deleteItem(familyId: String, itemId: String) {
        listCollection(familyId).document(itemId).delete().await()
        triggerNotification(familyId)
    }

    override suspend fun clearCheckedItems(familyId: String) {
        val checked = listCollection(familyId)
            .whereEqualTo("checked", true)
            .get().await()
        val batch = firestore.batch()
        checked.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
        appLogger.logEvent("clear_checked_shopping_items", mapOf("count" to checked.documents.size))
        triggerNotification(familyId)
    }

    /**
     * Returns all shopping items that are active (not checked AND not archived).
     * NOTE: Firestore cannot filter on two inequality fields at once, so we filter
     * archived=false on the client side after querying checked=false.
     */
    private suspend fun getExistingUncheckedItems(familyId: String): List<ShoppingItem> {
        val snapshot = listCollection(familyId)
            .whereEqualTo("checked", false)
            .whereEqualTo("archived", false)
            .get().await()
        return snapshot.documents.mapNotNull { doc ->
            doc.toObject(ShoppingItem::class.java)?.copy(id = doc.id)
        }
    }

    private suspend fun addOrUpdateIngredients(
        familyId: String,
        ingredients: List<com.seren.foodmanager.data.model.RecipeIngredient>,
        addedBy: String,
        source: ItemSource,
        recipeRef: String
    ) {
        if (ingredients.isEmpty()) return

        val existingItems = getExistingUncheckedItems(familyId)
        // Map by normalized name → existing item
        val existingItemMap = existingItems.associateBy { it.name.trim().lowercase() }.toMutableMap()

        // Group incoming ingredients by normalized name, summing quantities
        val incomingGrouped = ingredients
            .filter { it.name.isNotBlank() }
            .groupBy { it.name.trim().lowercase() }

        // Firestore batch limit is 500 writes — split if needed
        val writes = mutableListOf<Pair<String, ShoppingItem>>() // docId → item

        for ((nameLower, ingrList) in incomingGrouped) {
            val combinedIncomingQty = com.seren.foodmanager.utils.IngredientMerger.combineQuantities(
                ingrList.map { "${it.quantity} ${it.unit}".trim() }
            )

            val existing = existingItemMap[nameLower]
            if (existing != null) {
                // Merge quantities into the existing active item
                val newQty = com.seren.foodmanager.utils.IngredientMerger.combineQuantities(
                    listOf(existing.quantity, combinedIncomingQty)
                )
                val updatedItem = existing.copy(
                    quantity = newQty,
                    // Preserve MANUAL source; otherwise use the new source
                    source = if (existing.source == ItemSource.MANUAL) existing.source else source
                )
                writes.add(existing.id to updatedItem)
            } else {
                // Create a new item — use the original casing from the first entry
                val displayName = ingrList.first().name.trim()
                val id = UUID.randomUUID().toString()
                val item = ShoppingItem(
                    id = id,
                    familyId = familyId,
                    name = displayName,
                    quantity = combinedIncomingQty,
                    category = "Altro",
                    addedBy = addedBy,
                    source = source,
                    recipeRef = recipeRef,
                    createdAt = System.currentTimeMillis()
                )
                writes.add(id to item)
            }
        }

        // Commit in chunks of 500 to respect Firestore batch limits
        writes.chunked(490).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { (docId, item) ->
                batch.set(listCollection(familyId).document(docId), item)
            }
            batch.commit().await()
        }

        if (writes.isNotEmpty()) triggerNotification(familyId)
    }

    override suspend fun addItemsFromRecipe(familyId: String, recipe: Recipe, addedBy: String) {
        addOrUpdateIngredients(familyId, recipe.ingredients, addedBy, ItemSource.FROM_RECIPE, recipe.id)
    }

    override suspend fun addItemsFromMenu(familyId: String, weekId: String, addedBy: String) {
        val menuDoc = firestore.collection("families").document(familyId)
            .collection("weeklyMenus").document(weekId).get().await()
        val plan = menuDoc.toObject(com.seren.foodmanager.data.model.WeeklyPlan::class.java) ?: return

        val allSlots = plan.lunchSlots.values + plan.dinnerSlots.values + plan.breakfastSlots.values + plan.snackSlots.values +
                       plan.lunchList.values.flatten() + plan.dinnerList.values.flatten() + 
                       plan.breakfastList.values.flatten() + plan.snackList.values.flatten()
        val recipeIds = allSlots.map { it.recipeId }.filter { it.isNotEmpty() }.distinct()

        val recipesMap = recipeIds.mapNotNull { recipeId ->
            val recipe = firestore.collection("families").document(familyId)
                .collection("recipes").document(recipeId).get().await()
                .toObject(Recipe::class.java)?.copy(id = recipeId)
            if (recipe != null) recipeId to recipe else null
        }.toMap()

        val allIngredients = mutableListOf<com.seren.foodmanager.data.model.RecipeIngredient>()
        for (slot in allSlots) {
            val recipe = recipesMap[slot.recipeId] ?: continue
            val scaledIngredients = if (slot.servings != null && recipe.servings > 0) {
                val targetServings = slot.servings
                val recipeServings = recipe.servings
                if (targetServings != recipeServings && targetServings > 0) {
                    recipe.ingredients.map { ing ->
                        val newQty = com.seren.foodmanager.utils.IngredientScaling.scaleQuantity(ing.quantity, recipeServings, targetServings)
                        ing.copy(quantity = newQty)
                    }
                } else recipe.ingredients
            } else {
                recipe.ingredients
            }
            allIngredients.addAll(scaledIngredients)
        }
        
        addOrUpdateIngredients(familyId, allIngredients, addedBy, ItemSource.FROM_MENU, "")
    }

    override suspend fun updateItem(item: ShoppingItem) {
        listCollection(item.familyId).document(item.id).set(item).await()
        triggerNotification(item.familyId)
    }
}

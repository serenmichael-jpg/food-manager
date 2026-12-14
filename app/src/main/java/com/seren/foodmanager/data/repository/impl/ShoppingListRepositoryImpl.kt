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
import com.seren.foodmanager.utils.ShoppingNotificationBatcher
import com.seren.foodmanager.utils.ShoppingNotificationBatcher.Change
import com.google.firebase.firestore.Source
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

    /** Mette le modifiche in coda: la famiglia riceve un'unica notifica ogni 5 minuti. */
    private suspend fun triggerNotification(familyId: String, changes: List<ShoppingNotificationBatcher.Entry>) {
        if (changes.isEmpty()) return
        val user = auth.currentUser ?: return
        val nick = settingsRepository.nicknameFlow.firstOrNull()
        val name = nick?.takeIf { it.isNotBlank() } ?: user.displayName ?: "Utente"
        try {
            ShoppingNotificationBatcher.record(context, familyId, user.uid, name, changes)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun change(name: String, change: ShoppingNotificationBatcher.Change) =
        listOf(ShoppingNotificationBatcher.Entry(name, change))

    /** Stato attuale dell'articolo dalla cache locale (la lista è già in ascolto, quindi è aggiornata). */
    private suspend fun cachedItem(familyId: String, itemId: String): ShoppingItem? = try {
        listCollection(familyId).document(itemId).get(Source.CACHE).await().toObject(ShoppingItem::class.java)
    } catch (e: Exception) {
        null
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
        triggerNotification(item.familyId, change(item.name, Change.ADDED))
    }

    override suspend fun toggleItem(familyId: String, itemId: String, checked: Boolean) {
        listCollection(familyId).document(itemId).update("checked", checked).await()
    }

    override suspend fun deleteItem(familyId: String, itemId: String) {
        val before = cachedItem(familyId, itemId)
        listCollection(familyId).document(itemId).delete().await()
        // Pulizia dei Recenti (articoli archiviati): non interessa all'altro, niente notifica
        if (before != null && !before.archived) triggerNotification(familyId, change(before.name, Change.REMOVED))
    }

    override suspend fun clearCheckedItems(familyId: String) {
        val checked = listCollection(familyId)
            .whereEqualTo("checked", true)
            .get().await()
        val batch = firestore.batch()
        checked.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
        appLogger.logEvent("clear_checked_shopping_items", mapOf("count" to checked.documents.size))
        triggerNotification(familyId, checked.documents.mapNotNull { doc ->
            doc.getString("name")?.takeIf { doc.getBoolean("archived") != true }
                ?.let { ShoppingNotificationBatcher.Entry(it, Change.REMOVED) }
        })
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

        if (writes.isNotEmpty()) {
            triggerNotification(familyId, writes.map { ShoppingNotificationBatcher.Entry(it.second.name, Change.ADDED) })
        }
    }

    override suspend fun addItemsFromRecipe(familyId: String, recipe: Recipe, addedBy: String) {
        addOrUpdateIngredients(familyId, recipe.ingredients, addedBy, ItemSource.FROM_RECIPE, recipe.id)
    }

    override suspend fun previewMenuImport(
        familyId: String, weekId: String, includeAlreadyAdded: Boolean
    ): com.seren.foodmanager.data.repository.MenuImportPreview {
        val menuDoc = firestore.collection("families").document(familyId)
            .collection("weeklyMenus").document(weekId).get().await()
        val plan = menuDoc.toObject(com.seren.foodmanager.data.model.WeeklyPlan::class.java)
            ?: return com.seren.foodmanager.data.repository.MenuImportPreview()

        val added = plan.shoppingAddedKeys.toSet()
        val withRecipe = plan.allEntries().filter { it.third.recipeId.isNotEmpty() }
        val pending = withRecipe.filter { (type, date, slot) ->
            includeAlreadyAdded || com.seren.foodmanager.data.model.WeeklyPlan.slotKey(type, date, slot) !in added
        }

        val recipeIds = pending.map { it.third.recipeId }.distinct()
        val recipesMap = recipeIds.mapNotNull { recipeId ->
            val recipe = firestore.collection("families").document(familyId)
                .collection("recipes").document(recipeId).get().await()
                .toObject(Recipe::class.java)?.copy(id = recipeId)
            if (recipe != null) recipeId to recipe else null
        }.toMap()

        // Ingredienti (riscalati sulle porzioni) con il nome del piatto da cui arrivano
        val ingredientsWithDish = mutableListOf<Pair<com.seren.foodmanager.data.model.RecipeIngredient, String>>()
        for ((_, _, slot) in pending) {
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
            scaledIngredients.filter { it.name.isNotBlank() }.forEach { ingredientsWithDish.add(it to recipe.name) }
        }

        val items = ingredientsWithDish
            .groupBy { it.first.name.trim().lowercase() }
            .map { (key, list) ->
                com.seren.foodmanager.data.repository.MenuImportItem(
                    key = key,
                    name = list.first().first.name.trim(),
                    quantity = com.seren.foodmanager.utils.IngredientMerger.combineQuantities(
                        list.map { "${it.first.quantity} ${it.first.unit}".trim() }
                    ),
                    recipes = list.map { it.second }.distinct()
                )
            }
            .sortedBy { it.name.lowercase() }

        return com.seren.foodmanager.data.repository.MenuImportPreview(
            items = items,
            ingredients = ingredientsWithDish.map { it.first },
            slotKeys = pending.map { (type, date, slot) -> com.seren.foodmanager.data.model.WeeklyPlan.slotKey(type, date, slot) }.distinct(),
            dishCount = pending.size,
            alreadyAddedCount = withRecipe.size - pending.size
        )
    }

    override suspend fun confirmMenuImport(
        familyId: String, weekId: String,
        preview: com.seren.foodmanager.data.repository.MenuImportPreview,
        selectedNames: Set<String>, addedBy: String, allowAlreadyAdded: Boolean
    ): Boolean {
        if (preview.slotKeys.isEmpty()) return true
        val menuRef = firestore.collection("families").document(familyId)
            .collection("weeklyMenus").document(weekId)

        // Prima "prenota" i piatti sul menù in modo atomico: se l'altro telefono
        // li ha appena aggiunti, ci fermiamo e non raddoppiamo le quantità.
        val claimed = firestore.runTransaction { tx ->
            val snap = tx.get(menuRef)
            @Suppress("UNCHECKED_CAST")
            val already = (snap.get("shoppingAddedKeys") as? List<String>).orEmpty().toSet()
            if (!allowAlreadyAdded && preview.slotKeys.any { it in already }) {
                false
            } else {
                tx.update(menuRef, "shoppingAddedKeys",
                    com.google.firebase.firestore.FieldValue.arrayUnion(*preview.slotKeys.toTypedArray()))
                true
            }
        }.await()
        if (!claimed) return false

        val chosen = preview.ingredients.filter { it.name.trim().lowercase() in selectedNames }
        try {
            addOrUpdateIngredients(familyId, chosen, addedBy, ItemSource.FROM_MENU, "")
        } catch (e: Exception) {
            // Annulla la prenotazione così si può riprovare
            runCatching {
                menuRef.update("shoppingAddedKeys",
                    com.google.firebase.firestore.FieldValue.arrayRemove(*preview.slotKeys.toTypedArray())).await()
            }
            throw e
        }
        return true
    }

    override suspend fun updateItem(item: ShoppingItem) {
        val before = cachedItem(item.familyId, item.id)
        listCollection(item.familyId).document(item.id).set(item).await()
        val what = when {
            before == null -> if (item.archived) null else Change.EDITED
            !before.archived && item.archived -> Change.BOUGHT          // tocco = comprato (va nei Recenti)
            before.archived && !item.archived -> Change.ADDED           // rimesso in lista da Recenti / Annulla
            item.archived -> null                                        // modifiche dentro i Recenti
            !before.checked && item.checked -> Change.BOUGHT
            before.checked && !item.checked -> Change.ADDED
            before.name != item.name || before.quantity != item.quantity || before.category != item.category -> Change.EDITED
            else -> null
        }
        if (what != null) triggerNotification(item.familyId, change(item.name, what))
    }
}

package com.seren.foodmanager.data.repository.impl

import com.google.firebase.firestore.FirebaseFirestore
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.repository.RecipeRepository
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

class RecipeRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val settingsRepository: SettingsRepository,
    private val appLogger: AppLogger,
    @ApplicationContext private val context: Context
) : RecipeRepository {

    private suspend fun triggerNotification(familyId: String) {
        val user = auth.currentUser ?: return
        val nick = settingsRepository.nicknameFlow.firstOrNull()
        val name = nick?.takeIf { it.isNotBlank() } ?: user.displayName ?: "Utente"
        NotificationHelper.scheduleRecipeNotification(context, familyId, user.uid, name)
    }

    private fun familyCollection(familyId: String) =
        firestore.collection("families").document(familyId).collection("recipes")

    override fun getRecipes(familyId: String): Flow<List<Recipe>> = callbackFlow {
        val listener = familyCollection(familyId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val recipes = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(Recipe::class.java)?.copy(id = doc.id)
                } ?: emptyList()
                trySend(recipes)
            }
        awaitClose { listener.remove() }
    }

    override fun getRecipe(id: String): Flow<Recipe?> = callbackFlow {
        // We need familyId to build the path — in practice called with full path query
        // Using collectionGroup for single recipe fetch
        val listener = firestore.collectionGroup("recipes")
            .whereEqualTo("id", id)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val recipe = snapshot?.documents?.firstOrNull()?.let { doc ->
                    doc.toObject(Recipe::class.java)?.copy(id = doc.id)
                }
                trySend(recipe)
            }
        awaitClose { listener.remove() }
    }

    override suspend fun saveRecipe(recipe: Recipe) {
        val isNew = recipe.id.isEmpty()
        val id = recipe.id.ifEmpty { UUID.randomUUID().toString() }
        val toSave = recipe.copy(id = id)
        familyCollection(recipe.familyId).document(id).set(toSave).await()
        appLogger.logEvent("save_recipe", mapOf("recipeId" to id, "recipeName" to recipe.name, "isNew" to isNew))
        if (isNew) {
            triggerNotification(recipe.familyId)
        }
    }

    override suspend fun deleteRecipe(id: String) {
        // Query across all families (in practice app always has familyId in scope)
        val docs = firestore.collectionGroup("recipes")
            .whereEqualTo("id", id)
            .get().await()
        appLogger.logEvent("delete_recipe", mapOf("recipeId" to id))
        docs.documents.forEach { it.reference.delete().await() }
    }
}

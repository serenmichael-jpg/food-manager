package com.seren.foodmanager.data.repository.impl

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.seren.foodmanager.data.repository.ImageRepository
import com.seren.foodmanager.utils.CameraImageHelper
import com.seren.foodmanager.utils.RecipeImage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ImageRepositoryImpl @Inject constructor(
    private val storage: FirebaseStorage,
    private val firestore: FirebaseFirestore,
    @ApplicationContext private val context: Context
) : ImageRepository {

    private val migrationMutex = Mutex()
    private val migratedFamilies = mutableSetOf<String>()

    override suspend fun uploadRecipeImage(recipeId: String, uri: Uri): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val bitmap = CameraImageHelper.getBitmapFromUri(context, uri)
                    ?: error("Impossibile leggere la foto selezionata")
                RecipeImage.encode(bitmap)
            }
        }

    override suspend fun migrateStorageImages(familyId: String) {
        if (familyId.isBlank()) return
        migrationMutex.withLock {
            if (familyId in migratedFamilies) return
            val docs = try {
                firestore.collection("families").document(familyId)
                    .collection("recipes").get().await().documents
            } catch (e: Exception) {
                Log.w(TAG, "Lettura ricette fallita", e)
                return
            }
            var pending = 0
            for (doc in docs) {
                val url = doc.getString("imageUrl").orEmpty()
                if (!RecipeImage.isFirebaseStorage(url)) continue
                try {
                    val bytes = storage.getReferenceFromUrl(url).getBytes(MAX_DOWNLOAD).await()
                    val encoded = withContext(Dispatchers.Default) { RecipeImage.encode(bytes) }
                    if (encoded != null) {
                        doc.reference.update("imageUrl", encoded).await()
                    } else pending++
                } catch (e: Exception) {
                    // Storage bloccato (402) o file mancante: riproveremo al prossimo avvio.
                    Log.w(TAG, "Foto non migrata per ${doc.id}: ${e.message}")
                    pending++
                }
            }
            if (pending == 0) migratedFamilies += familyId
        }
    }

    private companion object {
        const val TAG = "ImageRepository"
        const val MAX_DOWNLOAD = 15L * 1024 * 1024
    }
}

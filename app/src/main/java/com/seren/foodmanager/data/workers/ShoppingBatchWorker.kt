package com.seren.foodmanager.data.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import com.seren.foodmanager.utils.ShoppingNotificationBatcher
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.tasks.await
import java.util.UUID

/** Allo scadere della finestra di 5 minuti manda una sola notifica con tutte le modifiche alla spesa. */
@HiltWorker
class ShoppingBatchWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val firestore: FirebaseFirestore
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val pending = ShoppingNotificationBatcher.take(context) ?: return Result.success()
        val message = ShoppingNotificationBatcher.buildMessage(pending) ?: return Result.success()
        return try {
            val docId = UUID.randomUUID().toString()
            firestore.collection("families").document(pending.familyId)
                .collection("notifications").document(docId)
                .set(
                    mapOf(
                        "id" to docId,
                        "familyId" to pending.familyId,
                        "userId" to pending.userId,
                        "userName" to pending.userName,
                        "message" to message,
                        "type" to "SHOPPING",
                        "timestamp" to System.currentTimeMillis()
                    )
                ).await()
            Result.success()
        } catch (e: Exception) {
            ShoppingNotificationBatcher.restore(context, pending)
            Result.retry()
        }
    }
}

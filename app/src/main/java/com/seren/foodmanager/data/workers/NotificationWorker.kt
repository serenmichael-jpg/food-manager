package com.seren.foodmanager.data.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.tasks.await
import java.util.UUID

@HiltWorker
class NotificationWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val firestore: FirebaseFirestore
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val familyId = inputData.getString("familyId") ?: return Result.failure()
        val userId = inputData.getString("userId") ?: return Result.failure()
        val userName = inputData.getString("userName") ?: return Result.failure()
        val type = inputData.getString("type") ?: return Result.failure()

        try {
            val message = when (type) {
                "MENU" -> "$userName ha modificato il menù della prossima settimana"
                "RECIPE" -> "$userName ha aggiunto una nuova ricetta"
                "SHOPPING" -> "$userName ha aggiunto o rimosso ingredienti dalla lista della spesa"
                else -> return Result.failure()
            }

            val docId = UUID.randomUUID().toString()
            val notificationData = mapOf(
                "id" to docId,
                "familyId" to familyId,
                "userId" to userId,
                "userName" to userName,
                "message" to message,
                "type" to type,
                "timestamp" to System.currentTimeMillis()
            )

            firestore.collection("families")
                .document(familyId)
                .collection("notifications")
                .document(docId)
                .set(notificationData)
                .await()

            return Result.success()
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.retry()
        }
    }
}

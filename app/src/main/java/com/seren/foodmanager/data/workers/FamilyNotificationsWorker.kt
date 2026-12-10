package com.seren.foodmanager.data.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.seren.foodmanager.data.repository.FamilyRepository
import com.seren.foodmanager.utils.FamilyNotifier
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Controlla ogni 15 minuti, anche ad app chiusa, se l'altro ha modificato ricette, spesa o menù. */
@HiltWorker
class FamilyNotificationsWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val familyRepository: FamilyRepository
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val user = auth.currentUser ?: return Result.success()
        val familyId = withTimeoutOrNull(20_000) {
            familyRepository.getFamilyGroup(user.uid).firstOrNull()?.id
        }
        if (familyId.isNullOrEmpty()) return Result.success()

        return try {
            val since = FamilyNotifier.lastSeen(context)
            val docs = firestore.collection("families").document(familyId)
                .collection("notifications")
                .whereGreaterThan("timestamp", since)
                .orderBy("timestamp", Query.Direction.ASCENDING)
                .get().await().documents
            docs.forEach { doc ->
                val ts = doc.getLong("timestamp") ?: return@forEach
                if (FamilyNotifier.markSeen(context, ts) && doc.getString("userId") != user.uid) {
                    FamilyNotifier.show(context, doc.getString("message").orEmpty())
                }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "family_notifications_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<FamilyNotificationsWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

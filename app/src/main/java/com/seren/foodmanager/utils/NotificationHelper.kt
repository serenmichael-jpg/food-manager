package com.seren.foodmanager.utils

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.seren.foodmanager.data.workers.NotificationWorker
import java.util.concurrent.TimeUnit

object NotificationHelper {
    
    // Nomi univoci per sostituire il lavoro se ci sono notifiche spam dello stesso tipo
    private const val WORK_MENU = "work_notif_menu"
    private const val WORK_RECIPE = "work_notif_recipe"
    private const val WORK_SHOPPING = "work_notif_shopping"

    fun scheduleMenuNotification(context: Context, familyId: String, userId: String, userName: String) {
        scheduleNotification(context, WORK_MENU, familyId, userId, userName, "MENU")
    }

    fun scheduleRecipeNotification(context: Context, familyId: String, userId: String, userName: String) {
        scheduleNotification(context, WORK_RECIPE, familyId, userId, userName, "RECIPE")
    }

    fun scheduleShoppingNotification(context: Context, familyId: String, userId: String, userName: String) {
        scheduleNotification(context, WORK_SHOPPING, familyId, userId, userName, "SHOPPING")
    }

    private fun scheduleNotification(
        context: Context,
        workName: String,
        familyId: String,
        userId: String,
        userName: String,
        type: String
    ) {
        val inputData = Data.Builder()
            .putString("familyId", familyId)
            .putString("userId", userId)
            .putString("userName", userName)
            .putString("type", type)
            .build()

        val request = OneTimeWorkRequestBuilder<NotificationWorker>()
            .setInputData(inputData)
            .setInitialDelay(5, TimeUnit.MINUTES)
            .build()

        // REPLACE: se l'utente aggiunge 20 ingredienti, le precedenti chiamate vengono cancellate e riavviate da zero.
        // Manda effettivamente il messaggio solo dopo 5 minuti di inattività per quel tipo di azione.
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

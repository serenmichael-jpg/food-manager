package com.seren.foodmanager.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.seren.foodmanager.MainActivity

/**
 * Mostra le notifiche della famiglia e ricorda l'ultima già vista,
 * così app aperta e controllo in background non si ripetono.
 */
object FamilyNotifier {
    const val CHANNEL_ID = "FAMILY_NOTIFS"
    private const val PREFS = "family_notifications"
    private const val KEY_LAST_SEEN = "last_seen"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Notifiche Famiglia", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    /** Timestamp dell'ultima notifica gestita. Alla prima chiamata parte da "adesso". */
    @Synchronized
    fun lastSeen(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_LAST_SEEN)) {
            prefs.edit().putLong(KEY_LAST_SEEN, System.currentTimeMillis()).apply()
        }
        return prefs.getLong(KEY_LAST_SEEN, System.currentTimeMillis())
    }

    /** Segna come vista e restituisce true solo se la notifica è nuova. */
    @Synchronized
    fun markSeen(context: Context, timestamp: Long): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (timestamp <= prefs.getLong(KEY_LAST_SEEN, 0L)) return false
        prefs.edit().putLong(KEY_LAST_SEEN, timestamp).apply()
        return true
    }

    fun show(context: Context, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Food Manager")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notification)
    }
}

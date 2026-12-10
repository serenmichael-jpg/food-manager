package com.seren.foodmanager

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.seren.foodmanager.ui.navigation.FoodManagerNavHost
import com.seren.foodmanager.ui.theme.FoodManagerTheme
import com.seren.foodmanager.ui.viewmodel.SettingsViewModel
import com.seren.foodmanager.data.repository.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var firestore: FirebaseFirestore
    @Inject lateinit var auth: FirebaseAuth
    @Inject lateinit var familyRepository: com.seren.foodmanager.data.repository.FamilyRepository

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val isListening = AtomicBoolean(false)
    private var lastListenTime = System.currentTimeMillis()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Notifiche Famiglia"
            val importance = NotificationManager.IMPORTANCE_DEFAULT
            val channel = NotificationChannel("FAMILY_NOTIFS", name, importance)
            val notificationManager: NotificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        auth.addAuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            if (user != null && !isListening.getAndSet(true)) {
                startNotificationListener(user.uid)
            } else if (user == null) {
                isListening.set(false)
            }
        }

        setContent {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val darkMode by settingsViewModel.darkMode.collectAsState(initial = null)
            val isDark = darkMode ?: false

            FoodManagerTheme(darkTheme = isDark) {
                FoodManagerNavHost()
            }
        }
    }

    private fun startNotificationListener(userId: String) {
        lastListenTime = System.currentTimeMillis()
        lifecycleScope.launch {
            val family = familyRepository.getFamilyGroup(userId).firstOrNull()
            val familyId = family?.id
            if (familyId.isNullOrEmpty()) {
                isListening.set(false)
                return@launch
            }

            firestore.collection("families")
                .document(familyId)
                .collection("notifications")
                .whereGreaterThan("timestamp", lastListenTime)
                .addSnapshotListener { snapshot, e ->
                    if (e != null) return@addSnapshotListener
                    snapshot?.documentChanges?.forEach { change ->
                        if (change.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                            val notifUserId = change.document.getString("userId")
                            // Evita di notificare noi stessi
                            if (notifUserId != userId) {
                                val msg = change.document.getString("message") ?: ""
                                showNotification(msg)
                            }
                        }
                    }
                    // Update last listen time so we don't fetch old ones if listener restarts
                    if (snapshot != null && !snapshot.isEmpty) {
                        lastListenTime = System.currentTimeMillis()
                    }
                }
        }
    }

    private fun showNotification(message: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val pendingIntent: PendingIntent = PendingIntent.getActivity(this, 0, intent, flags)

        val builder = NotificationCompat.Builder(this, "FAMILY_NOTIFS")
            .setSmallIcon(android.R.drawable.ic_dialog_info) 
            .setContentTitle("Food Manager")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), builder.build())
    }
}

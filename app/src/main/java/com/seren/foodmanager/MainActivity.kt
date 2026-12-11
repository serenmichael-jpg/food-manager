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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        com.seren.foodmanager.utils.FamilyNotifier.ensureChannel(this)
        if (savedInstanceState == null) com.seren.foodmanager.utils.SharedContent.handleIntent(intent)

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        com.seren.foodmanager.utils.SharedContent.handleIntent(intent)
    }

    private fun startNotificationListener(userId: String) {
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
                .whereGreaterThan("timestamp", com.seren.foodmanager.utils.FamilyNotifier.lastSeen(this@MainActivity))
                .addSnapshotListener { snapshot, e ->
                    if (e != null) return@addSnapshotListener
                    snapshot?.documentChanges?.sortedBy { it.document.getLong("timestamp") ?: 0L }?.forEach { change ->
                        if (change.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                            val ts = change.document.getLong("timestamp") ?: 0L
                            val isNew = com.seren.foodmanager.utils.FamilyNotifier.markSeen(this@MainActivity, ts)
                            // Evita di notificare noi stessi e le notifiche già mostrate dal controllo in background
                            if (isNew && change.document.getString("userId") != userId) {
                                com.seren.foodmanager.utils.FamilyNotifier.show(
                                    this@MainActivity, change.document.getString("message") ?: ""
                                )
                            }
                        }
                    }
                }
        }
    }
}

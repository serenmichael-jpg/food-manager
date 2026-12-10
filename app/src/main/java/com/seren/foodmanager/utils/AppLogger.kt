package com.seren.foodmanager.utils

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppLogger @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    fun logEvent(eventName: String, params: Map<String, Any> = emptyMap()) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val user = auth.currentUser
                val logData = hashMapOf<String, Any>(
                    "eventName" to eventName,
                    "timestamp" to Date(),
                    "userId" to (user?.uid ?: "anonymous"),
                    "userEmail" to (user?.email ?: ""),
                    "params" to params
                )
                firestore.collection("app_activity_logs").add(logData)
            } catch (e: Exception) {
                // Ignore logging errors silently
            }
        }
    }
}

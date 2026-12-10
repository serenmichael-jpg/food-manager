package com.seren.foodmanager.utils

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.seren.foodmanager.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Registro delle operazioni, usato per le statistiche in Impostazioni.
 * I log stanno in families/{familyId}/activity_logs, così li leggono solo i membri della famiglia.
 * Non salva email o dati personali: solo l'id utente, l'evento e i suoi parametri.
 */
@Singleton
class AppLogger @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    /** Impostato dalla navigazione appena la famiglia è nota. */
    @Volatile var familyId: String? = null

    fun logEvent(eventName: String, params: Map<String, Any> = emptyMap()) {
        val family = familyId
        val logData = hashMapOf<String, Any>(
            "eventName" to eventName,
            "timestamp" to System.currentTimeMillis(),
            "userId" to (auth.currentUser?.uid ?: "anonymous"),
            "appVersion" to BuildConfig.VERSION_CODE,
            "params" to params
        )
        // add() è già asincrono e funziona anche offline: niente coroutine da gestire
        if (family == null) {
            firestore.collection(LEGACY_COLLECTION).add(logData)
            return
        }
        logData["familyId"] = family
        firestore.collection("families").document(family)
            .collection(COLLECTION).add(logData)
            // Se le regole di sicurezza non permettono la sottoraccolta, usa la raccolta di prima
            .addOnFailureListener { firestore.collection(LEGACY_COLLECTION).add(logData) }
    }

    companion object {
        const val COLLECTION = "activity_logs"
        const val LEGACY_COLLECTION = "app_activity_logs"
    }
}

package com.seren.foodmanager.utils

import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ricetta condivisa verso l'app da un'altra app (browser, Instagram, WhatsApp, Galleria...).
 * MainActivity la deposita qui, la navigazione apre la schermata di import che la consuma.
 */
data class SharedRecipe(val text: String? = null, val imageUri: Uri? = null) {
    /** Primo link presente nel testo condiviso, se c'è. */
    val url: String? get() = text?.let { Regex("https?://\\S+").find(it)?.value?.trimEnd('.', ',', ')', ']') }
}

object SharedContent {
    private val _pending = MutableStateFlow<SharedRecipe?>(null)
    val pending: StateFlow<SharedRecipe?> = _pending.asStateFlow()

    /** Legge un intent di condivisione; restituisce true se conteneva qualcosa da importare. */
    fun handleIntent(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_SEND) return false
        val type = intent.type ?: return false
        val shared = if (type.startsWith("image/")) {
            val uri = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
            }
            uri?.let { SharedRecipe(imageUri = it) }
        } else {
            val text = listOfNotNull(
                intent.getStringExtra(Intent.EXTRA_SUBJECT),
                intent.getStringExtra(Intent.EXTRA_TEXT)
            ).joinToString("\n").trim()
            text.takeIf { it.isNotBlank() }?.let { SharedRecipe(text = it) }
        } ?: return false
        _pending.value = shared
        return true
    }

    /** Prende la ricetta condivisa in attesa (una sola volta). */
    fun take(): SharedRecipe? {
        val value = _pending.value
        _pending.value = null
        return value
    }
}

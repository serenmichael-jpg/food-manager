package com.seren.foodmanager.utils

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Passa un pasto a Bitepal. Bitepal non ha un'API pubblica: il testo viene copiato negli appunti
 * e l'app si apre, pronta per incollarlo. Se la versione installata accetta testo condiviso,
 * lo riceve direttamente.
 */
object BitepalSender {
    private const val PACKAGE = "com.pookies.food.ai"

    fun send(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Pasto per Bitepal", text))

        val packageManager = context.packageManager
        val share = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .setPackage(PACKAGE)
            .putExtra(Intent.EXTRA_TEXT, text)
        val intent = share.takeIf { it.resolveActivity(packageManager) != null }
            ?: packageManager.getLaunchIntentForPackage(PACKAGE)

        val opened = intent != null && try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
        val message = if (opened) "Dosi per 1 persona copiate: incollale in Bitepal"
        else "Bitepal non trovata su questo telefono. Il testo è copiato negli appunti"
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}

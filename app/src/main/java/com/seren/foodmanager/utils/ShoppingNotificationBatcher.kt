package com.seren.foodmanager.utils

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.seren.foodmanager.data.workers.ShoppingBatchWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Raggruppa le modifiche alla lista della spesa: invece di una notifica per ogni tocco,
 * raccoglie tutto quello che succede in una finestra di [WINDOW_MINUTES] minuti
 * (che parte dalla prima modifica) e poi manda un'unica notifica riassuntiva.
 *
 * Le modifiche in attesa sono salvate sul telefono (sopravvivono alla chiusura dell'app);
 * l'invio lo fa [ShoppingBatchWorker] tramite WorkManager, anche ad app chiusa.
 */
object ShoppingNotificationBatcher {
    const val WINDOW_MINUTES = 5L
    private const val WORK_NAME = "work_notif_shopping_batch"
    private const val PREFS = "shopping_notification_batch"
    private const val KEY_PENDING = "pending"
    private const val MAX_NAMES = 6

    enum class Change { ADDED, BOUGHT, REMOVED, EDITED }

    data class Entry(val name: String, val change: Change)

    data class Pending(
        val familyId: String,
        val userId: String,
        val userName: String,
        /** Chiave = nome normalizzato; l'ordine è quello delle modifiche. */
        val entries: LinkedHashMap<String, Entry>
    )

    fun key(name: String) = name.trim().lowercase()

    /** Registra le modifiche e, se non c'è già una finestra aperta, ne apre una da 5 minuti. */
    suspend fun record(
        context: Context,
        familyId: String,
        userId: String,
        userName: String,
        changes: List<Entry>
    ) {
        val valid = changes.filter { it.name.isNotBlank() }
        if (valid.isEmpty()) return
        synchronized(this) {
            val current = load(context)
            val entries = if (current != null && current.familyId == familyId) current.entries else LinkedHashMap()
            valid.forEach { merge(entries, it) }
            save(context, Pending(familyId, userId, userName, entries))
        }
        ensureScheduled(context)
    }

    /**
     * Unisce una modifica a quelle già in attesa, tenendo solo l'effetto finale:
     * aggiunto e poi tolto = niente; comprato e poi "Annulla" = niente;
     * una semplice modifica non nasconde un'aggiunta o un acquisto.
     */
    internal fun merge(entries: LinkedHashMap<String, Entry>, entry: Entry) {
        val k = key(entry.name)
        val prev = entries[k]
        when {
            prev == null -> entries[k] = entry
            prev.change == Change.ADDED && entry.change == Change.REMOVED -> entries.remove(k)
            prev.change == Change.BOUGHT && entry.change == Change.ADDED -> entries.remove(k)
            prev.change == Change.REMOVED && entry.change == Change.ADDED -> entries.remove(k)
            entry.change == Change.EDITED -> entries[k] = prev.copy(name = entry.name)
            else -> entries[k] = entry
        }
    }

    /** Prende (e svuota) le modifiche in attesa. */
    @Synchronized
    fun take(context: Context): Pending? {
        val pending = load(context)
        prefs(context).edit().remove(KEY_PENDING).apply()
        return pending
    }

    /** Rimette in coda modifiche non inviate (es. errore di rete), prima di quelle nuove. */
    @Synchronized
    fun restore(context: Context, pending: Pending) {
        val newer = load(context)
        val entries = LinkedHashMap(pending.entries)
        if (newer != null && newer.familyId == pending.familyId) newer.entries.values.forEach { merge(entries, it) }
        save(context, (newer ?: pending).copy(entries = entries))
    }

    /** Testo della notifica, es. "Mike ha aggiornato la spesa. Comprato: Latte, Pane. Aggiunto: Uova." */
    fun buildMessage(pending: Pending): String? {
        if (pending.entries.isEmpty()) return null
        val groups = listOf(
            Change.BOUGHT to "Comprato",
            Change.ADDED to "Aggiunto",
            Change.REMOVED to "Tolto",
            Change.EDITED to "Modificato"
        ).mapNotNull { (change, label) ->
            val names = pending.entries.values.filter { it.change == change }.map { it.name.trim() }
            if (names.isEmpty()) null
            else {
                val shown = names.take(MAX_NAMES).joinToString(", ")
                val more = names.size - MAX_NAMES
                "$label: $shown" + if (more > 0) " e altri $more" else ""
            }
        }
        return "${pending.userName} ha aggiornato la spesa. " + groups.joinToString(". ") + "."
    }

    private suspend fun ensureScheduled(context: Context): Unit = withContext(Dispatchers.IO) {
        val wm = WorkManager.getInstance(context)
        val infos = runCatching { wm.getWorkInfosForUniqueWork(WORK_NAME).get() }.getOrDefault(emptyList())
        // Finestra già aperta: le nuove modifiche finiranno nella stessa notifica.
        if (infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }) return@withContext
        val request = OneTimeWorkRequestBuilder<ShoppingBatchWorker>()
            .setInitialDelay(WINDOW_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // Se l'invio precedente è in corso, la nuova finestra parte subito dopo.
        val policy = if (infos.any { it.state == WorkInfo.State.RUNNING }) ExistingWorkPolicy.APPEND_OR_REPLACE
        else ExistingWorkPolicy.REPLACE
        wm.enqueueUniqueWork(WORK_NAME, policy, request)
        Unit
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun load(context: Context): Pending? = runCatching {
        val raw = prefs(context).getString(KEY_PENDING, null) ?: return null
        val json = JSONObject(raw)
        val entries = LinkedHashMap<String, Entry>()
        val arr = json.getJSONArray("entries")
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            val entry = Entry(e.getString("name"), Change.valueOf(e.getString("change")))
            entries[key(entry.name)] = entry
        }
        Pending(json.getString("familyId"), json.getString("userId"), json.getString("userName"), entries)
    }.getOrNull()

    private fun save(context: Context, pending: Pending) {
        val arr = JSONArray()
        pending.entries.values.forEach { arr.put(JSONObject().put("name", it.name).put("change", it.change.name)) }
        val json = JSONObject()
            .put("familyId", pending.familyId)
            .put("userId", pending.userId)
            .put("userName", pending.userName)
            .put("entries", arr)
        prefs(context).edit().putString(KEY_PENDING, json.toString()).apply()
    }
}

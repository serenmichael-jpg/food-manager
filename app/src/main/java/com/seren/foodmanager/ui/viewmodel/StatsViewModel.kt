package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.seren.foodmanager.data.repository.FamilyRepository
import com.seren.foodmanager.utils.AppLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Date
import javax.inject.Inject

data class LogEntry(
    val event: String,
    val timestamp: Long,
    val userId: String,
    val params: Map<String, Any?>
)

data class StatsUiState(
    val loading: Boolean = true,
    val days: Int = 30,
    val total: Int = 0,
    val byPerson: List<Pair<String, Int>> = emptyList(),
    val screens: List<Pair<String, Int>> = emptyList(),
    val menuRecipes: List<Pair<String, Int>> = emptyList(),
    val shoppingItems: List<Pair<String, Int>> = emptyList(),
    val recipesCreated: Int = 0,
    val recipesDeleted: Int = 0,
    val importsOk: Int = 0,
    val importsFailed: Int = 0,
    val importAvgSeconds: Double = 0.0,
    val importBySource: List<Pair<String, String>> = emptyList(),
    val lastErrors: List<String> = emptyList(),
    val busiestDays: List<Pair<String, Int>> = emptyList(),
    val note: String? = null
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val familyRepository: FamilyRepository
) : ViewModel() {

    private val _state = MutableStateFlow(StatsUiState())
    val state: StateFlow<StatsUiState> = _state

    private var entries: List<LogEntry> = emptyList()
    private var note: String? = null

    fun load(familyId: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            val result = mutableListOf<LogEntry>()
            val problems = mutableListOf<String>()

            try {
                firestore.collection("families").document(familyId)
                    .collection(AppLogger.COLLECTION).limit(5000).get().await()
                    .documents.mapNotNullTo(result) { it.toEntry() }
            } catch (e: Exception) {
                problems += "log della famiglia non leggibile"
            }

            // Log registrati dalle versioni precedenti (raccolta globale, filtrata sui membri)
            try {
                val members = familyRepository.getFamilyById(familyId).firstOrNull()?.memberIds
                    .orEmpty().ifEmpty { listOfNotNull(auth.currentUser?.uid) }.take(10)
                if (members.isNotEmpty()) {
                    firestore.collection(AppLogger.LEGACY_COLLECTION)
                        .whereIn("userId", members).limit(5000).get().await()
                        .documents.mapNotNullTo(result) { it.toEntry() }
                }
            } catch (e: Exception) {
                problems += "log delle versioni precedenti non leggibili"
            }

            entries = result
            note = problems.takeIf { it.isNotEmpty() }?.joinToString(", ")
            compute(_state.value.days)
        }
    }

    fun setDays(days: Int) = compute(days)

    private fun compute(days: Int) {
        val from = if (days <= 0) 0L else System.currentTimeMillis() - days * 86_400_000L
        val list = entries.filter { it.timestamp >= from }
        val me = auth.currentUser?.uid

        fun top(event: String, key: String, n: Int = 10) = list.asSequence()
            .filter { it.event == event }
            .mapNotNull { (it.params[key] as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .groupingBy { it.replaceFirstChar { c -> c.uppercase() } }.eachCount()
            .entries.sortedByDescending { it.value }.take(n).map { it.key to it.value }

        val imports = list.filter { it.event == "import_recipe" }
        val ok = imports.filter { it.params["success"] == true }
        val durations = imports.mapNotNull { (it.params["durationMs"] as? Number)?.toDouble() }

        val dayFormat = java.text.SimpleDateFormat("EEEE", java.util.Locale.ITALIAN)

        _state.value = StatsUiState(
            loading = false,
            days = days,
            total = list.size,
            byPerson = list.groupingBy { if (it.userId == me) "Tu" else "Altri membri" }.eachCount()
                .entries.sortedByDescending { it.value }.map { it.key to it.value },
            screens = list.asSequence().filter { it.event == "screen_view" }
                .map { screenLabel(it.params["screen_name"] as? String) }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
                .map { it.key to it.value },
            menuRecipes = top("assign_recipe_to_menu", "recipeName"),
            shoppingItems = top("add_shopping_item", "itemName"),
            recipesCreated = list.count { it.event == "save_recipe" && it.params["isNew"] == true },
            recipesDeleted = list.count { it.event == "delete_recipe" },
            importsOk = ok.size,
            importsFailed = imports.size - ok.size,
            importAvgSeconds = if (durations.isEmpty()) 0.0 else durations.average() / 1000.0,
            importBySource = imports.groupBy { it.params["source"] as? String ?: "?" }.map { (src, l) ->
                sourceLabel(src) to "${l.count { it.params["success"] == true }}/${l.size} riusciti"
            },
            lastErrors = imports.filter { it.params["success"] != true }
                .sortedByDescending { it.timestamp }
                .mapNotNull { it.params["error"] as? String }.distinct().take(5),
            busiestDays = list.groupingBy { dayFormat.format(Date(it.timestamp)) }.eachCount()
                .entries.sortedByDescending { it.value }.map { it.key.replaceFirstChar { c -> c.uppercase() } to it.value },
            note = note
        )
    }

    private fun DocumentSnapshot.toEntry(): LogEntry? {
        val event = getString("eventName") ?: return null
        val ts = when (val raw = get("timestamp")) {
            is Timestamp -> raw.toDate().time
            is Date -> raw.time
            is Number -> raw.toLong()
            else -> return null
        }
        @Suppress("UNCHECKED_CAST")
        val params = (get("params") as? Map<String, Any?>).orEmpty()
        return LogEntry(event, ts, getString("userId").orEmpty(), params)
    }

    private fun screenLabel(route: String?): String = when {
        route == null -> "Altro"
        route.startsWith("menu") -> "Menù"
        route.startsWith("recipes") -> "Ricette"
        route.startsWith("recipe_detail") -> "Dettaglio ricetta"
        route.startsWith("recipe_new") -> "Nuova ricetta"
        route.startsWith("recipe_import") -> "Importa ricetta"
        route.startsWith("shopping") -> "Lista spesa"
        route.startsWith("settings") -> "Impostazioni"
        route.startsWith("stats") -> "Statistiche"
        route.startsWith("friend") -> "Ricettari amici"
        route.startsWith("family") || route.startsWith("login") -> "Accesso"
        else -> route.substringBefore('/')
    }

    private fun sourceLabel(source: String) = when (source) {
        "url" -> "Da link"
        "text" -> "Da testo"
        "image" -> "Da foto"
        else -> source
    }
}

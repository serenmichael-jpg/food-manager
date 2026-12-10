package com.seren.foodmanager.data.ai

import com.seren.foodmanager.data.model.Recipe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Un pasto vuoto da riempire. */
data class EmptyMeal(val date: LocalDate, val mealType: String)

/** Una proposta dell'IA: quale ricetta mettere in un pasto vuoto. */
data class MenuSuggestion(val date: LocalDate, val mealType: String, val recipe: Recipe)

/**
 * Chiede a Gemini di riempire i pasti vuoti della settimana scegliendo SOLO tra le ricette della famiglia,
 * evitando quelle fatte da poco e quelle già presenti nella settimana.
 */
@Singleton
class GeminiMenuPlanner @Inject constructor(
    private val gemini: GeminiRecipeParser
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val mealNames = mapOf(
        "breakfast" to "colazione", "snack" to "spuntino", "lunch" to "pranzo", "dinner" to "cena"
    )

    suspend fun suggest(
        emptyMeals: List<EmptyMeal>,
        recipes: List<Recipe>,
        alreadyInWeek: List<String>,
        lastUsed: Map<String, LocalDate>,
        today: LocalDate = LocalDate.now()
    ): Result<List<MenuSuggestion>> {
        if (emptyMeals.isEmpty()) return Result.success(emptyList())
        if (recipes.isEmpty()) return Result.failure(Exception("Non ci sono ricette tra cui scegliere."))

        val recipeLines = recipes.joinToString("\n") { r ->
            val last = lastUsed[r.id]?.let { d ->
                val days = java.time.temporal.ChronoUnit.DAYS.between(d, today)
                if (days >= 0) "ultima volta $days giorni fa" else "già in programma"
            } ?: "mai fatta"
            val vote = if (r.rating > 0) "voto ${r.rating}/10" else "senza voto"
            "- id=${r.id} | ${r.name} | categoria: ${r.category.ifBlank { "-" }} | $vote | $last"
        }
        val slotLines = emptyMeals.joinToString("\n") { m ->
            val day = m.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ITALIAN)
            "- date=${m.date} ($day) | meal=${m.mealType} (${mealNames[m.mealType] ?: m.mealType})"
        }
        val prompt = """
            Sei l'assistente di una famiglia italiana che pianifica il menù settimanale.
            Riempi i pasti vuoti qui sotto scegliendo SOLO tra le ricette elencate (usa il loro id).

            Regole:
            - Varia: non ripetere la stessa ricetta nella settimana ed evita quelle già nel menù di questa settimana.
            - Preferisci ricette con voto alto e quelle non fatte da molto tempo; evita quelle fatte negli ultimi 7 giorni se possibile.
            - Abbina la categoria al pasto (es. colazione/spuntino con dolci o cose leggere, pranzo e cena con primi e secondi).
            - Alterna primi e secondi tra pranzo e cena dello stesso giorno quando possibile.
            - Se per un pasto non c'è nulla di adatto, non inserirlo.

            Già nel menù di questa settimana: ${alreadyInWeek.distinct().joinToString(", ").ifBlank { "niente" }}

            Pasti vuoti:
            $slotLines

            Ricette disponibili:
            $recipeLines

            Rispondi SOLO con un array JSON, senza testo prima o dopo, nel formato:
            [{"date":"AAAA-MM-GG","meal":"lunch","recipeId":"..."}]
        """.trimIndent()

        val text = try {
            gemini.generateText(prompt, temperature = 0.8)
        } catch (e: Exception) {
            return Result.failure(e)
        } ?: return Result.failure(Exception("L'IA non ha risposto. Controlla la connessione e riprova."))

        return try {
            val arrayText = Regex("\\[.*\\]", RegexOption.DOT_MATCHES_ALL).find(text)?.value ?: text.trim()
            val array = json.parseToJsonElement(arrayText) as? JsonArray
                ?: return Result.failure(Exception("Risposta dell'IA non valida."))
            val byId = recipes.associateBy { it.id }
            val allowed = emptyMeals.map { it.date to it.mealType }.toSet()
            val used = mutableSetOf<Pair<LocalDate, String>>()
            val result = array.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val date = runCatching { LocalDate.parse(obj["date"]?.jsonPrimitive?.content) }.getOrNull() ?: return@mapNotNull null
                val meal = obj["meal"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val recipe = byId[obj["recipeId"]?.jsonPrimitive?.content] ?: return@mapNotNull null
                val slot = date to meal
                // Solo pasti davvero vuoti, uno per pasto, ricette esistenti
                if (slot !in allowed || !used.add(slot)) return@mapNotNull null
                MenuSuggestion(date, meal, recipe)
            }.sortedWith(compareBy({ it.date }, { listOf("breakfast", "snack", "lunch", "dinner").indexOf(it.mealType) }))
            Result.success(result)
        } catch (e: Exception) {
            Result.failure(Exception("Risposta dell'IA non valida: ${e.message}"))
        }
    }
}

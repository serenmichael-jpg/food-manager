package com.seren.foodmanager.data.ai

import com.seren.foodmanager.BuildConfig
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.model.RecipeIngredient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.jsoup.Jsoup
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GeminiRecipeParser @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // Models confirmed available on this API key (verified via v1/models endpoint)
    private val candidateModels = listOf(
        "gemini-2.0-flash",       // Fast, reliable — primary choice
        "gemini-2.5-flash-lite",  // Lightweight 2.5
        "gemini-2.0-flash-lite",  // Lightweight fallback
        "gemini-2.5-flash"        // Powerful but slower — last resort
    )
    private val apiBase = "https://generativelanguage.googleapis.com/v1/models"

    // ─────────────────────────────────────────────────
    //  Public API
    // ─────────────────────────────────────────────────

    /** Fetches a URL, extracts main text/JSON-LD and parses the recipe */
    suspend fun parseFromUrl(url: String, existingIngredients: List<String> = emptyList()): Result<Recipe> = withContext(Dispatchers.IO) {
        val sanitizedUrl = sanitizeUrl(url)
        try {
            val response = Jsoup.connect(sanitizedUrl)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "it-IT,it;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Upgrade-Insecure-Requests", "1")
                .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36")
                .timeout(30_000)
                .followRedirects(true)
                .ignoreHttpErrors(true)
                .sslSocketFactory(getUnsafeSslSocketFactory())
                .execute()

            if (response.statusCode() == 403) {
                val body = response.body()
                if (body.contains("FortiGuard", ignoreCase = true) || body.contains("blocked", ignoreCase = true)) {
                    return@withContext Result.failure(Exception("Accesso bloccato dal Firewall (FortiGuard). La categoria del sito è filtrata sulla tua rete."))
                }
                return@withContext Result.failure(Exception("Errore 403: Accesso negato dal sito."))
            } else if (response.statusCode() != 200) {
                return@withContext Result.failure(Exception("Errore HTTP ${response.statusCode()}"))
            }

            val doc = response.parse()
            // Foto della ricetta dal sito (anteprima social), scaricata e salvata nella ricetta
            val photoUrl = doc.select("meta[property=og:image], meta[name=og:image], meta[name=twitter:image], meta[property=twitter:image]")
                .firstOrNull()?.absUrl("content")?.takeIf { it.startsWith("http") }

            // STRATEGY 1: JSON-LD schema.org/Recipe (used by cucchiaio.it, giallozafferano.it, etc.)
            val jsonLdText = extractJsonLdRecipe(doc)
            if (jsonLdText != null) {
                android.util.Log.d("GeminiParser", "JSON-LD Recipe found (${jsonLdText.length} chars)")
                return@withContext attachPhoto(parseFromText(jsonLdText, existingIngredients), photoUrl)
            }

            // STRATEGY 2: OpenGraph meta description as extra context
            val metaDescription = doc.select("meta[name=description], meta[property=og:description]")
                .firstOrNull()?.attr("content") ?: ""

            // STRATEGY 3: HTML text fallback with broad selectors
            val contentSelectors = listOf(
                ".recipe", ".ricetta", "[class*=recipe]", "[class*=ricetta]",
                "[id*=recipe]", "[id*=ricetta]",
                "article", "main", ".main-content", ".post-content",
                ".entry-content", ".content", "#content"
            )
            val mainContent = contentSelectors.firstNotNullOfOrNull { selector ->
                doc.select(selector).firstOrNull()?.takeIf { it.text().length > 100 }
            } ?: doc.body()

            val cleanDoc = mainContent.clone()
            cleanDoc.select("script, style, nav, footer, header, aside, .ad, .ads, .advertisement, .sidebar, .comments, [class*=cookie], [class*=banner], [class*=popup]").remove()

            val text = cleanDoc.text()
            android.util.Log.d("GeminiParser", "HTML text extracted: ${text.length} chars")

            if (text.length < 100) {
                return@withContext Result.failure(Exception("Testo estratto insufficiente (${text.length} caratteri). Il sito potrebbe richiedere JavaScript o bloccare i bot."))
            }

            val combinedText = if (metaDescription.isNotBlank()) "$metaDescription\n\n$text" else text
            attachPhoto(parseFromText(combinedText.take(12000), existingIngredients), photoUrl)
        } catch (e: Exception) {
            android.util.Log.e("GeminiParser", "URL extraction failed for: $sanitizedUrl", e)
            val msg = when (e) {
                is java.net.UnknownHostException -> "Sito non raggiungibile. Controlla la connessione o l'URL."
                is java.net.MalformedURLException -> "URL non valido: ${e.message ?: "formato non corretto"}"
                else -> e.localizedMessage ?: e.message ?: "Errore sconosciuto durante il caricamento"
            }
            Result.failure(Exception("Impossibile caricare il sito: $msg"))
        }
    }

    /** Sends an image plus prompt to Gemini and returns a parsed Recipe */
    suspend fun parseFromImage(bitmap: android.graphics.Bitmap, existingIngredients: List<String> = emptyList()): Result<Recipe> = withContext(Dispatchers.IO) {
        try {
            val prompt = buildPrompt(
                "Trascrivi fedelmente la ricetta estraendola da questa immagine. Correggi gli eventuali errori di battitura o di ritaglio della foto.",
                existingIngredients,
                isImage = true
            )
            val base64Image = bitmapToBase64(bitmap)
            val responseText = callGeminiWithImage(prompt, base64Image)
                ?: return@withContext Result.failure(Exception("L'AI non ha restituito alcun contenuto dalla foto"))
            parseJsonResponse(responseText)
        } catch (e: Exception) {
            android.util.Log.e("GeminiParser", "Image extraction failed", e)
            Result.failure(Exception("Errore durante l'elaborazione dell'immagine: ${mapGeminiError(e)}"))
        }
    }

    /** Sends free text to Gemini and returns a parsed Recipe */
    suspend fun parseFromText(text: String, existingIngredients: List<String> = emptyList()): Result<Recipe> = withContext(Dispatchers.IO) {
        try {
            val prompt = buildPrompt(text.take(12000), existingIngredients)
            val responseText = callGeminiText(prompt)
                ?: return@withContext Result.failure(Exception("L'AI non ha restituito alcun contenuto"))
            parseJsonResponse(responseText)
        } catch (e: Exception) {
            android.util.Log.e("GeminiParser", "Text parsing failed", e)
            Result.failure(Exception("Errore nell'analisi AI: ${mapGeminiError(e)}"))
        }
    }

    // ─────────────────────────────────────────────────
    //  REST API calls (no SDK — direct HTTP)
    // ─────────────────────────────────────────────────

    /** Prompt di testo libero (usato ad esempio per proporre il menù). Restituisce null se nessun modello risponde. */
    suspend fun generateText(prompt: String, temperature: Double = 0.7): String? = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", prompt) })
                    }
                })
            }
            putJsonObject("generationConfig") {
                put("temperature", temperature)
            }
        }.toString()
        tryModels { model -> postToGemini(model, body) }
    }

    /**
     * Calls the Gemini REST API with a text-only prompt.
     * Tries candidate models in order until one responds successfully.
     */
    private fun callGeminiText(prompt: String): String? {
        val body = buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", prompt) })
                    }
                })
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.1)
            }
        }.toString()

        return tryModels { model -> postToGemini(model, body) }
    }

    /**
     * Calls the Gemini REST API with a text + image prompt (multimodal).
     */
    private fun callGeminiWithImage(prompt: String, base64Image: String): String? {
        val body = buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    putJsonArray("parts") {
                        add(buildJsonObject {
                            putJsonObject("inlineData") {
                                put("mimeType", "image/jpeg")
                                put("data", base64Image)
                            }
                        })
                        add(buildJsonObject { put("text", prompt) })
                    }
                })
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.1)
            }
        }.toString()

        return tryModels { model -> postToGemini(model, body) }
    }

    private fun tryModels(block: (String) -> String?): String? {
        for (model in candidateModels) {
            try {
                val result = block(model)
                if (result != null) {
                    android.util.Log.d("GeminiParser", "Model '$model' responded successfully")
                    return result
                }
            } catch (e: Exception) {
                android.util.Log.w("GeminiParser", "Model '$model' failed: ${e.message}")
            }
        }
        return null
    }

    private fun postToGemini(model: String, body: String): String? {
        val endpoint = "$apiBase/$model:generateContent?key=${BuildConfig.GEMINI_API_KEY}"
        android.util.Log.d("GeminiParser", "Calling: $endpoint")
        val url = URL(endpoint)
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.doOutput = true
            conn.connectTimeout = 30_000
            conn.readTimeout = 60_000

            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(body) }

            val statusCode = conn.responseCode
            val responseBody = if (statusCode in 200..299) {
                conn.inputStream.bufferedReader().readText()
            } else {
                val error = conn.errorStream?.bufferedReader()?.readText() ?: ""
                android.util.Log.w("GeminiParser", "HTTP $statusCode for model '$model': $error")
                throw Exception("HTTP $statusCode: $error")
            }

            // Parse the Gemini response envelope to extract the text
            val parsed = json.parseToJsonElement(responseBody)
            val candidates = (parsed as? JsonObject)?.get("candidates") as? JsonArray ?: return null
            val content = (candidates.firstOrNull() as? JsonObject)?.get("content") as? JsonObject ?: return null
            val parts = content["parts"] as? JsonArray ?: return null
            return (parts.firstOrNull() as? JsonObject)?.get("text")?.jsonPrimitive?.content
        } finally {
            conn.disconnect()
        }
    }

    private fun bitmapToBase64(bitmap: android.graphics.Bitmap): String {
        val stream = java.io.ByteArrayOutputStream()
        // Scale down if needed to stay within API limits (~4MB base64)
        val scaled = scaleBitmapIfNeeded(bitmap, 1024)
        scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, stream)
        return android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
    }

    private fun scaleBitmapIfNeeded(bitmap: android.graphics.Bitmap, maxDim: Int): android.graphics.Bitmap {
        val max = maxOf(bitmap.width, bitmap.height)
        if (max <= maxDim) return bitmap
        val scale = maxDim.toFloat() / max
        return android.graphics.Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt(),
            (bitmap.height * scale).toInt(),
            true
        )
    }

    /** Scarica la foto del sito e la mette nella ricetta (se qualcosa va storto si importa senza foto). */
    private fun attachPhoto(result: Result<Recipe>, photoUrl: String?): Result<Recipe> {
        if (photoUrl == null) return result
        return result.map { recipe ->
            if (recipe.imageUrl.isNotBlank()) return@map recipe
            val encoded = runCatching {
                val bytes = Jsoup.connect(photoUrl)
                    .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36")
                    .ignoreContentType(true)
                    .maxBodySize(8 * 1024 * 1024)
                    .timeout(15_000)
                    .execute()
                    .bodyAsBytes()
                com.seren.foodmanager.utils.RecipeImage.encode(bytes)
            }.onFailure { android.util.Log.w("GeminiParser", "Foto non scaricata: ${it.message}") }.getOrNull()
            if (encoded != null) recipe.copy(imageUrl = encoded) else recipe
        }
    }

    // ─────────────────────────────────────────────────
    //  JSON-LD helpers
    // ─────────────────────────────────────────────────

    private fun extractJsonLdRecipe(doc: org.jsoup.nodes.Document): String? {
        for (script in doc.select("script[type=application/ld+json]")) {
            val content = script.data().trim()
            if (content.isBlank()) continue
            try {
                val parsed = json.parseToJsonElement(content)
                val recipeElement = findRecipeInJsonElement(parsed) ?: continue
                return recipeElement.toString()
            } catch (e: Exception) {
                android.util.Log.w("GeminiParser", "Failed to parse JSON-LD block: ${e.message}")
            }
        }
        return null
    }

    private fun findRecipeInJsonElement(element: JsonElement): JsonElement? {
        return when (element) {
            is JsonObject -> {
                val typeVal = element["@type"]
                if (typeVal != null) {
                    val typeStr = try { typeVal.jsonPrimitive.content } catch (_: Exception) { typeVal.toString() }
                    if (typeStr.contains("Recipe", ignoreCase = true)) return element
                }
                element.values.firstNotNullOfOrNull { findRecipeInJsonElement(it) }
            }
            is JsonArray -> element.firstNotNullOfOrNull { findRecipeInJsonElement(it) }
            else -> null
        }
    }

    // ─────────────────────────────────────────────────
    //  Response parsing
    // ─────────────────────────────────────────────────

    private fun parseJsonResponse(responseText: String): Result<Recipe> {
        android.util.Log.d("GeminiParser", "AI response (first 300 chars): ${responseText.take(300)}")
        val match = Regex("\\{.*\\}", RegexOption.DOT_MATCHES_ALL).find(responseText)
        val cleanJson = match?.value ?: responseText.trim()
        val dto = json.decodeFromString<RecipeDto>(cleanJson)
        if (dto.error?.isNotEmpty() == true) return Result.failure(Exception("AI Error: ${dto.error}"))
        return Result.success(dto.toRecipe())
    }

    // ─────────────────────────────────────────────────
    //  Prompt builder
    // ─────────────────────────────────────────────────

    private fun buildPrompt(text: String, existingIngredients: List<String>, isImage: Boolean = false): String {
        val ingredientsCtx = if (existingIngredients.isNotEmpty()) {
            "Se un ingrediente nella ricetta è uguale o molto simile a uno di questa lista (es. singolare/plurale o sinonimi) DEVI usare ESATTAMENTE il nome della lista.\nLista ingredienti noti: ${existingIngredients.joinToString(", ")}"
        } else ""

        val sourceInstruction = if (isImage) {
            "IMMAGINE FORNITA:\nAnalizza visivamente l'immagine (estrai tutto il testo presente).\n$text"
        } else {
            "TESTO/DATI:\n$text"
        }

        return """
        Analizza i dati seguenti e estrai la ricetta. I dati potrebbero essere JSON (schema.org Recipe), testo libero o HTML.
        Regole OBBLIGATORIE:
        1. Correggi maiuscole eccessive, rendi il testo leggibile.
        2. "instructions" deve avere i passi separati da ritorni a capo (es. "1. Primo passo\n2. Secondo passo"). Testo unico senza separazioni NON accettato.
        3. $ingredientsCtx
        4. Calcola i valori nutrizionali per UNA sola porzione. Se presenti nei dati, usali; altrimenti stima.
        5. Calcola indice nutrizionale 1-10 (1=poco salutare, 10=molto salutare).
        6. IMPORTANTE: i campi numerici (servings, prepTimeMinutes, calories, carbohydrates, fats, proteins, nutritionalIndex) devono contenere SOLO numeri senza unità di misura.

        Rispondi SOLO con JSON valido, senza testo aggiuntivo:
        {
          "name": "Nome ricetta in italiano",
          "category": "Categoria (Antipasti|Primi|Secondi|Contorni|Dolci|Pizze|Zuppe|Altro)",
          "servings": 4,
          "prepTimeMinutes": 30,
          "ingredients": [{"name": "ingrediente", "quantity": "320", "unit": "g"}],
          "instructions": "Procedimento passo per passo separato da ritorni a capo",
          "calories": 450,
          "carbohydrates": 45.5,
          "fats": 15.2,
          "proteins": 25.0,
          "nutritionalIndex": 7
        }
        
        Se l'input NON contiene una ricetta, restituisci: {"error": "Nessuna ricetta trovata"}
        
        $sourceInstruction
        """.trimIndent()
    }

    // ─────────────────────────────────────────────────
    //  DTO
    // ─────────────────────────────────────────────────

    @Serializable
    private data class RecipeDto(
        val name: String? = null,
        val category: String? = null,
        val servings: String? = null,
        val prepTimeMinutes: String? = null,
        val ingredients: List<IngredientDto>? = null,
        val instructions: String? = null,
        val calories: String? = null,
        val carbohydrates: String? = null,
        val fats: String? = null,
        val proteins: String? = null,
        val nutritionalIndex: String? = null,
        val error: String? = null
    ) {
        fun toRecipe(): Recipe = Recipe(
            name = name ?: "Nuova Ricetta",
            category = category ?: "Altro",
            servings = servings?.toIntOrNull() ?: 2,
            prepTimeMinutes = prepTimeMinutes?.toIntOrNull() ?: 0,
            ingredients = ingredients?.map {
                RecipeIngredient(
                    name = it.name ?: "",
                    quantity = it.quantityAsString(),
                    unit = it.unit ?: ""
                )
            } ?: emptyList(),
            instructions = instructions ?: "",
            calories = calories?.toIntOrNull() ?: 0,
            carbohydrates = carbohydrates?.replace(",", ".")?.toFloatOrNull() ?: 0f,
            fats = fats?.replace(",", ".")?.toFloatOrNull() ?: 0f,
            proteins = proteins?.replace(",", ".")?.toFloatOrNull() ?: 0f,
            nutritionalIndex = nutritionalIndex?.toIntOrNull() ?: 0
        )
    }

    @Serializable
    private data class IngredientDto(
        val name: String? = null,
        val quantity: JsonElement? = null,
        val unit: String? = null
    ) {
        fun quantityAsString(): String = quantity?.let { q ->
            try { q.jsonPrimitive.content } catch (_: Exception) { q.toString() }
        } ?: ""
    }

    // ─────────────────────────────────────────────────
    //  Error mapping & SSL helpers
    // ─────────────────────────────────────────────────

    private fun mapGeminiError(e: Exception): String {
        val msg = e.localizedMessage ?: e.message ?: ""
        return when {
            msg.contains("503") ||
            msg.contains("UNAVAILABLE", ignoreCase = true) ||
            msg.contains("overloaded", ignoreCase = true) ->
                "Gemini AI è momentaneamente sovraccarico. Riprova tra qualche minuto."

            msg.contains("429") ||
            msg.contains("quota", ignoreCase = true) ||
            msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ->
                "Quota AI esaurita. Attendi qualche minuto e riprova."

            msg.contains("404") ||
            msg.contains("NOT_FOUND", ignoreCase = true) ->
                "Modello AI non disponibile. Controlla la connessione e riprova."

            msg.contains("401") ||
            msg.contains("403") ||
            msg.contains("API_KEY", ignoreCase = true) ->
                "Chiave API non valida o non autorizzata."

            msg.contains("500") ||
            msg.contains("internal", ignoreCase = true) ->
                "Errore interno del server AI. Riprova tra qualche minuto."

            else -> msg.ifBlank { "Errore sconosciuto" }
        }
    }

    private fun sanitizeUrl(url: String): String {
        val trimmed = url.trim()
        return if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)) {
            "https://$trimmed"
        } else {
            trimmed
        }
    }

    private fun getUnsafeSslSocketFactory(): javax.net.ssl.SSLSocketFactory {
        val trustAllCerts = arrayOf<javax.net.ssl.X509TrustManager>(object : javax.net.ssl.X509TrustManager {
            override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = arrayOf()
        })
        val sslContext = javax.net.ssl.SSLContext.getInstance("SSL")
        sslContext.init(null, trustAllCerts, java.security.SecureRandom())
        return sslContext.socketFactory
    }
}

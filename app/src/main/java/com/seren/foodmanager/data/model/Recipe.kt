package com.seren.foodmanager.data.model

data class Recipe(
    val id: String = "",
    val familyId: String = "",
    val name: String = "",
    val category: String = "",          // es. "Primi", "Secondi", "Dolci", "Antipasti"
    val servings: Int = 2,
    val prepTimeMinutes: Int = 0,
    val imageUrl: String = "",
    val ingredients: List<RecipeIngredient> = emptyList(),
    val instructions: String = "",
    val tags: List<String> = emptyList(),
    val createdBy: String = "",         // userId di chi ha creato la ricetta
    val authorName: String = "",        // account/vero nome
    val authorNickname: String = "",    // nickname al momento della creazione
    val createdAt: Long = 0L,
    val rating: Int = 0,                // Voto da 1 a 10
    val usageCount: Int = 0,            // Volte in cui la ricetta è stata inserita nel menu
    val calories: Int = 0,              // Calorie per porzione
    val carbohydrates: Float = 0f,      // Carboidrati per porzione (g)
    val fats: Float = 0f,               // Grassi per porzione (g)
    val proteins: Float = 0f,           // Proteine per porzione (g)
    val nutritionalIndex: Int = 0,      // Indice nutrizionale da 1 a 10
    val notes: String = ""              // Note personali (varianti, consigli per la prossima volta)
)

data class RecipeIngredient(
    val name: String = "",
    val quantity: String = "",          // es. "320", "2", "q.b."
    val unit: String = ""               // es. "g", "ml", "cucchiai", "pz"
)

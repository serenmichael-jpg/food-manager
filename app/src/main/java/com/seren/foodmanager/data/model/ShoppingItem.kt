package com.seren.foodmanager.data.model

data class ShoppingItem(
    val id: String = "",
    val familyId: String = "",
    val name: String = "",
    val quantity: String = "",          // es. "500g", "2 bottiglie", "q.b."
    val category: String = "Altro",     // es. "Verdura", "Carne", "Latticini"
    val checked: Boolean = false,
    val archived: Boolean = false,
    val addedBy: String = "",           // userId di chi l'ha aggiunta
    val source: ItemSource = ItemSource.MANUAL,
    val recipeRef: String = "",         // recipeId se importata da ricetta/menu
    val createdAt: Long = 0L
)

enum class ItemSource {
    MANUAL,     // aggiunta manualmente dall'utente
    FROM_RECIPE, // aggiunta dal dettaglio di una ricetta
    FROM_MENU   // generata automaticamente dal menu settimanale
}

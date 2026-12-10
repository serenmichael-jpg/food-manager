package com.seren.foodmanager.data.model

data class WeeklyPlan(
    val id: String = "",                // e.g., "familyId_2024-W20"
    val familyId: String = "",
    val weekNumber: Int = 0,
    val year: Int = 0,
    val status: WeekStatus = WeekStatus.PLANNING,
    
    // Configurazione dei pasti attivi per questa settimana
    val breakfastEnabled: Boolean = false,
    val snackEnabled: Boolean = false,
    val lunchEnabled: Boolean = true,
    val dinnerEnabled: Boolean = true,
    
    // Vecchie proprietà mantenute esclusivamente per la retro-compatibilità del parsing da JSON Firestore
    val breakfastSlots: Map<String, MealSlot> = emptyMap(),
    val snackSlots: Map<String, MealSlot> = emptyMap(),
    val lunchSlots: Map<String, MealSlot> = emptyMap(),
    val dinnerSlots: Map<String, MealSlot> = emptyMap(),

    // Nuove proprietà List
    val breakfastList: Map<String, List<MealSlot>> = emptyMap(),
    val snackList: Map<String, List<MealSlot>> = emptyMap(),
    val lunchList: Map<String, List<MealSlot>> = emptyMap(),
    val dinnerList: Map<String, List<MealSlot>> = emptyMap(),

    // Flag: true quando usageCount è già stato aggiornato per questa settimana
    // (viene impostato quando la settimana transisce da PLANNING a CURRENT/PAST)
    val usageCountUpdated: Boolean = false,

    // Piatti di questa settimana già portati nella lista della spesa (vedi slotKey).
    // Serve per non aggiungere due volte gli stessi ingredienti, anche da due telefoni diversi.
    val shoppingAddedKeys: List<String> = emptyList()
) {
    /**
     * Tutti i piatti della settimana con pasto e data, comprese le vecchie voci "legacy".
     * Ogni elemento è (mealType, date, slot).
     */
    fun allEntries(): List<Triple<String, String, MealSlot>> {
        val result = mutableListOf<Triple<String, String, MealSlot>>()
        val types = listOf("breakfast", "snack", "lunch", "dinner")
        val dates = (breakfastList.keys + snackList.keys + lunchList.keys + dinnerList.keys +
                breakfastSlots.keys + snackSlots.keys + lunchSlots.keys + dinnerSlots.keys).toSortedSet()
        for (date in dates) for (type in types) {
            getMealsFor(type, date).forEach { result.add(Triple(type, date, it)) }
        }
        return result
    }

    companion object {
        /** Identifica un piatto nel menù: pasto, giorno, ricetta e porzioni. */
        fun slotKey(mealType: String, date: String, slot: MealSlot): String =
            "$mealType|$date|${slot.recipeId}|${slot.servings ?: ""}"
    }

    fun getMealsFor(mealType: String, date: String): List<MealSlot> {
        val legacy = when (mealType) {
            "breakfast" -> breakfastSlots[date]
            "snack" -> snackSlots[date]
            "lunch" -> lunchSlots[date]
            "dinner" -> dinnerSlots[date]
            else -> null
        }
        val newList = when (mealType) {
            "breakfast" -> breakfastList[date]
            "snack" -> snackList[date]
            "lunch" -> lunchList[date]
            "dinner" -> dinnerList[date]
            else -> null
        } ?: emptyList()
        
        return if (legacy != null && !newList.contains(legacy)) listOf(legacy) + newList else newList
    }
}

data class MealSlot(
    val recipeId: String = "",
    val recipeName: String = "",         // denormalizzato per display rapido
    val servings: Int? = null            // numero di persone per questa occorrenza
)

enum class WeekStatus {
    PLANNING,   // settimana futura in pianificazione
    CURRENT,    // settimana in corso
    PAST        // storico
}

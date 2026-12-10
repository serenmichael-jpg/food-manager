package com.seren.foodmanager.data.repository.impl

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.seren.foodmanager.data.model.MealSlot
import com.seren.foodmanager.data.model.WeeklyPlan
import com.seren.foodmanager.data.model.WeekStatus
import com.seren.foodmanager.data.repository.MenuRepository
import com.seren.foodmanager.data.repository.SettingsRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.seren.foodmanager.utils.NotificationHelper
import com.seren.foodmanager.utils.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.firstOrNull

class MenuRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val settingsRepository: SettingsRepository,
    private val auth: FirebaseAuth,
    private val appLogger: AppLogger,
    @ApplicationContext private val context: Context
) : MenuRepository {

    private suspend fun triggerNotification(familyId: String, plan: WeeklyPlan) {
        if (plan.status != WeekStatus.PLANNING) return
        val user = auth.currentUser ?: return
        val nick = settingsRepository.nicknameFlow.firstOrNull()
        val name = nick?.takeIf { it.isNotBlank() } ?: user.displayName ?: "Utente"
        NotificationHelper.scheduleMenuNotification(context, familyId, user.uid, name)
    }

    private fun menuCollection(familyId: String) =
        firestore.collection("families").document(familyId).collection("weeklyMenus")

    private fun weekId(familyId: String, year: Int, weekNumber: Int) =
        "${familyId}_${year}-W${weekNumber.toString().padStart(2, '0')}"

    override fun getWeeklyPlan(familyId: String, year: Int, weekNumber: Int): Flow<WeeklyPlan?> {
        val id = weekId(familyId, year, weekNumber)
        val snapshotFlow = callbackFlow {
            val listener = menuCollection(familyId).document(id)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) { close(error); return@addSnapshotListener }
                    trySend(snapshot)
                }
            awaitClose { listener.remove() }
        }

        return kotlinx.coroutines.flow.combine(
            snapshotFlow,
            settingsRepository.firstDayOfWeekFlow,
            kotlinx.coroutines.flow.combine(
                settingsRepository.breakfastEnabledFlow,
                settingsRepository.snackEnabledFlow,
                settingsRepository.lunchEnabledFlow,
                settingsRepository.dinnerEnabledFlow
            ) { b, s, l, d -> listOf(b, s, l, d) }
        ) { snapshot, firstDayOfWeek, meals ->
            val breakfastEnabled = meals[0]
            val snackEnabled = meals[1]
            val lunchEnabled = meals[2]
            val dinnerEnabled = meals[3]
            
            val today = LocalDate.now()
            val currentWeekFields = WeekFields.of(java.time.DayOfWeek.of(firstDayOfWeek), 4)
            val currentWeek = today.get(currentWeekFields.weekOfWeekBasedYear())
            val currentYear = today.get(currentWeekFields.weekBasedYear())
            val status = when {
                year < currentYear || (year == currentYear && weekNumber < currentWeek) -> WeekStatus.PAST
                year == currentYear && weekNumber == currentWeek -> WeekStatus.CURRENT
                else -> WeekStatus.PLANNING
            }

            if (snapshot?.exists() == true) {
                // Il documento è già stato parzialmente pianificato / salvato in DB
                val plan = snapshot.toObject(WeeklyPlan::class.java)!!
                // Se è in PLANNING, sovrascriviamo coi settaggi attuali per renderla dinamica 
                // rispetto alle nuove impostazioni decise dall'utente
                if (status == WeekStatus.PLANNING) {
                    plan.copy(
                        status = status,
                        breakfastEnabled = breakfastEnabled,
                        snackEnabled = snackEnabled,
                        lunchEnabled = lunchEnabled,
                        dinnerEnabled = dinnerEnabled
                    )
                } else {
                    // Corrente o Passato: mantiene fedelmente ciò che aveva nel DB (se mancava usa i valori base previsti dalla data class)
                    plan.copy(status = status)
                }
            } else {
                // Il documento non esiste
                if (status == WeekStatus.PLANNING) {
                    WeeklyPlan(
                        id = id, familyId = familyId, weekNumber = weekNumber, year = year, status = status,
                        breakfastEnabled = breakfastEnabled,
                        snackEnabled = snackEnabled,
                        lunchEnabled = lunchEnabled,
                        dinnerEnabled = dinnerEnabled
                    )
                } else {
                    // Per settimane attuali/passate vuote senza piano precedentemente salvato
                    WeeklyPlan(
                        id = id, familyId = familyId, weekNumber = weekNumber, year = year, status = status,
                        breakfastEnabled = false,
                        snackEnabled = false,
                        lunchEnabled = true,
                        dinnerEnabled = true
                    )
                }
            }
        }
    }

    override fun getMenuHistory(familyId: String): Flow<List<WeeklyPlan>> {
        val snapshotFlow = callbackFlow {
            val listener = menuCollection(familyId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) { close(error); return@addSnapshotListener }
                    val plans = snapshot?.documents?.mapNotNull { it.toObject(WeeklyPlan::class.java) } ?: emptyList()
                    trySend(plans)
                }
            awaitClose { listener.remove() }
        }

        return kotlinx.coroutines.flow.combine(
            snapshotFlow,
            settingsRepository.firstDayOfWeekFlow
        ) { plans, firstDayOfWeek ->
            val today = LocalDate.now()
            val weekFields = WeekFields.of(java.time.DayOfWeek.of(firstDayOfWeek), 4)
            val currentWeek = today.get(weekFields.weekOfWeekBasedYear())
            val currentYear = today.get(weekFields.weekBasedYear())
            
            plans.map { plan ->
                val calculatedStatus = when {
                    plan.year < currentYear || (plan.year == currentYear && plan.weekNumber < currentWeek) -> WeekStatus.PAST
                    plan.year == currentYear && plan.weekNumber == currentWeek -> WeekStatus.CURRENT
                    else -> WeekStatus.PLANNING
                }
                plan.copy(status = calculatedStatus)
            }
        }
    }

    override suspend fun saveWeeklyPlan(plan: WeeklyPlan) {
        menuCollection(plan.familyId).document(plan.id).set(plan).await()
    }

    override suspend fun assignRecipe(
        plan: WeeklyPlan, date: String,
        mealType: String, recipeId: String, recipeName: String, servings: Int?
    ) {
        val newSlot = MealSlot(recipeId, recipeName, servings)
        val listField = "${mealType}List.$date"
        val docRef = menuCollection(plan.familyId).document(plan.id)
        
        try {
            docRef.update(listField, com.google.firebase.firestore.FieldValue.arrayUnion(newSlot)).await()
        } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
            if (e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND) {
                // Se non esisteva ancora il doc intero, passiamo al set() completo
                val newPlan = when (mealType) {
                    "breakfast" -> plan.copy(breakfastList = plan.breakfastList + (date to listOf(newSlot)))
                    "snack" -> plan.copy(snackList = plan.snackList + (date to listOf(newSlot)))
                    "lunch" -> plan.copy(lunchList = plan.lunchList + (date to listOf(newSlot)))
                    "dinner" -> plan.copy(dinnerList = plan.dinnerList + (date to listOf(newSlot)))
                    else -> plan
                }
                docRef.set(newPlan).await()
            } else {
                throw e
            }
        }

        appLogger.logEvent("assign_recipe_to_menu", mapOf(
            "recipeId" to recipeId,
            "recipeName" to recipeName,
            "mealType" to mealType,
            "date" to date
        ))

        triggerNotification(plan.familyId, plan)
    }

    override suspend fun removeRecipe(
        plan: WeeklyPlan, date: String,
        mealType: String, slot: MealSlot
    ) {
        val docRef = menuCollection(plan.familyId).document(plan.id)
        val listKey = "${mealType}List"
        val legacyKey = "${mealType}Slots"
        val legacyFieldPath = com.google.firebase.firestore.FieldPath.of(legacyKey, date)

        // Usa una transazione per leggere la lista attuale da Firestore,
        // filtrare manualmente lo slot e riscrivere.
        // Questo evita il problema di arrayRemove che richiede uguaglianza esatta
        // tra l'oggetto passato e quello salvato (i null vengono omessi da Firestore
        // e causano mismatch silenzioso).
        try {
            firestore.runTransaction { tx ->
                val snapshot = tx.get(docRef)

                // Recupera la lista attuale da Firestore per questa data
                @Suppress("UNCHECKED_CAST")
                val outerMap = snapshot.get(listKey) as? Map<String, List<Map<String, Any?>>>
                val currentList: List<Map<String, Any?>> = outerMap?.get(date) ?: emptyList()

                // Filtra: rimuove la prima voce che corrisponde per recipeName (e recipeId se non vuoto)
                val filteredList = currentList.filterIndexed { index, map ->
                    val matchByName = map["recipeName"] == slot.recipeName
                    val matchById = slot.recipeId.isNotEmpty() && map["recipeId"] == slot.recipeId
                    val isMatch = if (slot.recipeId.isNotEmpty()) matchById && matchByName else matchByName
                    // Mantieni tutte le voci tranne la prima che corrisponde
                    if (isMatch && index == currentList.indexOfFirst {
                            val n = it["recipeName"] == slot.recipeName
                            val i = slot.recipeId.isNotEmpty() && it["recipeId"] == slot.recipeId
                            if (slot.recipeId.isNotEmpty()) i && n else n
                        }) false else true
                }

                val listFieldPath = com.google.firebase.firestore.FieldPath.of(listKey, date)
                tx.update(docRef, listFieldPath, filteredList)

                // Cancella anche il campo legacy se presente
                if (snapshot.contains(legacyFieldPath)) {
                    tx.update(docRef, legacyFieldPath, com.google.firebase.firestore.FieldValue.delete())
                }
            }.await()
        } catch (e: Exception) {
            // Se il documento non esiste non c'è nulla da rimuovere
        }

        appLogger.logEvent("remove_recipe_from_menu", mapOf(
            "recipeId" to slot.recipeId,
            "recipeName" to slot.recipeName,
            "mealType" to mealType,
            "date" to date
        ))

        triggerNotification(plan.familyId, plan)
    }

    override suspend fun updateUsageCountsIfNeeded(plan: WeeklyPlan) {
        // Esegue solo se la settimana non è più in PLANNING e i contatori non sono stati ancora aggiornati
        if (plan.status == WeekStatus.PLANNING || plan.usageCountUpdated) return

        // Raccoglie tutti i recipeId presenti nel piano (da tutti i pasti e giorni)
        val allMealLists = listOf(plan.breakfastList, plan.snackList, plan.lunchList, plan.dinnerList)
        val allLegacySlots = listOf(plan.breakfastSlots, plan.snackSlots, plan.lunchSlots, plan.dinnerSlots)

        val recipeIds = mutableSetOf<String>()
        allMealLists.forEach { mealMap ->
            mealMap.values.forEach { slots ->
                slots.mapNotNullTo(recipeIds) { it.recipeId.takeIf { id -> id.isNotEmpty() } }
            }
        }
        allLegacySlots.forEach { slotMap ->
            slotMap.values.mapNotNullTo(recipeIds) { it.recipeId.takeIf { id -> id.isNotEmpty() } }
        }

        // Incrementa usageCount per ogni ricetta univoca presente nel piano
        recipeIds.forEach { recipeId ->
            try {
                firestore.collectionGroup("recipes")
                    .whereEqualTo("id", recipeId)
                    .get().await()
                    .documents.forEach { doc ->
                        doc.reference.update("usageCount", com.google.firebase.firestore.FieldValue.increment(1)).await()
                    }
            } catch (e: Exception) {
                // Ignora se la ricetta non esiste più
            }
        }

        // Marca il piano come già aggiornato per non ripetere l'operazione
        try {
            menuCollection(plan.familyId).document(plan.id)
                .update("usageCountUpdated", true).await()
        } catch (e: Exception) {
            // Ignora
        }
    }
}

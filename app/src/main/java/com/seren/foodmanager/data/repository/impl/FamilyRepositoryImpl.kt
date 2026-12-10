package com.seren.foodmanager.data.repository.impl

import com.google.firebase.firestore.FirebaseFirestore
import com.seren.foodmanager.data.model.FamilyGroup
import com.seren.foodmanager.data.repository.FamilyRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject

class FamilyRepositoryImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : FamilyRepository {

    private val familiesCollection = firestore.collection("families")

    override fun getFamilyGroup(userId: String): Flow<FamilyGroup?> = callbackFlow {
        val listener = familiesCollection
            .whereArrayContains("memberIds", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val family = snapshot?.documents?.firstOrNull()?.toObject(FamilyGroup::class.java)
                trySend(family)
            }
        awaitClose { listener.remove() }
    }

    override fun getFamilyById(familyId: String): Flow<FamilyGroup?> = callbackFlow {
        val listener = familiesCollection.document(familyId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val family = snapshot?.toObject(FamilyGroup::class.java)
                trySend(family)
            }
        awaitClose { listener.remove() }
    }

    override suspend fun createFamily(name: String, userId: String): FamilyGroup {
        val id = UUID.randomUUID().toString()
        val inviteCode = generateInviteCode()
        val family = FamilyGroup(
            id = id,
            name = name,
            memberIds = listOf(userId),
            inviteCode = inviteCode,
            createdAt = System.currentTimeMillis()
        )
        familiesCollection.document(id).set(family).await()
        return family
    }

    override suspend fun joinFamily(inviteCode: String, userId: String): Result<FamilyGroup> {
        return try {
            val query = familiesCollection
                .whereEqualTo("inviteCode", inviteCode.uppercase())
                .get().await()
            val doc = query.documents.firstOrNull()
                ?: return Result.failure(Exception("Codice invito non trovato"))
            val family = doc.toObject(FamilyGroup::class.java)
                ?: return Result.failure(Exception("Errore nel caricamento della famiglia"))
            // Add user to family
            val updatedMembers = (family.memberIds + userId).distinct()
            doc.reference.update("memberIds", updatedMembers).await()
            Result.success(family.copy(memberIds = updatedMembers))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun addFriendFamily(currentFamilyId: String, inviteCode: String): Result<Unit> {
        return try {
            val query = familiesCollection
                .whereEqualTo("inviteCode", inviteCode.uppercase())
                .get().await()
            val doc = query.documents.firstOrNull()
                ?: return Result.failure(Exception("Codice invito non trovato"))
            val friendFamily = doc.toObject(FamilyGroup::class.java)
                ?: return Result.failure(Exception("Errore nel caricamento della famiglia"))

            if (friendFamily.id == currentFamilyId) {
                return Result.failure(Exception("Non puoi aggiungere la tua stessa famiglia"))
            }

            val currentDoc = familiesCollection.document(currentFamilyId).get().await()
            val currentFamily = currentDoc.toObject(FamilyGroup::class.java)
                ?: return Result.failure(Exception("Sincronizzazione fallita (famiglia corrente non trovata)"))

            if (currentFamily.friendFamilyIds.contains(friendFamily.id)) {
                return Result.failure(Exception("Questa famiglia è già tra i tuoi amici"))
            }

            val updatedFriends = (currentFamily.friendFamilyIds + friendFamily.id).distinct()
            currentDoc.reference.update("friendFamilyIds", updatedFriends).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun getFriendFamilies(currentFamilyId: String): Flow<List<FamilyGroup>> = callbackFlow {
        val listener = familiesCollection.document(currentFamilyId).addSnapshotListener { snapshot, error ->
            if (error != null) { close(error); return@addSnapshotListener }
            val currentFamily = snapshot?.toObject(FamilyGroup::class.java)
            val friendIds = currentFamily?.friendFamilyIds ?: emptyList()
            if (friendIds.isEmpty()) {
                trySend(emptyList())
            } else {
                familiesCollection.whereIn("id", friendIds).get()
                    .addOnSuccessListener { friendsSnap ->
                        val friendFamilies = friendsSnap.documents.mapNotNull { doc -> doc.toObject(FamilyGroup::class.java) }
                        trySend(friendFamilies)
                    }.addOnFailureListener { e ->
                        close(e)
                    }
            }
        }
        awaitClose { listener.remove() }
    }

    private fun generateInviteCode(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return (1..6).map { chars.random() }.joinToString("")
    }
}

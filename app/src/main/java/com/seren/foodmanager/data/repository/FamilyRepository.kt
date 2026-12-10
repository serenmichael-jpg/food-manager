package com.seren.foodmanager.data.repository

import com.seren.foodmanager.data.model.FamilyGroup
import kotlinx.coroutines.flow.Flow

interface FamilyRepository {
    fun getFamilyGroup(userId: String): Flow<FamilyGroup?>
    fun getFamilyById(familyId: String): Flow<FamilyGroup?>
    suspend fun createFamily(name: String, userId: String): FamilyGroup
    suspend fun joinFamily(inviteCode: String, userId: String): Result<FamilyGroup>
    suspend fun addFriendFamily(currentFamilyId: String, inviteCode: String): Result<Unit>
    fun getFriendFamilies(currentFamilyId: String): Flow<List<FamilyGroup>>
}

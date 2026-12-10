package com.seren.foodmanager.data.repository

interface AuthRepository {
    fun getCurrentUserId(): String?
    suspend fun signOut()
}

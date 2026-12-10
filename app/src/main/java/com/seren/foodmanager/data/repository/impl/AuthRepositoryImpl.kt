package com.seren.foodmanager.data.repository.impl

import com.google.firebase.auth.FirebaseAuth
import com.seren.foodmanager.data.repository.AuthRepository
import javax.inject.Inject

class AuthRepositoryImpl @Inject constructor(
    private val auth: FirebaseAuth
) : AuthRepository {
    override fun getCurrentUserId(): String? = auth.currentUser?.uid
    override suspend fun signOut() = auth.signOut()
}

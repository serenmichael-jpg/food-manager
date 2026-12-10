package com.seren.foodmanager.ui.viewmodel

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.seren.foodmanager.data.model.FamilyGroup
import com.seren.foodmanager.data.repository.AuthRepository
import com.seren.foodmanager.data.repository.FamilyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AuthState {
    object Loading : AuthState()
    object Unauthenticated : AuthState()
    data class NeedsFamily(val userId: String) : AuthState()
    data class Authenticated(val userId: String, val familyId: String) : AuthState()
    data class Error(val message: String) : AuthState()
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val familyRepository: FamilyRepository,
    private val firebaseAuth: FirebaseAuth
) : ViewModel() {

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    val currentFamilyId: String?
        get() = (_authState.value as? AuthState.Authenticated)?.familyId

    init {
        checkAuthState()
    }

    private fun checkAuthState() {
        val userId = authRepository.getCurrentUserId()
        if (userId == null) {
            _authState.value = AuthState.Unauthenticated
            return
        }
        viewModelScope.launch {
            try {
                familyRepository.getFamilyGroup(userId).collect { family ->
                    _authState.value = if (family != null) {
                        AuthState.Authenticated(userId, family.id)
                    } else {
                        AuthState.NeedsFamily(userId)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("AuthViewModel", "Firestore error: ", e)
                _authState.value = AuthState.Error("Errore connessione database: ${e.message}")
            }
        }
    }

    fun signInWithGoogle(context: Context, webClientId: String) {
        viewModelScope.launch {
            _authState.value = AuthState.Loading
            try {
                val credentialManager = CredentialManager.create(context)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = credentialManager.getCredential(context, request)
                val googleIdToken = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
                val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                firebaseAuth.signInWithCredential(firebaseCredential).addOnSuccessListener {
                    checkAuthState()
                }.addOnFailureListener { e ->
                    _authState.value = AuthState.Error("Errore login: ${e.message}")
                }
            } catch (e: GetCredentialException) {
                android.util.Log.e("AuthViewModel", "GetCredentialException: ", e)
                _authState.value = AuthState.Error("Errore salvataggio credenziali: ${e.message}")
            }
        }
    }

    fun createFamily(name: String) {
        val userId = authRepository.getCurrentUserId() ?: return
        viewModelScope.launch {
            try {
                familyRepository.createFamily(name, userId)
                // State will update via Flow
            } catch (e: Exception) {
                _authState.value = AuthState.Error("Errore creazione famiglia: ${e.message}")
            }
        }
    }

    fun joinFamily(inviteCode: String) {
        val userId = authRepository.getCurrentUserId() ?: return
        viewModelScope.launch {
            val result = familyRepository.joinFamily(inviteCode, userId)
            if (result.isFailure) {
                _authState.value = AuthState.Error(result.exceptionOrNull()?.message ?: "Errore")
            }
            // On success state updates via Flow
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _authState.value = AuthState.Unauthenticated
        }
    }
}

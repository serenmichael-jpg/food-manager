package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.model.FamilyGroup
import com.seren.foodmanager.data.repository.FamilyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FriendsViewModel @Inject constructor(
    private val familyRepository: FamilyRepository
) : ViewModel() {

    private val _friends = MutableStateFlow<List<FamilyGroup>>(emptyList())
    val friends: StateFlow<List<FamilyGroup>> = _friends.asStateFlow()

    private val _addFriendResult = MutableStateFlow<Result<Unit>?>(null)
    val addFriendResult: StateFlow<Result<Unit>?> = _addFriendResult.asStateFlow()

    fun loadFriends(familyId: String) {
        viewModelScope.launch {
            familyRepository.getFriendFamilies(familyId).collect {
                _friends.value = it
            }
        }
    }

    fun addFriend(currentFamilyId: String, inviteCode: String) {
        viewModelScope.launch {
            _addFriendResult.value = familyRepository.addFriendFamily(currentFamilyId, inviteCode)
        }
    }

    fun resetAddResult() {
        _addFriendResult.value = null
    }
}

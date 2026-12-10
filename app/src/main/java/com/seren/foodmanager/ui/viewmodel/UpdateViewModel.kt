package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.update.AppUpdater
import com.seren.foodmanager.data.update.AvailableUpdate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    object UpToDate : UpdateState()
    data class Available(val update: AvailableUpdate) : UpdateState()
    data class Downloading(val update: AvailableUpdate, val progress: Float) : UpdateState()
    data class Ready(val update: AvailableUpdate, val file: File) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updater: AppUpdater
) : ViewModel() {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    val isConfigured get() = updater.isConfigured

    /** [silent]: all'avvio non mostra errori o "già aggiornata". */
    fun check(silent: Boolean = false) {
        if (!updater.isConfigured) {
            if (!silent) _state.value = UpdateState.Error("Aggiornamenti non configurati in questa versione")
            return
        }
        if (_state.value is UpdateState.Downloading) return
        viewModelScope.launch {
            if (!silent) _state.value = UpdateState.Checking
            updater.checkForUpdate()
                .onSuccess { update ->
                    _state.value = when {
                        update != null -> UpdateState.Available(update)
                        silent -> UpdateState.Idle
                        else -> UpdateState.UpToDate
                    }
                }
                .onFailure { e ->
                    _state.value = if (silent) UpdateState.Idle
                    else UpdateState.Error(e.message ?: "Controllo aggiornamenti fallito")
                }
        }
    }

    fun downloadAndInstall(update: AvailableUpdate) {
        viewModelScope.launch {
            _state.value = UpdateState.Downloading(update, 0f)
            updater.download(update) { p -> _state.value = UpdateState.Downloading(update, p) }
                .onSuccess { file ->
                    _state.value = UpdateState.Ready(update, file)
                    updater.install(file)
                }
                .onFailure { e -> _state.value = UpdateState.Error(e.message ?: "Download fallito") }
        }
    }

    fun install(file: File) = updater.install(file)

    fun dismiss() { _state.value = UpdateState.Idle }
}

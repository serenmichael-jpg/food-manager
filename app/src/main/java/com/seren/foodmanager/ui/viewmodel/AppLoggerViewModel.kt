package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import com.seren.foodmanager.utils.AppLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AppLoggerViewModel @Inject constructor(
    val logger: AppLogger
) : ViewModel() {
    
    fun logEvent(eventName: String, params: Map<String, Any> = emptyMap()) {
        logger.logEvent(eventName, params)
    }
}

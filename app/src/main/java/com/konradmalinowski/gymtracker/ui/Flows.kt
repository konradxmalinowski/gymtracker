package com.konradmalinowski.gymtracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** Screen state that stops reading the database shortly after the screen is gone. Null means "not loaded yet". */
context(model: ViewModel)
fun <T> Flow<T>.asState(): StateFlow<T?> = stateIn(model.viewModelScope, SharingStarted.WhileSubscribed(5000), null)

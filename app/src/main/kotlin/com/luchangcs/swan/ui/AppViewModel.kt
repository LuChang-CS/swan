package com.luchangcs.swan.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.UiSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val scanner: LibraryScanner,
) : ViewModel() {
    val ui: StateFlow<UiSettings> = settings.ui.stateIn(viewModelScope, SharingStarted.Eagerly, UiSettings())
    val fontVersion: StateFlow<Int> = settings.fontVersion

    /** null while loading. */
    val onboarded: StateFlow<Boolean?> = settings.onboarded.map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // Incremental scan on every start once the user has been onboarded.
        viewModelScope.launch {
            if (settings.onboarded.first()) scanner.scan()
        }
    }

    fun finishOnboarding() {
        viewModelScope.launch {
            settings.setOnboarded()
            scanner.scan()
        }
    }
}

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
    lyricsSearch: com.luchangcs.swan.core.data.repository.LyricsSearch,
    tagEditor: com.luchangcs.swan.core.data.tags.TagEditorRepository,
) : ViewModel() {
    /** null until read from disk, so the first frame already uses the user's theme. */
    val ui: StateFlow<UiSettings?> = settings.ui.map<UiSettings, UiSettings?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val fontVersion: StateFlow<Int> = settings.fontVersion

    /** null while loading. */
    val onboarded: StateFlow<Boolean?> = settings.onboarded.map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val scanState = scanner.state

    /** True once everything the first frame depends on has loaded (the launch splash stays up until then). */
    val ready: Boolean get() = ui.value != null && onboarded.value != null

    init {
        lyricsSearch.start()
        viewModelScope.launch { tagEditor.recoverInterruptedWrites() }
        // Incremental scan on every start once the user has been onboarded, after the first screens have drawn.
        viewModelScope.launch {
            if (settings.onboarded.first()) {
                kotlinx.coroutines.delay(STARTUP_SCAN_DELAY_MS)
                scanner.scanInBackground()
            }
        }
    }

    fun finishOnboarding() {
        viewModelScope.launch {
            settings.setOnboarded()
            scanner.scanInBackground()
        }
    }

    fun rescan() {
        scanner.scanInBackground()
    }

    fun removeMissing() {
        viewModelScope.launch { scanner.removeHeld() }
    }

    fun keepMissing() = scanner.keepHeld()

    private var noticed: com.luchangcs.swan.core.model.ScanState.Finished? = null

    /** True if [s] was already announced (the screen was recreated, e.g. on rotation). */
    fun consumeNotice(s: com.luchangcs.swan.core.model.ScanState.Finished): Boolean {
        // held / removed may change afterwards (the user answered a prompt); it's still the same scan.
        val seen = noticed
        if (seen != null && seen.durationMs == s.durationMs && seen.added == s.added && seen.total == s.total) return true
        noticed = s
        return false
    }

    private companion object {
        const val STARTUP_SCAN_DELAY_MS = 1_500L
    }
}

package com.luchangcs.swan.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.repository.LyricsSearch
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.data.scan.StorageAccess
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.ThisInstall
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.data.tags.TagEditorRepository
import com.luchangcs.swan.core.model.ScanState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val scanner: LibraryScanner,
    lyricsSearch: LyricsSearch,
    tagEditor: TagEditorRepository,
) : ViewModel() {
    /** null until read from disk, so the first frame already uses the user's theme. */
    val ui: StateFlow<UiSettings?> = settings.uiLoaded
    val fontVersion: StateFlow<Int> = settings.fontVersion

    private val hadAccess = MutableStateFlow(
        ThisInstall.hadAccess(context) || StorageAccess.hasAudioAccess(context).also { if (it) ThisInstall.noteAccess(context) },
    )

    /**
     * null while loading. Settings Android restored into a new install say Swan was set up, but the permissions didn't
     * come back with them: it starts on the welcome screen again (the restored library, playlists and history stay).
     */
    val onboarded: StateFlow<Boolean?> = combine(settings.onboarded, hadAccess) { done, access -> done && access }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val scanState = scanner.state

    /** True once everything the first frame depends on has loaded (the launch splash stays up until then). */
    val ready: Boolean get() = ui.value != null && onboarded.value != null

    init {
        lyricsSearch.start()
        viewModelScope.launch { tagEditor.recoverInterruptedWrites() }
        // Incremental scan on every start once the user has been onboarded, after the first screens have drawn.
        viewModelScope.launch {
            if (onboarded.filterNotNull().first()) {
                delay(STARTUP_SCAN_DELAY_MS)
                scanner.scanInBackground()
            }
        }
    }

    fun finishOnboarding() {
        if (StorageAccess.hasAudioAccess(context)) ThisInstall.noteAccess(context)
        hadAccess.value = true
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

    private var noticed: ScanState.Finished? = null

    /** True if [s] was already announced (the screen was recreated, e.g. on rotation). */
    fun consumeNotice(s: ScanState.Finished): Boolean {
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

package com.luchangcs.swan.core.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Replaces the title the media session reports (notification, lock screen, Bluetooth / car displays)
 * while set — used for "car lyrics", which show the current lyric line where head units only show a title.
 */
@Singleton
class SessionTitleOverride @Inject constructor() {
    private val _title = MutableStateFlow<String?>(null)
    val title: StateFlow<String?> = _title.asStateFlow()

    fun set(title: String?) {
        _title.value = title?.takeIf { it.isNotBlank() }
    }
}

package com.luchangcs.swan.core.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * State shared between [PlaybackService] and [PlayerController] (same process) that the Media3 player does not
 * model itself: Swan implements shuffle by reordering the queue so the visible queue is the real play order.
 */
@Singleton
class SharedPlaybackState @Inject constructor() {
    @Volatile var shuffled: Boolean = false
    @Volatile var originalOrder: List<Long> = emptyList()

    private val _sleepTimer = MutableStateFlow<SleepTimer?>(null)
    val sleepTimer: StateFlow<SleepTimer?> = _sleepTimer.asStateFlow()

    fun setSleepTimer(timer: SleepTimer?) {
        _sleepTimer.value = timer
    }
}

/**
 * @param endsAt wall clock time (ms) when playback should stop.
 * @param finishCurrentSong keep playing until the current song ends after [endsAt].
 */
data class SleepTimer(val endsAt: Long, val finishCurrentSong: Boolean, val fadeOut: Boolean = true)

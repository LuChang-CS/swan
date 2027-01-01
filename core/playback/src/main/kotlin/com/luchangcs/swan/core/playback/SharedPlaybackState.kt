package com.luchangcs.swan.core.playback

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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
    private val _shuffledState = MutableStateFlow(false)
    /** Observable form of [shuffled] (the notification's shuffle button follows it). */
    val shuffledState: StateFlow<Boolean> = _shuffledState.asStateFlow()
    var shuffled: Boolean
        get() = _shuffledState.value
        set(value) { _shuffledState.value = value }
    @Volatile var originalOrder: List<Long> = emptyList()
    /** The user changed the queue by hand (play next, add, move, remove) since it was last replaced. */
    @Volatile var queueEdited: Boolean = false
    @Volatile var audioSessionId: Int = 0

    /** True once the running service has put the saved queue back (or found none). */
    val queueRestored = MutableStateFlow(false)

    private val _sleepTimer = MutableStateFlow<SleepTimer?>(null)
    val sleepTimer: StateFlow<SleepTimer?> = _sleepTimer.asStateFlow()

    fun setSleepTimer(timer: SleepTimer?) {
        _sleepTimer.value = timer
    }

    private val _abRepeat = MutableStateFlow<AbRepeat?>(null)
    val abRepeat: StateFlow<AbRepeat?> = _abRepeat.asStateFlow()

    fun setAbRepeat(value: AbRepeat?) {
        _abRepeat.value = value
    }

    private val _issues = MutableSharedFlow<PlaybackIssue>(extraBufferCapacity = 4)
    /** One-off problems for the UI to show (a song that couldn't be played and was skipped). */
    val issues: SharedFlow<PlaybackIssue> = _issues

    fun report(issue: PlaybackIssue) {
        _issues.tryEmit(issue)
    }
}

data class PlaybackIssue(val title: String, val kind: Kind) {
    enum class Kind { NEEDS_DECODER_PACK, FAILED }
}

/** Loop between [startMs] and [endMs] of one song; [endMs] is null while only A is set. */
data class AbRepeat(val songId: Long, val startMs: Long, val endMs: Long?)

/**
 * @param endsAt wall clock time (ms) when playback should stop.
 * @param finishCurrentSong keep playing until the current song ends after [endsAt].
 */
data class SleepTimer(val endsAt: Long, val finishCurrentSong: Boolean, val fadeOut: Boolean = true)

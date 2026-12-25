package com.luchangcs.swan.core.playback

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.StatsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Measures real listening time per queue item (pauses and seeks excluded) and records play events. */
internal class PlayStatsTracker(
    private val player: Player,
    private val scope: CoroutineScope,
    private val library: LibraryRepository,
    private val stats: StatsRepository,
) : Player.Listener {
    private var songId: Long? = null
    private var startedAt = 0L
    private var accumulated = 0L
    private var playingSince: Long? = null

    init {
        begin(player.currentMediaItem)
        if (player.isPlaying) playingSince = SystemClock.elapsedRealtime()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            if (playingSince == null) playingSince = SystemClock.elapsedRealtime()
        } else {
            pauseClock()
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val reachedEnd = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
        finish(reachedEnd)
        begin(mediaItem)
        if (player.isPlaying) playingSince = SystemClock.elapsedRealtime()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_ENDED) {
            finish(reachedEnd = true)
            begin(null)
        }
    }

    fun release() = finish(reachedEnd = false)

    private fun pauseClock() {
        playingSince?.let { accumulated += SystemClock.elapsedRealtime() - it }
        playingSince = null
    }

    private fun begin(item: MediaItem?) {
        songId = MediaItems.songId(item)
        startedAt = System.currentTimeMillis()
        accumulated = 0
        playingSince = null
    }

    private fun finish(reachedEnd: Boolean) {
        pauseClock()
        val id = songId ?: return
        val played = accumulated
        val start = startedAt
        songId = null
        if (played < StatsRepository.MIN_RECORD_MS) return
        scope.launch {
            val song = library.songsByIds(listOf(id)).firstOrNull() ?: return@launch
            stats.recordPlay(song, start, played, reachedEnd, source = null)
        }
    }
}

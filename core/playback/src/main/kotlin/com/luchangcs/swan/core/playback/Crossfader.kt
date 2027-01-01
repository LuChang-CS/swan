package com.luchangcs.swan.core.playback

import android.content.Context
import android.media.AudioDeviceInfo
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.MediaSource
import com.luchangcs.swan.core.playback.audio.AudioEffects
import com.luchangcs.swan.core.playback.audio.EffectsParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What the crossfader needs to know about the user's settings at the moment a fade could start. */
data class CrossfadeConfig(
    val durationMs: Long,
    /** Keep consecutive tracks of one album gapless (live albums, classical) when playing in order. */
    val keepAlbumsGapless: Boolean,
    /** False while something else owns the end of the track (A-B repeat, "stop after this song"). */
    val allowed: Boolean,
)

/**
 * Crossfade with a second "incoming" player. Near the end of the current track the next track starts on the
 * incoming player and both volumes follow equal-power curves. When the main player reaches the end it moves to the
 * next item and seeks to where the incoming player is, then the incoming player hands over and stops. The media
 * session (notification, controllers, statistics) only ever sees the main player, so its state stays consistent.
 */
@UnstableApi
internal class Crossfader(
    private val context: Context,
    private val main: ExoPlayer,
    /** Sets the main player's volume; the incoming player follows its [VolumeMixer.shared] part. */
    private val mixer: VolumeMixer,
    private val scope: CoroutineScope,
    private val mediaSourceFactory: () -> MediaSource.Factory,
    private val config: () -> CrossfadeConfig,
    /** DSP settings for the incoming track (EQ of the current output + that track's ReplayGain). */
    private val paramsFor: suspend (MediaItem) -> EffectsParams,
    private val isSameAlbumInOrder: (MediaItem, MediaItem) -> Boolean,
) : Player.Listener {
    private enum class Phase { IDLE, FADING, HANDOVER }

    private val incomingEffects = AudioEffects()
    private var incoming: ExoPlayer? = null
    private var phase = Phase.IDLE
    private var fadingFromIndex = C.INDEX_UNSET
    private var monitor: Job? = null
    private var ownSeek = false

    /** Kept the same as the main player's so the overlap plays on the same device. */
    var preferredAudioDevice: AudioDeviceInfo? = null
        set(value) {
            field = value
            incoming?.setPreferredAudioDevice(value)
        }

    fun start() {
        main.addListener(this)
        monitor = scope.launch { watch() }
    }

    fun release() {
        monitor?.cancel()
        main.removeListener(this)
        incoming?.release()
        incoming = null
    }

    private fun incomingPlayer(): ExoPlayer = incoming ?: run {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(incomingEffects.processor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .build()
        }.setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(mediaSourceFactory())
            // Audio focus stays with the main player; this one only lives for a few seconds at a time.
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
            .build()
            .also {
                it.setPreferredAudioDevice(preferredAudioDevice)
                incoming = it
            }
    }

    private suspend fun watch() {
        while (scope.isActive) {
            when (phase) {
                Phase.IDLE -> {
                    delay(if (main.isPlaying) 100 else 400)
                    maybeStart()
                }
                Phase.FADING -> {
                    delay(30)
                    stepFade()
                }
                Phase.HANDOVER -> {
                    delay(20)
                    handOver()
                }
            }
        }
    }

    private suspend fun maybeStart() {
        val cfg = config()
        if (cfg.durationMs <= 0 || !cfg.allowed || !main.isPlaying) return
        // The incoming player plays at normal speed and pitch: a changed one would jump in the middle of the overlap.
        if (main.repeatMode == Player.REPEAT_MODE_ONE || main.playbackParameters.speed != 1f || main.playbackParameters.pitch != 1f) return
        val duration = main.duration
        if (duration == C.TIME_UNSET || duration < cfg.durationMs * 3) return
        val remaining = duration - main.currentPosition
        if (remaining > cfg.durationMs || remaining < 400) return
        val nextIndex = main.nextMediaItemIndex
        val currentIndex = main.currentMediaItemIndex
        // A one-song queue on repeat would fade into itself.
        if (nextIndex == C.INDEX_UNSET || nextIndex == currentIndex) return
        val current = main.currentMediaItem ?: return
        val next = main.getMediaItemAt(nextIndex)
        if (cfg.keepAlbumsGapless && isSameAlbumInOrder(current, next)) return
        if (fadingFromIndex == currentIndex) return

        val params = paramsFor(next)
        // The queue may have changed (or playback stopped) while the parameters were loading.
        if (!main.isPlaying || main.currentMediaItemIndex != currentIndex || main.nextMediaItemIndex != nextIndex ||
            main.getMediaItemAt(nextIndex).mediaId != next.mediaId
        ) return
        val player = incomingPlayer()
        incomingEffects.params = params
        player.setMediaItem(next)
        player.volume = 0f
        player.prepare()
        player.play()
        fadingFromIndex = main.currentMediaItemIndex
        phase = Phase.FADING
    }

    private fun stepFade() {
        val player = incoming ?: return cancel()
        val duration = main.duration
        if (duration == C.TIME_UNSET) return
        val fadeMs = config().durationMs.coerceAtLeast(1)
        val p = (1f - (duration - main.currentPosition).toFloat() / fadeMs).coerceIn(0f, 1f)
        // Equal-power curves keep perceived loudness steady through the overlap.
        mixer.crossfade = cos(p * PI / 2).toFloat()
        if (player.isPlaying) player.volume = sin(p * PI / 2).toFloat() * mixer.shared
    }

    private suspend fun handOver() {
        val player = incoming ?: return cancel()
        if (!main.isPlaying || main.playbackState != Player.STATE_READY) return
        // Both now play the same track at (almost) the same spot; a 40 ms swap hides the tiny offset.
        for (i in 1..4) {
            mixer.crossfade = i / 4f
            player.volume = (1f - i / 4f) * mixer.shared
            delay(10)
        }
        player.stop()
        phase = Phase.IDLE
    }

    private fun cancel() {
        incoming?.stop()
        mixer.crossfade = 1f
        phase = Phase.IDLE
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (phase != Phase.FADING) {
            fadingFromIndex = C.INDEX_UNSET
            return
        }
        val player = incoming
        // Only hand over if the main player really moved on to the song that is fading in (not after a queue edit).
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && player != null && player.isPlaying &&
            mediaItem?.mediaId == player.currentMediaItem?.mediaId
        ) {
            mixer.crossfade = 0f
            ownSeek = true
            main.seekTo(player.currentPosition + HANDOVER_LEAD_MS)
            phase = Phase.HANDOVER
        } else {
            cancel()
        }
        fadingFromIndex = C.INDEX_UNSET
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason != Player.DISCONTINUITY_REASON_SEEK) return
        if (ownSeek) {
            ownSeek = false
            return
        }
        // The user seeked: an unfinished fade no longer matches what's playing.
        if (phase != Phase.IDLE) cancel()
        fadingFromIndex = C.INDEX_UNSET
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady && phase != Phase.IDLE) cancel()
    }

    // A call, the assistant or an alarm pauses the main player through audio focus without changing playWhenReady;
    // the incoming player has no focus of its own and must stop too.
    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE && phase != Phase.IDLE) cancel()
    }

    private companion object {
        /** Seeking and restarting the main player's audio track takes a moment; aim slightly ahead. */
        const val HANDOVER_LEAD_MS = 60L
    }
}

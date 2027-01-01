package com.luchangcs.swan.core.playback

import android.os.SystemClock
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.luchangcs.swan.core.data.settings.AudioSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

/**
 * The player the media session (notification, headset, car, other apps) works through: pause / resume with a short
 * volume ramp (Settings › Audio), the user's choice of what "previous" does, and the lyric line as the title on car
 * screens.
 */
@UnstableApi
internal class FadingPlayer(
    private val exo: ExoPlayer,
    private val mixer: VolumeMixer,
    private val scope: CoroutineScope,
    private val settings: () -> AudioSettings,
    /** The current lyric line, shown as the title on car screens while set. */
    private val lyricTitle: StateFlow<String?>,
    /** A pause must also cancel a resume that audio focus has scheduled. */
    private val cancelResume: () -> Unit,
) : ForwardingPlayer(exo) {
    private var fadeJob: Job? = null

    private fun fadeMs(): Int = settings().let { if (it.fadeOnPause) it.fadeMs else 0 }

    // Every "previous" (app, notification, headset, car) comes through here; the user can turn off going back
    // to the start of the song first.
    override fun seekToPrevious() {
        if (settings().previousRestarts || !hasPreviousMediaItem()) super.seekToPrevious() else seekToPreviousMediaItem()
    }

    // ---- car lyrics: report the current lyric line as the title, "Title · Artist" as the artist ----
    private val listeners = CopyOnWriteArraySet<Player.Listener>()

    init {
        scope.launch {
            lyricTitle.collect {
                val metadata = mediaMetadata
                val events = Player.Events(
                    FlagSet.Builder().add(Player.EVENT_MEDIA_METADATA_CHANGED).build(),
                )
                listeners.forEach { l ->
                    l.onMediaMetadataChanged(metadata)
                    l.onEvents(this@FadingPlayer, events)
                }
            }
        }
    }

    override fun addListener(listener: Player.Listener) {
        listeners += listener
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners -= listener
        super.removeListener(listener)
    }

    override fun getMediaMetadata(): MediaMetadata {
        val base = super.getMediaMetadata()
        val line = lyricTitle.value ?: return base
        val song = listOfNotNull(base.title?.toString(), base.artist?.toString()?.takeIf { it.isNotBlank() }).joinToString(" · ")
        return base.buildUpon().setTitle(line).setArtist(song).build()
    }

    /**
     * True while a pause fades out: controllers already see "paused" (the button answers at once) although audio
     * keeps playing for the length of the fade.
     */
    private var fadingOut = false

    override fun getPlayWhenReady(): Boolean = !fadingOut && super.getPlayWhenReady()

    override fun isPlaying(): Boolean = !fadingOut && super.isPlaying()

    private fun setFadingOut(value: Boolean) {
        if (fadingOut == value) return
        fadingOut = value
        val reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
        val events = Player.Events(
            FlagSet.Builder()
                .add(Player.EVENT_PLAY_WHEN_READY_CHANGED)
                .add(Player.EVENT_IS_PLAYING_CHANGED)
                .build(),
        )
        listeners.forEach { l ->
            l.onPlayWhenReadyChanged(playWhenReady, reason)
            l.onIsPlayingChanged(isPlaying)
            l.onEvents(this, events)
        }
    }

    override fun play() {
        val ms = fadeMs()
        val fadingOut = fadeJob?.isActive == true
        fadeJob?.cancel()
        // Played again mid-fade: the player never actually paused, so tell controllers it's playing again.
        setFadingOut(false)
        if (ms <= 0) {
            mixer.pauseFade = 1f
            super.play()
            return
        }
        val from = if (exo.isPlaying || fadingOut) mixer.pauseFade else 0f
        mixer.pauseFade = from
        super.play()
        fadeJob = scope.launch { ramp(from, 1f, ms) }
    }

    override fun pause() {
        cancelResume()
        val ms = fadeMs()
        fadeJob?.cancel()
        if (ms <= 0 || !exo.isPlaying) {
            super.pause()
            mixer.pauseFade = 1f
            setFadingOut(false)
            return
        }
        setFadingOut(true)
        fadeJob = scope.launch {
            ramp(mixer.pauseFade, 0f, ms)
            exo.pause()
            mixer.pauseFade = 1f
            setFadingOut(false)
        }
    }

    /**
     * Paced by the clock, not by a number of steps: the main thread is shared with the UI, and when it is busy each
     * step's delay runs long, which stretched a 300 ms fade to two seconds of music played after "pause".
     */
    private suspend fun ramp(from: Float, to: Float, ms: Int) {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            val t = ((SystemClock.elapsedRealtime() - start).toFloat() / ms).coerceIn(0f, 1f)
            mixer.pauseFade = from + (to - from) * t
            if (t >= 1f) return
            delay(RAMP_STEP_MS)
        }
    }

    private companion object {
        /** How often a fade sets the volume. */
        const val RAMP_STEP_MS = 15L
    }
}

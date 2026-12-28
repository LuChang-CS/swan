package com.luchangcs.swan.core.playback

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.Player
import com.luchangcs.swan.core.data.settings.AudioSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Requests audio focus for [player] (instead of letting ExoPlayer do it) so the user can choose whether playback
 * carries on after a call and whether short sounds such as navigation prompts pause it or only lower its volume.
 *
 * Android lowers the volume by itself for short sounds unless the request says it would rather pause, so that case
 * needs nothing here.
 */
internal class AudioFocusHandler(
    context: Context,
    private val player: Player,
    private val settings: () -> AudioSettings,
) : AudioManager.OnAudioFocusChangeListener, Player.Listener {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var request: AudioFocusRequest? = null
    private var requestPausesForShortSounds = false
    private var held = false

    /** Paused by an interruption that is expected to end; playback carries on when focus comes back. */
    private var resumeOnGain = false
    /**
     * Pauses made here whose callback hasn't arrived yet. Counted rather than flagged: a pause made from inside a
     * player callback is reported only after that callback returns.
     */
    private var focusPausesPending = 0

    /**
     * Paused because another app started playing for good (a video in the browser, another player). Android never
     * hands the focus back after that, so Swan watches for the other app to go quiet and carries on then, if that
     * happens within [OTHER_APP_WINDOW_MS] (Settings › Playback).
     */
    private var quietWatch: Runnable? = null

    private fun buildRequest(pauseForShortSounds: Boolean) = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setWillPauseWhenDucked(pauseForShortSounds)
        .setOnAudioFocusChangeListener(this, handler)
        .build()

    /** Asks for focus before playing; false while another app (a call) keeps it. */
    private fun acquire(): Boolean {
        val pause = settings().pauseForShortSounds
        val current = request
        if (current != null && requestPausesForShortSounds == pause) {
            if (held) return true
            // Asked again with the same request, so a refusal keeps Swan in line for the focus coming back.
            held = audioManager.requestAudioFocus(current) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            return held
        }
        current?.let(audioManager::abandonAudioFocusRequest)
        val r = buildRequest(pause)
        request = r
        requestPausesForShortSounds = pause
        held = audioManager.requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return held
    }

    /** Settings changed: a request made with the other short-sound behavior is replaced. */
    fun onSettingsChanged() {
        if (held && requestPausesForShortSounds != settings().pauseForShortSounds) acquire()
    }

    /**
     * Playback was stopped on purpose (pause button, sleep timer, headphones unplugged) while already paused by an
     * interruption: don't bring it back when the interruption ends.
     */
    fun cancelResume() {
        resumeOnGain = false
        stopQuietWatch()
    }

    fun release() {
        resumeOnGain = false
        stopQuietWatch()
        request?.let(audioManager::abandonAudioFocusRequest)
        request = null
        held = false
    }

    private fun pauseForFocus() {
        if (!player.playWhenReady) return
        focusPausesPending++
        player.pause()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) {
            focusPausesPending = 0
            resumeOnGain = false
            stopQuietWatch()
            // Play pressed during a call: start once the call is over.
            if (player.playbackState != Player.STATE_IDLE && !acquire()) pauseUntilFocus()
        } else if (focusPausesPending > 0) {
            focusPausesPending--
        } else {
            // Paused some other way (e.g. headphones unplugged): stay paused when an interruption ends.
            resumeOnGain = false
            stopQuietWatch()
        }
    }

    /** Polls until the other app has been quiet for a moment, then plays; gives up after [OTHER_APP_WINDOW_MS]. */
    private fun watchForQuiet() {
        stopQuietWatch()
        val since = SystemClock.elapsedRealtime()
        var quietSince = 0L
        val watch = object : Runnable {
            override fun run() {
                val now = SystemClock.elapsedRealtime()
                if (now - since > OTHER_APP_WINDOW_MS) {
                    quietWatch = null
                    return
                }
                when {
                    otherAppBusy() -> quietSince = 0L
                    quietSince == 0L -> quietSince = now
                    now - quietSince >= QUIET_MS -> {
                        quietWatch = null
                        if (!player.playWhenReady && player.mediaItemCount > 0) player.play()
                        return
                    }
                }
                handler.postDelayed(this, POLL_MS)
            }
        }
        quietWatch = watch
        // A moment before the first look: the other app may not have started its sound yet.
        handler.postDelayed(watch, QUIET_MS)
    }

    /**
     * Something else is still using audio. Music playing is the common case; a call or voice chat (the phone isn't in
     * normal mode), a recording, or a voice message played through the earpiece don't show up as music.
     */
    private fun otherAppBusy(): Boolean =
        audioManager.isMusicActive ||
            audioManager.mode != AudioManager.MODE_NORMAL ||
            runCatching { audioManager.activeRecordingConfigurations.isNotEmpty() }.getOrDefault(false) ||
            runCatching {
                audioManager.activePlaybackConfigurations.any { it.audioAttributes.usage == android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION }
            }.getOrDefault(false)

    private fun stopQuietWatch() {
        quietWatch?.let(handler::removeCallbacks)
        quietWatch = null
    }

    private fun pauseUntilFocus() {
        pauseForFocus()
        resumeOnGain = true
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_IDLE) {
            release()
        } else if (player.playWhenReady && !held && !acquire()) {
            pauseUntilFocus()
        }
    }

    override fun onAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                held = true
                stopQuietWatch()
                if (resumeOnGain) {
                    resumeOnGain = false
                    player.play()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                held = false
                resumeOnGain = false
                if (player.playWhenReady) {
                    pauseForFocus()
                    if (settings().resumeAfterOtherApps) watchForQuiet()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                held = false
                if (player.playWhenReady) {
                    pauseForFocus()
                    resumeOnGain = settings().resumeAfterInterruption
                }
            }
            // Only sent when the request asked to pause for short sounds.
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                held = false
                if (player.playWhenReady) {
                    pauseForFocus()
                    resumeOnGain = true
                }
            }
        }
    }

    private companion object {
        const val OTHER_APP_WINDOW_MS = 10 * 60_000L
        /** Silence this long counts as the other app having stopped (not just a gap between two clips). */
        const val QUIET_MS = 2_500L
        const val POLL_MS = 1_000L
    }
}

/** Starts playback when headphones, a Bluetooth headset or a car connect (Settings › Playback, off by default). */
internal class HeadsetResume(
    context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
    private val settings: () -> AudioSettings,
    /** Headphones or a Bluetooth device went away. */
    private val onDisconnected: () -> Unit,
) : AudioDeviceCallback() {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val known = HashSet<Int>()
    private var pending: Job? = null

    fun start() {
        // Registering reports the devices already connected; only ones that appear later count.
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapTo(known) { it.id }
        audioManager.registerAudioDeviceCallback(this, Handler(Looper.getMainLooper()))
    }

    fun stop() {
        pending?.cancel()
        audioManager.unregisterAudioDeviceCallback(this)
    }

    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
        val fresh = addedDevices.filter { known.add(it.id) }
        if (!settings().resumeOnConnect || fresh.none { it.isSink && it.type in LISTENING_DEVICES }) return
        if (player.playWhenReady || player.mediaItemCount == 0) return
        pending?.cancel()
        pending = scope.launch {
            // Lets the system move the audio route over first, so the first notes don't come out of the speaker.
            delay(800)
            if (player.playWhenReady || player.mediaItemCount == 0) return@launch
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
        removedDevices.forEach { known.remove(it.id) }
        if (removedDevices.any { it.isSink && it.type in LISTENING_DEVICES }) {
            pending?.cancel()
            onDisconnected()
        }
    }

    private companion object {
        @SuppressLint("InlinedApi")
        val LISTENING_DEVICES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
    }
}

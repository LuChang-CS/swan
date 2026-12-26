package com.luchangcs.swan.core.playback

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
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
    private var pausingForFocus = false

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
        if (held && request != null && requestPausesForShortSounds == pause) return true
        request?.let(audioManager::abandonAudioFocusRequest)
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

    fun release() {
        resumeOnGain = false
        request?.let(audioManager::abandonAudioFocusRequest)
        request = null
        held = false
    }

    private fun pauseForFocus() {
        pausingForFocus = true
        try {
            player.pause()
        } finally {
            pausingForFocus = false
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady) {
            resumeOnGain = false
            if (player.playbackState != Player.STATE_IDLE && !acquire()) pauseForFocus()
        } else if (!pausingForFocus) {
            // The user paused during an interruption: stay paused when it ends.
            resumeOnGain = false
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_IDLE) {
            release()
        } else if (player.playWhenReady && !held && !acquire()) {
            pauseForFocus()
        }
    }

    override fun onAudioFocusChange(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                held = true
                if (resumeOnGain) {
                    resumeOnGain = false
                    player.play()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                held = false
                resumeOnGain = false
                if (player.playWhenReady) pauseForFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (player.playWhenReady) {
                pauseForFocus()
                resumeOnGain = settings().resumeAfterInterruption
            }
            // Only sent when the request asked to pause for short sounds.
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (player.playWhenReady) {
                pauseForFocus()
                resumeOnGain = true
            }
        }
    }
}

/** Starts playback when headphones, a Bluetooth headset or a car connect (Settings › Playback, off by default). */
internal class HeadsetResume(
    context: Context,
    private val player: Player,
    private val scope: CoroutineScope,
    private val settings: () -> AudioSettings,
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
        pending?.cancel()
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

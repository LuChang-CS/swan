package com.luchangcs.swan.core.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** [CAST]: a TV or speaker the phone casts or mirrors its sound to (Smart View, SmartThings…). */
enum class OutputKind { SPEAKER, WIRED, BLUETOOTH, USB, CAST, OTHER }

/** The device music currently plays on. [key] identifies it for per-device EQ profiles. */
data class AudioOutput(val kind: OutputKind, val name: String?) {
    val key: String
        get() = when (kind) {
            OutputKind.SPEAKER -> "speaker"
            OutputKind.WIRED -> "wired"
            OutputKind.BLUETOOTH -> "bt:${name.orEmpty()}"
            OutputKind.USB -> "usb:${name.orEmpty()}"
            OutputKind.CAST -> "cast"
            OutputKind.OTHER -> "other"
        }
}

/** A device Swan can play on, as listed in the output sheet. [current] marks the one Swan plays on now. */
data class OutputChoice(val device: AudioDeviceInfo, val output: AudioOutput, val current: Boolean)

/**
 * Where Swan's music goes. Normally that's wherever the system sends media; the output sheet can [select] another
 * connected device for Swan alone (the player's preferred device), which lasts until a device connects or the
 * chosen one goes away, until the sheet goes back to [followSystem], or until Swan restarts.
 */
@Singleton
class AudioOutputTracker @Inject constructor(@ApplicationContext context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())
    private val mediaAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val _pick = MutableStateFlow<AudioDeviceInfo?>(null)
    /** The device picked in the output sheet, or null while Swan follows the system. */
    val pick: StateFlow<AudioDeviceInfo?> = _pick.asStateFlow()
    private val _preferred = MutableStateFlow<AudioDeviceInfo?>(null)
    /**
     * The device Swan's player asks for: the pick, or for a moment after going back to the system the system's own
     * device (see [handOver]); null leaves it to the system.
     */
    val preferred: StateFlow<AudioDeviceInfo?> = _preferred.asStateFlow()
    /** Where the system sends media, as last seen while Swan's own request couldn't hide it (see [systemDevice]). */
    private var knownSystem: AudioDeviceInfo? = null
    private val letGo = Runnable {
        if (_pick.value == null) {
            _preferred.value = null
            refresh()
        }
    }
    private val _output = MutableStateFlow(describe(route()))
    val output: StateFlow<AudioOutput> = _output.asStateFlow()
    private val _system = MutableStateFlow(describe(systemDevice()))
    /** Where the system sends media (where Swan plays again once it follows the system). */
    val system: StateFlow<AudioOutput> = _system.asStateFlow()
    private val _choices = MutableStateFlow(choices())
    val choices: StateFlow<List<OutputChoice>> = _choices.asStateFlow()

    init {
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    val added = addedDevices.orEmpty()
                    if (added.any { it.isSink }) knownSystem = null
                    // Newly connected headphones take over, as they do for the rest of the phone.
                    val headphones = added.filter { isChoosable(it) && it.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                        .minByOrNull { PRIORITY.indexOf(it.type).let { i -> if (i < 0) PRIORITY.size else i } }
                    if (_pick.value != null && added.any { isChoosable(it) }) handOver(headphones) else refresh()
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    // Gone, the device asked for can't keep the sound: nothing to hand over.
                    if (removedDevices.orEmpty().any { it.id == _preferred.value?.id }) {
                        main.removeCallbacks(letGo)
                        _pick.value = null
                        _preferred.value = null
                    }
                    refresh()
                }
            },
            main,
        )
        // The system output panel moves media between connected devices without adding or removing any.
        audio.registerAudioPlaybackCallback(
            object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) = refresh()
            },
            main,
        )
    }

    fun refresh() {
        _output.value = describe(route())
        _system.value = describe(systemDevice())
        _choices.value = choices()
    }

    /**
     * Plays Swan on [device]. Picking where the system sends media anyway goes back to following the system, and so
     * does picking a device only the system sends sound to (a TV the phone casts or mirrors to).
     */
    fun select(device: AudioDeviceInfo) {
        val system = systemDevice()
        if (device.id == system?.id || !isChoosable(device)) return followSystem()
        main.removeCallbacks(letGo)
        _pick.value = device
        _preferred.value = device
        refresh()
    }

    /** Stops playing on the device picked in Swan: plays wherever the system sends media again. */
    fun followSystem() = handOver(systemDevice())

    /**
     * Back to following the system, which sends media to [to]. Just letting go of the device asked for doesn't move a
     * sound that plays there: while an app's only sound plays somewhere it asked for, Android keeps sending its sounds
     * there (the same one included, moved), so it stayed on the phone's speaker until the second try. Instead the
     * player first asks for [to] by name, which moves the sound at once, and lets go a moment later, when what it asked
     * for last is where the system sends media anyway.
     */
    private fun handOver(to: AudioDeviceInfo?) {
        main.removeCallbacks(letGo)
        val was = _preferred.value
        _pick.value = null
        if (was != null && to != null && to.isSink && to.id != was.id) {
            _preferred.value = to
            main.postDelayed(letGo, HAND_OVER_MS)
        } else {
            _preferred.value = null
        }
        refresh()
    }

    private fun outputs(): Array<AudioDeviceInfo> = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

    /** The device Swan plays on: the one it asks for while that's connected, otherwise the system's choice. */
    private fun route(): AudioDeviceInfo? =
        _preferred.value?.takeIf { s -> outputs().any { it.id == s.id } } ?: systemDevice()

    private fun choices(): List<OutputChoice> {
        val current = route()?.id
        // Where the system sends media is listed even if it's a kind Swan can't pick otherwise (a TV the phone casts
        // or mirrors to, say), so that it can be picked to go back to it.
        val system = systemDevice()?.takeIf { it.isSink && it.type !in NEVER }?.id
        return outputs()
            .filter { isChoosable(it) || it.id == system }
            // The device in use comes first so it wins when one headset shows up twice (both earbuds, classic + LE).
            .sortedBy { if (it.id == current) 0 else 1 }
            .map { OutputChoice(it, describe(it), it.id == current) }
            .distinctBy { it.output }
            .sortedBy { it.output.kind.ordinal }
    }

    private fun isChoosable(d: AudioDeviceInfo): Boolean = d.isSink && d.type in CHOOSABLE

    private fun describe(device: AudioDeviceInfo?): AudioOutput {
        device ?: return AudioOutput(OutputKind.SPEAKER, null)
        val name = device.productName?.toString()?.takeIf { it.isNotBlank() && it != Build.MODEL }
        return when (device.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> AudioOutput(OutputKind.BLUETOOTH, name)
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG -> AudioOutput(OutputKind.WIRED, null)
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> AudioOutput(OutputKind.USB, name)
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> AudioOutput(OutputKind.SPEAKER, null)
            // Its name is only "remote-submix" (casting and screen mirroring go through it).
            AudioDeviceInfo.TYPE_REMOTE_SUBMIX, AudioDeviceInfo.TYPE_IP -> AudioOutput(OutputKind.CAST, null)
            else -> AudioOutput(OutputKind.OTHER, name)
        }
    }

    /**
     * Where the system sends media. While Swan's sound plays on a device it asked for, Android answers with that
     * device (an app's request stands for all its kind of sound while that app is the only one playing), or for a
     * moment with the one it asked for before; that would hide a TV the phone casts to behind the speaker picked
     * instead. So while a device is picked, an answer that could be Swan's own doing (a device it could pick) doesn't
     * replace the one from before, as long as that one is still there; and while handing back to the system, the
     * system's device is the one handed to.
     */
    private fun systemDevice(): AudioDeviceInfo? {
        val asked = askedSystemDevice()
        val pick = _pick.value
        val asking = _preferred.value
        val known = knownSystem?.takeIf { k -> outputs().any { it.id == k.id } }
        val answer = when {
            pick == null && asking != null -> asking
            pick != null && known != null && asked != null && asked.id != known.id && isChoosable(asked) -> known
            else -> asked
        }
        knownSystem = answer
        return answer
    }

    private fun askedSystemDevice(): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            audio.getAudioDevicesForAttributes(mediaAttributes).firstOrNull()?.let { a -> outputs().firstOrNull { it.type == a.type && it.address == a.address } }?.let { return it }
        }
        val outputs = outputs()
        return PRIORITY.firstNotNullOfOrNull { t -> outputs.firstOrNull { it.type == t } }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    }

    private companion object {
        val CHOOSABLE = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
        /** Never listed, even when the system uses them for media. */
        val NEVER = setOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_TELEPHONY)
        /** Headphones and the like, the ones the system would send media to first. */
        val PRIORITY = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        )
        /** Going back to the system: how long the player asks for the system's device by name before letting go. */
        const val HAND_OVER_MS = 1_000L
    }
}

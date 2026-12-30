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

enum class OutputKind { SPEAKER, WIRED, BLUETOOTH, USB, OTHER }

/** The device music currently plays on. [key] identifies it for per-device EQ profiles. */
data class AudioOutput(val kind: OutputKind, val name: String?) {
    val key: String
        get() = when (kind) {
            OutputKind.SPEAKER -> "speaker"
            OutputKind.WIRED -> "wired"
            OutputKind.BLUETOOTH -> "bt:${name.orEmpty()}"
            OutputKind.USB -> "usb:${name.orEmpty()}"
            OutputKind.OTHER -> "other"
        }
}

/** A device Swan can play on, as listed in the output sheet. [current] marks the one Swan plays on now. */
data class OutputChoice(val device: AudioDeviceInfo, val output: AudioOutput, val current: Boolean)

/**
 * Where Swan's music goes. Normally that's wherever the system sends media; the output sheet can [select] another
 * connected device for Swan alone (the player's preferred device), which lasts until a device connects or the
 * chosen one goes away, or until Swan restarts.
 */
@Singleton
class AudioOutputTracker @Inject constructor(@ApplicationContext context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _selected = MutableStateFlow<AudioDeviceInfo?>(null)
    /** The device picked in Swan, or null to follow the system. */
    val selected: StateFlow<AudioDeviceInfo?> = _selected.asStateFlow()
    private val _output = MutableStateFlow(describe(route()))
    val output: StateFlow<AudioOutput> = _output.asStateFlow()
    private val _choices = MutableStateFlow(choices())
    val choices: StateFlow<List<OutputChoice>> = _choices.asStateFlow()

    init {
        val main = Handler(Looper.getMainLooper())
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    // Newly connected headphones take over, as they do for the rest of the phone.
                    if (addedDevices.orEmpty().any { isChoosable(it) }) _selected.value = null
                    refresh()
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    if (removedDevices.orEmpty().any { it.id == _selected.value?.id }) _selected.value = null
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
        _choices.value = choices()
    }

    /** Plays Swan on [device]; picking the device the system would use anyway goes back to following the system. */
    fun select(device: AudioDeviceInfo) {
        _selected.value = device.takeIf { it.id != systemDevice()?.id }
        refresh()
    }

    private fun outputs(): Array<AudioDeviceInfo> = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)

    /** The device Swan plays on: the one picked in Swan while it's connected, otherwise the system's choice. */
    private fun route(): AudioDeviceInfo? =
        _selected.value?.takeIf { s -> outputs().any { it.id == s.id } } ?: systemDevice()

    private fun choices(): List<OutputChoice> {
        val current = route()?.id
        return outputs()
            .filter { isChoosable(it) }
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
            else -> AudioOutput(OutputKind.OTHER, name)
        }
    }

    /** Where the system sends media right now. */
    private fun systemDevice(): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            audio.getAudioDevicesForAttributes(attrs).firstOrNull()?.let { a -> outputs().firstOrNull { it.type == a.type && it.address == a.address } }?.let { return it }
        }
        val outputs = outputs()
        val priority = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        )
        return priority.firstNotNullOfOrNull { t -> outputs.firstOrNull { it.type == t } }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    }

    private companion object {
        val CHOOSABLE = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
    }
}

package com.luchangcs.swan.core.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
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

@Singleton
class AudioOutputTracker @Inject constructor(@ApplicationContext context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val _output = MutableStateFlow(current())
    val output: StateFlow<AudioOutput> = _output.asStateFlow()

    init {
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { _output.value = current() }
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { _output.value = current() }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    fun refresh() { _output.value = current() }

    private fun current(): AudioOutput {
        val device = currentDevice() ?: return AudioOutput(OutputKind.SPEAKER, null)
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

    private fun currentDevice(): AudioDeviceInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            audio.getAudioDevicesForAttributes(attrs).firstOrNull()?.let { return it }
        }
        val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val priority = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        )
        return priority.firstNotNullOfOrNull { t -> outputs.firstOrNull { it.type == t } }
            ?: outputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    }
}

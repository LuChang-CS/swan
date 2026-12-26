package com.luchangcs.swan.feature.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb

/** The current media output: its name and what kind of device it is. */
data class OutputDevice(val name: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
fun rememberOutputDevice(): OutputDevice {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var device by remember { mutableStateOf(currentDevice(audio)) }
    DisposableEffect(audio) {
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { device = currentDevice(audio) }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { device = currentDevice(audio) }
        }
        audio.registerAudioDeviceCallback(cb, null)
        onDispose { audio.unregisterAudioDeviceCallback(cb) }
    }
    val d = device
    val icons = androidx.compose.material.icons.Icons.Rounded
    return when (d?.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER -> OutputDevice(
            d.productName?.toString()?.takeIf { it.isNotBlank() } ?: stringResource(R.string.player_output_bluetooth),
            icons.BluetoothAudio,
        )
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> OutputDevice(stringResource(R.string.player_output_wired), icons.Headphones)
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> OutputDevice(d.productName?.toString() ?: stringResource(R.string.player_output_usb), icons.Usb)
        else -> OutputDevice(stringResource(R.string.player_output_speaker), icons.Speaker)
    }
}

/** Human readable name of the current media output (speaker / wired / Bluetooth device name / USB). */
@Composable
fun rememberOutputDeviceName(): String = rememberOutputDevice().name

private fun currentDevice(audio: AudioManager): AudioDeviceInfo? {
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

/** Opens the system output picker (Android 14+ API, SystemUI dialog on 11–13, Bluetooth settings otherwise). */
fun showOutputSwitcher(context: Context) {
    if (Build.VERSION.SDK_INT >= 34 && runCatching { android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val sent = runCatching {
            context.sendBroadcast(
                android.content.Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                    .setPackage("com.android.systemui")
                    .putExtra("package_name", context.packageName),
            )
        }.isSuccess
        if (sent) return
    }
    runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

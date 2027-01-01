package com.luchangcs.swan.feature.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.media.MediaRouter2
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.designsystem.component.sheetMaxHeight
import com.luchangcs.swan.core.playback.AudioOutput
import com.luchangcs.swan.core.playback.OutputKind
import kotlin.math.roundToInt

/** The current media output: its name and what kind of device it is. */
data class OutputDevice(val name: String, val icon: ImageVector)

/** The device Swan plays on now (picked in the output sheet, or the system's choice). */
@Composable
fun rememberOutputDevice(viewModel: PlayerViewModel): OutputDevice {
    val output by viewModel.output.collectAsStateWithLifecycle()
    return outputDevice(output)
}

@Composable
private fun outputDevice(o: AudioOutput): OutputDevice {
    val icons = Icons.Rounded
    return when (o.kind) {
        OutputKind.BLUETOOTH -> OutputDevice(o.name ?: stringResource(R.string.player_output_bluetooth), icons.BluetoothAudio)
        OutputKind.WIRED -> OutputDevice(stringResource(R.string.player_output_wired), icons.Headphones)
        OutputKind.USB -> OutputDevice(o.name ?: stringResource(R.string.player_output_usb), icons.Usb)
        OutputKind.SPEAKER -> OutputDevice(stringResource(R.string.player_output_speaker), icons.Speaker)
        OutputKind.CAST -> OutputDevice(stringResource(R.string.player_output_cast), icons.Cast)
        OutputKind.OTHER -> OutputDevice(o.name ?: stringResource(R.string.player_output_other), icons.Speaker)
    }
}

/**
 * Swan's own output picker: the media volume (kept in step with the phone's and the headphones' volume buttons) and
 * the connected devices. Picking one moves only Swan's sound; the system panel is a tap away for everything else.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OutputSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val choices by viewModel.outputChoices.collectAsStateWithLifecycle()
    val pinned by viewModel.outputPinned.collectAsStateWithLifecycle()
    val system by viewModel.systemOutput.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshOutputs() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.np_btn_output), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(8.dp))
            VolumeRow()
            Spacer(Modifier.height(8.dp))
            // Picked a device here: the way back to where the system plays (the TV the phone casts to, say).
            if (pinned) {
                OutputRow(
                    icon = Icons.Rounded.SettingsBackupRestore, title = stringResource(R.string.output_follow_system),
                    subtitle = stringResource(R.string.output_follow_system_desc, outputDevice(system).name), selected = false,
                    modifier = Modifier.selectable(selected = false, role = Role.RadioButton) { viewModel.followSystemOutput() },
                )
            }
            choices.forEach { choice ->
                val device = outputDevice(choice.output)
                OutputRow(
                    icon = device.icon, title = device.name, selected = choice.current,
                    modifier = Modifier.selectable(selected = choice.current, role = Role.RadioButton) { viewModel.selectOutput(choice.device) },
                )
            }
            Text(
                stringResource(if (choices.size <= 1) R.string.output_connect_hint else R.string.output_only_swan),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            OutputRow(
                icon = Icons.Rounded.Settings, title = stringResource(R.string.output_system_panel), subtitle = stringResource(R.string.output_system_panel_desc), selected = false,
                modifier = Modifier.clickable { onDismiss(); showOutputSwitcher(context) },
            )
        }
    }
}

@Composable
private fun OutputRow(icon: ImageVector, title: String, selected: Boolean, modifier: Modifier, subtitle: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp)).then(modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        Icon(icon, null, tint = tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
        else Spacer(Modifier.width(24.dp))
    }
}

/** Media volume of the device in use. Moves with the volume buttons on the phone and on Bluetooth headphones. */
@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val min = remember { audio.getStreamMinVolume(AudioManager.STREAM_MUSIC) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    var index by remember { mutableIntStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    DisposableEffect(audio) {
        val read = { index = audio.getStreamVolume(AudioManager.STREAM_MUSIC) }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) = read()
        }
        // Sent by the system for every change, including those made with the headphones' buttons.
        ContextCompat.registerReceiver(context, receiver, IntentFilter(VOLUME_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        // Saved volumes, in case a phone doesn't send the broadcast.
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = read()
        }
        context.contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, observer)
        onDispose {
            context.unregisterReceiver(receiver)
            context.contentResolver.unregisterContentObserver(observer)
        }
    }
    val fixed = remember { audio.isVolumeFixed }
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        val icon = when {
            index <= min -> Icons.AutoMirrored.Rounded.VolumeOff
            index - min < (max - min) / 2 -> Icons.AutoMirrored.Rounded.VolumeDown
            else -> Icons.AutoMirrored.Rounded.VolumeUp
        }
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        val label = stringResource(R.string.output_volume)
        Slider(
            value = index.toFloat(),
            onValueChange = { v ->
                val i = v.roundToInt()
                if (i != index) {
                    index = i
                    runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, i, 0) }
                }
            },
            valueRange = min.toFloat()..max.toFloat().coerceAtLeast(min + 1f),
            enabled = !fixed,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
    }
}

private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"

/** Opens the system output picker (Android 14+ API, SystemUI dialog on 11–13, Bluetooth settings otherwise). */
fun showOutputSwitcher(context: Context) {
    if (Build.VERSION.SDK_INT >= 34 && runCatching { MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val sent = runCatching {
            context.sendBroadcast(
                Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                    .setPackage("com.android.systemui")
                    .putExtra("package_name", context.packageName),
            )
        }.isSuccess
        if (sent) return
    }
    runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

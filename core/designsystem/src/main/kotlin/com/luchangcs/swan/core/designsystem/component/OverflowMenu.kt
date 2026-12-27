package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.luchangcs.swan.core.designsystem.R

/**
 * The ⋮ menu of the main screens: rescan the library, audio effects, settings, help.
 * Sorting and views stay in each list's own menu.
 */
@Composable
fun AppOverflowMenu(onRescan: () -> Unit, onAudioEffects: () -> Unit, onSettings: () -> Unit, onHelp: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.ds_more)) }
        com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ds_rescan)) },
                leadingIcon = { Icon(Icons.Rounded.Refresh, null) },
                onClick = {
                    open = false
                    onRescan()
                    android.widget.Toast.makeText(context, R.string.ds_rescan_started, android.widget.Toast.LENGTH_SHORT).show()
                },
            )
            DropdownMenuItem(text = { Text(stringResource(R.string.ds_audio_effects)) }, leadingIcon = { Icon(Icons.Rounded.Equalizer, null) }, onClick = { open = false; onAudioEffects() })
            com.luchangcs.swan.core.designsystem.component.MenuDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.ds_settings)) }, leadingIcon = { Icon(Icons.Rounded.Settings, null) }, onClick = { open = false; onSettings() })
            DropdownMenuItem(text = { Text(stringResource(R.string.ds_help)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, null) }, onClick = { open = false; onHelp() })
        }
    }
}

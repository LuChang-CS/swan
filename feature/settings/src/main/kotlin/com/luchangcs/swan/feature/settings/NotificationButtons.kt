package com.luchangcs.swan.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.data.settings.AudioSettings
import com.luchangcs.swan.core.data.settings.NotificationButton
import com.luchangcs.swan.core.designsystem.component.SettingsGroup
import com.luchangcs.swan.core.designsystem.component.SettingsItem
import com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu
import com.luchangcs.swan.core.designsystem.component.SwanIcons
import com.luchangcs.swan.core.designsystem.component.SwanMenuItem
import com.luchangcs.swan.core.designsystem.component.settingRow

/**
 * The two buttons the notification and the lock screen show besides previous, play and next. Picking what the other
 * slot shows swaps them, so the same button never shows twice.
 */
@Composable
internal fun NotificationButtonsGroup(buttons: List<NotificationButton>, update: ((AudioSettings) -> AudioSettings) -> Unit) {
    SettingsGroup(stringResource(R.string.notif_buttons_title), footer = stringResource(R.string.notif_buttons_desc)) {
        buttons.forEachIndexed { slot, button ->
            NotificationButtonRow(stringResource(if (slot == 0) R.string.notif_slot_1 else R.string.notif_slot_2), button) { picked ->
                update { a ->
                    val other = 1 - slot
                    val swapped = if (picked != NotificationButton.NONE && a.notificationButtons[other] == picked) a.withNotificationButton(other, a.notificationButtons[slot]) else a
                    swapped.withNotificationButton(slot, picked)
                }
            }
        }
    }
}

@Composable
private fun NotificationButtonRow(title: String, button: NotificationButton, onPick: (NotificationButton) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.settingRow(icon = true)) {
        SettingsItem(
            title, notificationButtonLabel(button), onClick = { open = true },
            leading = { Icon(notificationButtonIcon(button), null, tint = MaterialTheme.colorScheme.primary) },
        )
        SwanDropdownMenu(expanded = open, onDismissRequest = { open = false }, offset = DpOffset(56.dp, 0.dp)) {
            NotificationButton.entries.forEach { b ->
                SwanMenuItem(
                    text = { Text(notificationButtonLabel(b)) },
                    leadingIcon = { Icon(notificationButtonIcon(b), null) },
                    trailingIcon = { if (b == button) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) },
                    onClick = { open = false; onPick(b) },
                )
            }
        }
    }
}

@Composable
private fun notificationButtonLabel(b: NotificationButton) = stringResource(
    when (b) {
        NotificationButton.NONE -> R.string.notif_btn_none
        NotificationButton.FAVORITE -> R.string.notif_btn_favorite
        NotificationButton.DESKTOP_LYRICS -> R.string.notif_btn_lyrics
        NotificationButton.SHUFFLE -> R.string.notif_btn_shuffle
        NotificationButton.REPEAT -> R.string.notif_btn_repeat
        NotificationButton.REWIND_10 -> R.string.notif_btn_rewind
        NotificationButton.FORWARD_10 -> R.string.notif_btn_forward
    },
)

private fun notificationButtonIcon(b: NotificationButton): ImageVector = when (b) {
    NotificationButton.NONE -> Icons.Rounded.Block
    NotificationButton.FAVORITE -> Icons.Rounded.FavoriteBorder
    NotificationButton.DESKTOP_LYRICS -> SwanIcons.Lyrics
    NotificationButton.SHUFFLE -> Icons.Rounded.Shuffle
    NotificationButton.REPEAT -> Icons.Rounded.Repeat
    NotificationButton.REWIND_10 -> Icons.Rounded.Replay10
    NotificationButton.FORWARD_10 -> Icons.Rounded.Forward10
}

package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/**
 * [DropdownMenu] with tighter ends: Material pads the list by 8dp above and below, which on top of
 * the 48dp rows makes the first row look pushed down. Trimmed to 4dp, matching [MenuDivider]'s gaps.
 */
@Composable
fun SwanDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier, offset = offset) {
        Column(
            Modifier.layout { measurable, constraints ->
                val trim = 4.dp.roundToPx()
                val placeable = measurable.measure(constraints)
                layout(placeable.width, (placeable.height - 2 * trim).coerceAtLeast(0)) { placeable.place(0, -trim) }
            },
            content = content,
        )
    }
}

/**
 * A menu item like Material's [androidx.compose.material3.DropdownMenuItem], a little shorter: its 48dp rows spaced a
 * long menu out more than the page's own lists, so they're [MENU_ITEM_HEIGHT] (still taller if the text needs it).
 */
@Composable
fun SwanMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = MenuDefaults.itemColors()
    Row(
        modifier.clickable(enabled = enabled, onClick = onClick).fillMaxWidth()
            .sizeIn(minWidth = 112.dp, maxWidth = 280.dp, minHeight = MENU_ITEM_HEIGHT)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            if (leadingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides if (enabled) colors.leadingIconColor else colors.disabledLeadingIconColor) {
                    Box(Modifier.defaultMinSize(minWidth = 24.dp)) { leadingIcon() }
                }
            }
            CompositionLocalProvider(LocalContentColor provides if (enabled) colors.textColor else colors.disabledTextColor) {
                Box(Modifier.weight(1f).padding(start = if (leadingIcon != null) 12.dp else 0.dp, end = if (trailingIcon != null) 12.dp else 0.dp)) { text() }
            }
            if (trailingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides if (enabled) colors.trailingIconColor else colors.disabledTrailingIconColor) {
                    Box(Modifier.defaultMinSize(minWidth = 24.dp)) { trailingIcon() }
                }
            }
        }
    }
}

/** How tall a menu item is (Material's are 48dp). */
private val MENU_ITEM_HEIGHT = 40.dp

/** Separator between groups of menu items. */
@Composable
fun MenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

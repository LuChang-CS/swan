package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/**
 * Caps scrollable bottom sheet content so the sheet stops short of the status bar.
 *
 * A Material 3 sheet that grows into the status bar area re-measures while it settles; when its content is just a
 * little taller than the room left, the sheet then swallows every touch until it is closed. Keeping it below the
 * status bar avoids that (taller content scrolls inside the sheet instead).
 */
@Composable
fun Modifier.sheetMaxHeight(): Modifier =
    heightIn(max = (LocalConfiguration.current.screenHeightDp - 160).coerceAtLeast(240).dp)

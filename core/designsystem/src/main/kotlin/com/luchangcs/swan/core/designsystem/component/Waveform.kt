package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * SoundCloud-style seek bar: one rounded bar per amplitude sample; the played part uses [playedColor].
 * @param amplitudes normalized 0..1 loudness samples covering the whole track.
 */
@Composable
fun WaveformSeekBar(
    amplitudes: FloatArray,
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    playedColor: Color,
    remainingColor: Color,
) {
    var dragProgress by remember { mutableStateOf<Float?>(null) }
    var width by remember { mutableFloatStateOf(1f) }
    val shown = dragProgress ?: progress
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragProgress = (it.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragProgress?.let(onSeek); dragProgress = null },
                    onDragCancel = { dragProgress = null },
                ) { change, _ -> dragProgress = (change.position.x / size.width).coerceIn(0f, 1f) }
            },
    ) {
        width = size.width
        if (amplitudes.isEmpty()) return@Canvas
        val gap = 2.dp.toPx()
        val barWidth = ((size.width - gap * (amplitudes.size - 1)) / amplitudes.size).coerceAtLeast(1f)
        val minBar = 3.dp.toPx()
        amplitudes.forEachIndexed { i, a ->
            val x = i * (barWidth + gap)
            val h = (a.coerceIn(0f, 1f) * size.height).coerceAtLeast(minBar)
            val played = (x + barWidth / 2) / size.width <= shown
            drawRoundRect(
                color = if (played) playedColor else remainingColor,
                topLeft = Offset(x, (size.height - h) / 2),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2),
            )
        }
    }
}

package com.luchangcs.swan.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.theme.Motion
import kotlin.math.abs
import kotlin.math.sin

/** Whether playback is running (not paused), for the "now playing" bars in lists. */
val LocalPlaybackActive = compositionLocalOf { false }

private val REST = floatArrayOf(0.45f, 0.9f, 0.62f, 0.32f)
private val SPEED = floatArrayOf(7.1f, 9.3f, 6.2f, 8.4f)
private val PHASE = floatArrayOf(0f, 1.3f, 2.4f, 0.7f)

/**
 * The playing song's marker in lists: four bars that bounce while [active] and settle into a still equalizer shape
 * when paused. Only drawing is invalidated per frame; nothing runs while paused.
 */
@Composable
fun PlayingBars(active: Boolean, color: Color, modifier: Modifier = Modifier) {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        val offset = time.floatValue
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { time.floatValue = offset + (it - start) / 1_000_000_000f }
    }
    val motion by animateFloatAsState(if (active) 1f else 0f, tween(Motion.PLAYBACK_STATE_MS), label = "barsMotion")
    Canvas(modifier.size(22.dp)) {
        val n = REST.size
        val gap = size.width * 0.12f
        val w = (size.width - gap * (n - 1)) / n
        val t = time.floatValue
        for (i in 0 until n) {
            val moving = 0.25f + 0.75f * abs(sin(t * SPEED[i] * 0.5f + PHASE[i]))
            val h = size.height * (REST[i] + (moving - REST[i]) * motion)
            drawRoundRect(color, Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(w / 2, w / 2))
        }
    }
}

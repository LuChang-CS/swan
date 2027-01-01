package com.luchangcs.swan.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.theme.Motion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class SeekStyle { WAVEFORM, CLASSIC, SQUIGGLE, PILL, DOTS, GLOW }

private const val SQUIGGLE_PERIOD_S = 1.6f
private const val PULSE_PERIOD_S = 1.4f

/**
 * Now Playing progress bar in several looks. All share the same gestures: tap to jump, drag to scrub
 * (the position is applied when the finger lifts).
 */
@Composable
fun StyledSeekBar(
    style: SeekStyle,
    progress: Float,
    onSeek: (Float) -> Unit,
    playing: Boolean,
    playedColor: Color,
    remainingColor: Color,
    modifier: Modifier = Modifier,
    amplitudes: FloatArray = FloatArray(0),
    height: Dp = 40.dp,
    /** False for previews: taps then go to whatever contains the bar (e.g. a style picker row). */
    interactive: Boolean = true,
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    // Where the finger let go, shown until the player reports that position (it lags a moment behind the seek).
    var pending by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(progress) {
        if (pending?.let { abs(progress - it) < 0.015f } == true) pending = null
    }
    LaunchedEffect(pending) {
        if (pending != null) {
            delay(1_500)
            pending = null
        }
    }
    // The gestures below are set up once: they must call the latest onSeek, which knows the current song's length (the
    // first one would seek every later song as if it were as long as the first).
    val currentOnSeek by rememberUpdatedState(onSeek)
    val seek: (Float) -> Unit = {
        pending = it
        currentOnSeek(it)
    }
    val shown = (drag ?: pending ?: progress).coerceIn(0f, 1f)
    val active by animateFloatAsState(if (drag != null) 1f else 0f, tween(Motion.SHORT_MS), label = "seekActive")
    // The squiggle keeps its wave when paused (it only stops travelling); it eases flat while being dragged, so the
    // point being picked is easy to see.
    val wave by animateFloatAsState(if (drag == null) 1f else 0f, tween(Motion.PLAYBACK_STATE_MS), label = "wave")
    // Seconds driving the travelling squiggle and the pulsing dots / glow. It only ticks while playing in one of those
    // styles: the other looks (and every look while paused) ask for no frames at all.
    val time = remember { mutableFloatStateOf(0f) }
    val animates = playing && (style == SeekStyle.SQUIGGLE || style == SeekStyle.DOTS || style == SeekStyle.GLOW)
    LaunchedEffect(animates) {
        if (!animates) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) time.floatValue += ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
            }
        }
    }

    val gestures = if (!interactive) Modifier else Modifier
        .pointerInput(Unit) { detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) } }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { drag = (it.x / size.width).coerceIn(0f, 1f) },
                onDragEnd = { drag?.let(seek); drag = null },
                onDragCancel = { drag = null },
            ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
        }
    Canvas(modifier.fillMaxWidth().height(height).then(gestures)) {
        val t = time.floatValue
        val phase = (t / SQUIGGLE_PERIOD_S % 1f) * 2 * PI.toFloat()
        val pulse = 0.8f - 0.2f * cos(t / PULSE_PERIOD_S * 2 * PI.toFloat())
        when (style) {
            SeekStyle.WAVEFORM -> drawWaveform(amplitudes, shown, playedColor, remainingColor)
            SeekStyle.CLASSIC -> drawClassic(shown, active, playedColor, remainingColor)
            SeekStyle.SQUIGGLE -> drawSquiggle(shown, active, wave, phase, playedColor, remainingColor)
            SeekStyle.PILL -> drawPill(shown, active, playedColor, remainingColor)
            SeekStyle.DOTS -> drawDots(shown, if (playing) pulse else 1f, playedColor, remainingColor)
            SeekStyle.GLOW -> drawGlow(shown, active, if (playing) pulse else 0.8f, playedColor, remainingColor)
        }
    }
}

private fun DrawScope.drawWaveform(amplitudes: FloatArray, shown: Float, played: Color, remaining: Color) {
    if (amplitudes.isEmpty()) return
    val gap = 2.dp.toPx()
    val barWidth = ((size.width - gap * (amplitudes.size - 1)) / amplitudes.size).coerceAtLeast(1f)
    val minBar = 3.dp.toPx()
    amplitudes.forEachIndexed { i, a ->
        val x = i * (barWidth + gap)
        val h = (a.coerceIn(0f, 1f) * size.height).coerceAtLeast(minBar)
        drawRoundRect(
            if ((x + barWidth / 2) / size.width <= shown) played else remaining,
            topLeft = Offset(x, (size.height - h) / 2), size = Size(barWidth, h), cornerRadius = CornerRadius(barWidth / 2),
        )
    }
}

private fun DrawScope.drawClassic(shown: Float, active: Float, played: Color, remaining: Color) {
    val cy = size.height / 2
    val track = (4.dp.toPx() + 2.dp.toPx() * active)
    val x = size.width * shown
    drawLine(remaining, Offset(0f, cy), Offset(size.width, cy), track, StrokeCap.Round)
    drawLine(played, Offset(0f, cy), Offset(x, cy), track, StrokeCap.Round)
    drawCircle(played, 6.dp.toPx() + 4.dp.toPx() * active, Offset(x, cy))
}

/** Android-13-style travelling sine wave on the played part. */
private fun DrawScope.drawSquiggle(shown: Float, active: Float, wave: Float, phase: Float, played: Color, remaining: Color) {
    val cy = size.height / 2
    val x = size.width * shown
    val stroke = 4.dp.toPx()
    val amp = 4.dp.toPx() * wave
    val wavelength = 28.dp.toPx()
    drawLine(remaining, Offset(x, cy), Offset(size.width, cy), stroke, StrokeCap.Round)
    if (x > 0f) {
        val path = Path().apply {
            moveTo(0f, cy + amp * sin(phase))
            var px = 0f
            val step = 2f
            while (px < x) {
                px = (px + step).coerceAtMost(x)
                lineTo(px, cy + amp * sin(px / wavelength * 2 * PI.toFloat() - phase))
            }
        }
        drawPath(path, played, style = Stroke(stroke, cap = StrokeCap.Round))
    }
    val barH = 14.dp.toPx() + 6.dp.toPx() * active
    drawLine(played, Offset(x, cy - barH / 2), Offset(x, cy + barH / 2), 5.dp.toPx(), StrokeCap.Round)
}

private fun DrawScope.drawPill(shown: Float, active: Float, played: Color, remaining: Color) {
    val h = 14.dp.toPx() + 8.dp.toPx() * active
    val top = (size.height - h) / 2
    val r = CornerRadius(h / 2)
    drawRoundRect(remaining, Offset(0f, top), Size(size.width, h), r)
    val w = (size.width * shown).coerceAtLeast(h)
    drawRoundRect(Brush.horizontalGradient(listOf(played.copy(alpha = 0.55f), played), endX = w), Offset(0f, top), Size(w, h), r)
}

private fun DrawScope.drawDots(shown: Float, pulse: Float, played: Color, remaining: Color) {
    val count = 32
    val gap = size.width / count
    val r = (gap * 0.22f).coerceAtMost(4.dp.toPx())
    val current = (shown * count).toInt().coerceAtMost(count - 1)
    for (i in 0 until count) {
        val cx = gap * (i + 0.5f)
        when {
            i < current -> drawCircle(played, r, Offset(cx, size.height / 2))
            i == current -> {
                drawCircle(played.copy(alpha = 0.25f * pulse), r * 2.6f, Offset(cx, size.height / 2))
                drawCircle(played, r * 1.5f, Offset(cx, size.height / 2))
            }
            else -> drawCircle(remaining, r * 0.8f, Offset(cx, size.height / 2))
        }
    }
}

/** Thin line with a glowing comet head and a fading tail. */
private fun DrawScope.drawGlow(shown: Float, active: Float, pulse: Float, played: Color, remaining: Color) {
    val cy = size.height / 2
    val x = size.width * shown
    val stroke = 3.dp.toPx()
    drawLine(remaining.copy(alpha = remaining.alpha * 0.7f), Offset(0f, cy), Offset(size.width, cy), stroke / 1.5f, StrokeCap.Round)
    if (x > 0f) {
        drawLine(
            Brush.horizontalGradient(listOf(played.copy(alpha = 0f), played.copy(alpha = 0.5f), played), startX = (x - size.width * 0.6f).coerceAtLeast(0f), endX = x),
            Offset(0f, cy), Offset(x, cy), stroke, StrokeCap.Round,
        )
    }
    val glow = (14.dp.toPx() + 8.dp.toPx() * active) * pulse
    drawCircle(Brush.radialGradient(listOf(played.copy(alpha = 0.55f), played.copy(alpha = 0f)), center = Offset(x, cy), radius = glow), glow, Offset(x, cy))
    drawCircle(Color.White, 4.dp.toPx() + 2.dp.toPx() * active, Offset(x, cy))
}

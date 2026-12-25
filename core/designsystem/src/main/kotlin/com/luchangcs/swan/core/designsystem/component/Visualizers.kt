package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Pseudo waveform derived from a seed until real PCM analysis is available. */
fun pseudoWaveform(seed: Long, bars: Int = 64): FloatArray {
    val s = abs(seed % 997).toDouble()
    return FloatArray(bars) { i ->
        val env = 0.35 + 0.65 * sin(Math.PI * i / bars)
        val v = 0.5 + 0.3 * sin(i * 0.7 + s) + 0.2 * sin(i * 2.3 + s * 3)
        (env * v).toFloat().coerceIn(0.08f, 1f)
    }
}

/** Mirrored spectrum bars; [values] are normalized 0..1 magnitudes (low → high frequency). */
@Composable
fun SpectrumBars(values: FloatArray, color: Color, modifier: Modifier = Modifier, accent: Color = Color.White) {
    Canvas(modifier) {
        val n = values.size
        if (n == 0) return@Canvas
        val gap = 3.dp.toPx()
        val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        values.forEachIndexed { i, v ->
            if (v < 0.02f) return@forEachIndexed // silent: draw nothing rather than a row of dashes
            val h = (size.height * v.coerceAtMost(1f)).coerceAtLeast(w)
            drawRoundRect(
                Brush.verticalGradient(listOf(accent, color), startY = size.height - h, endY = size.height),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2),
            )
        }
    }
}

/** Radial spectrum around a circle (the cover sits in the middle). */
@Composable
fun RingSpectrum(values: FloatArray, color: Color, modifier: Modifier = Modifier, innerRatio: Float = 0.33f) {
    Canvas(modifier) {
        val half = values.size
        if (half == 0) return@Canvas
        val bars = half * 2
        val c = center
        val r0 = size.minDimension * innerRatio
        val maxLen = size.minDimension * 0.15f
        for (i in 0 until bars) {
            val v = values[if (i < half) i else bars - 1 - i]
            val angle = (i.toFloat() / bars) * 2 * Math.PI - Math.PI / 2
            val cs = cos(angle).toFloat()
            val sn = sin(angle).toFloat()
            val start = Offset(c.x + cs * r0, c.y + sn * r0)
            val end = Offset(c.x + cs * (r0 + maxLen * v), c.y + sn * (r0 + maxLen * v))
            drawLine(Brush.linearGradient(listOf(color, Color.White), start, end), start, end, strokeWidth = size.minDimension / bars * 1.4f, cap = StrokeCap.Round)
        }
        drawCircle(color.copy(alpha = 0.25f), radius = r0 * 1.02f, style = Stroke(width = 10f))
    }
}

package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Seconds that advance only while [running], so a visual comes to rest when playback pauses. Read it inside the draw
 * block: then each frame only redraws, without recomposing.
 */
@Composable
private fun rememberRunningClock(running: Boolean): androidx.compose.runtime.State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    val on by rememberUpdatedState(running)
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L && on) t.floatValue += ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
            }
        }
    }
    return t
}

/** Averages [values] down (or stretches them up) to [n] columns. */
private fun resample(values: FloatArray, n: Int): FloatArray = FloatArray(n) { i ->
    if (values.isEmpty()) return@FloatArray 0f
    val from = i * values.size / n
    val to = ((i + 1) * values.size / n).coerceAtLeast(from + 1).coerceAtMost(values.size)
    var sum = 0f
    for (k in from until to) sum += values[k]
    sum / (to - from)
}

/**
 * Hi-fi LED matrix: a grid of dots lit from the bottom by the spectrum, with peak dots that hang for a moment and
 * then drop. Drawn below [topRatio] of the height (the cover sits above).
 */
@Composable
fun LedMatrix(values: FloatArray, color: Color, modifier: Modifier = Modifier, topRatio: Float = 0.42f) {
    val columns = 20
    val peaks = remember { FloatArray(columns) }
    val holds = remember { LongArray(columns) }
    // Keeps drawing every frame so falling peaks finish their drop when the spectrum stops updating.
    val tick = rememberRunningClock(true)
    Canvas(modifier) {
        tick.value
        val v = resample(values, columns)
        val rows = 12
        val top = size.height * topRatio
        val bottom = size.height * 0.94f
        val cell = minOf(size.width / columns, (bottom - top) / rows)
        val r = cell * 0.36f
        val left = (size.width - cell * columns) / 2
        val now = System.nanoTime()
        for (c in 0 until columns) {
            val level = (v[c].coerceIn(0f, 1f) * rows)
            // Peak hold: stays ~0.4 s, then falls.
            if (level >= peaks[c]) {
                peaks[c] = level
                holds[c] = now
            } else if (now - holds[c] > 400_000_000L) {
                peaks[c] = (peaks[c] - 0.18f).coerceAtLeast(level)
            }
            val cx = left + cell * (c + 0.5f)
            for (row in 0 until rows) {
                val cy = bottom - cell * (row + 0.5f)
                val lit = row < level
                val tint = if (lit) lerp(color, Color.White, row / (rows - 1f) * 0.7f) else Color.White.copy(alpha = 0.07f)
                drawCircle(tint, radius = r, center = Offset(cx, cy))
            }
            val peakRow = peaks[c].toInt().coerceIn(0, rows - 1)
            if (peaks[c] > 0.5f) drawCircle(Color.White, radius = r, center = Offset(cx, bottom - cell * (peakRow + 0.5f)))
        }
    }
}

private class Ripple(val born: Float, val strength: Float)

/** Rings spreading out from the cover on every bass hit, over a soft glow that breathes with the music. */
@Composable
fun RippleRings(bass: Float, color: Color, modifier: Modifier = Modifier, innerRatio: Float = 0.25f, playing: Boolean = true) {
    val ripples = remember { ArrayList<Ripple>() }
    val clock = remember { mutableFloatStateOf(0f) }
    val bassNow by rememberUpdatedState(bass)
    val playingNow by rememberUpdatedState(playing)
    LaunchedEffect(Unit) {
        var last = 0L
        var baseline = 0f
        var lastSpawn = -10f
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                var t = clock.floatValue
                if (playingNow) {
                    t += dt
                    // A hit: bass clearly above its recent average. A gentle ring also goes out now and then in quiet
                    // passages.
                    val b = bassNow
                    val hit = b > baseline * 1.25f + 0.05f && t - lastSpawn > 0.2f
                    if (hit || t - lastSpawn > 0.9f) {
                        ripples += Ripple(t, if (hit) b.coerceIn(0.45f, 1f) else 0.35f)
                        lastSpawn = t
                    }
                    baseline += (b - baseline) * 0.05f
                }
                ripples.removeAll { t - it.born > LIFE }
                clock.floatValue = t
            }
        }
    }
    val smooth = rememberSmoothed(bass, attack = 0.5f, release = 0.08f)
    Canvas(modifier) {
        val t = clock.floatValue
        val r0 = size.minDimension * innerRatio
        val r1 = size.minDimension * 0.5f
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = 0.35f + 0.3f * smooth), color.copy(alpha = 0f)), center, r0 * (1.5f + 0.4f * smooth)),
            radius = r0 * (1.5f + 0.4f * smooth),
        )
        ripples.forEach { p ->
            val k = ((t - p.born) / LIFE).coerceIn(0f, 1f)
            val eased = 1f - (1f - k) * (1f - k)
            val radius = r0 + (r1 - r0) * eased
            val alpha = (1f - k) * (0.5f + 0.5f * p.strength)
            val ring = lerp(color, Color.White, 0.3f)
            drawCircle(ring.copy(alpha = alpha * 0.35f), radius = radius, style = Stroke(width = (8f + 18f * p.strength * (1f - k)) * density))
            drawCircle(ring.copy(alpha = alpha), radius = radius, style = Stroke(width = (2.5f + 6f * p.strength * (1f - k)) * density))
        }
    }
}

private const val LIFE = 1.8f

/**
 * Aurora: three translucent layers of smooth waves rising from the bottom, shaped by the low, middle and high
 * frequencies and drifting sideways while music plays.
 */
@Composable
fun AuroraWaves(values: FloatArray, colors: List<Color>, modifier: Modifier = Modifier, playing: Boolean = true) {
    val clock = rememberRunningClock(playing)
    val path = remember { Path() }
    val crest = remember { Path() }
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val t = clock.value
        val third = values.size / 3
        val layers = listOf(
            values.copyOfRange(0, third), values.copyOfRange(third, third * 2), values.copyOfRange(third * 2, values.size),
        )
        val points = 9
        layers.forEachIndexed { li, band ->
            val v = resample(band, points)
            val color = colors[li % colors.size]
            val floor = size.height * (0.98f - li * 0.04f)
            val reach = size.height * (0.55f - li * 0.08f)
            crest.reset()
            var px = 0f
            var py = floor
            for (i in 0..points) {
                val x = size.width * i / points
                // Each layer drifts at its own speed; the spectrum lifts the crest under it.
                val drift = sin(t * (0.6f + li * 0.25f) + i * 0.9f + li * 2f) * 0.12f
                val level = (v[i.coerceAtMost(points - 1)] * 1.15f + 0.1f + drift).coerceIn(0.03f, 1f)
                val y = floor - reach * level
                if (i == 0) crest.moveTo(x, y) else crest.quadraticTo(px, py, (px + x) / 2, (py + y) / 2)
                px = x
                py = y
            }
            crest.lineTo(size.width, py)
            path.reset()
            path.addPath(crest)
            path.lineTo(size.width, size.height)
            path.lineTo(0f, size.height)
            path.close()
            drawPath(path, Brush.verticalGradient(listOf(color.copy(alpha = 0.8f), color.copy(alpha = 0.3f), Color.Transparent), startY = floor - reach, endY = size.height))
            drawPath(crest, lerp(color, Color.White, 0.6f).copy(alpha = 0.7f), style = Stroke(width = 2f * density))
        }
    }
}

/**
 * Bloom: a flower around the cover. Twelve outer petals grow with the lows and mids (mirrored, so it stays
 * symmetric), twelve inner ones in between with the highs. Turns slowly while music plays.
 */
@Composable
fun BloomPetals(values: FloatArray, color: Color, accent: Color, modifier: Modifier = Modifier, innerRatio: Float = 0.24f, playing: Boolean = true) {
    val clock = rememberRunningClock(playing)
    val petal = remember { Path() }
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val t = clock.value
        val count = 12
        val lows = resample(values.copyOfRange(0, values.size * 2 / 3), count / 2)
        val highs = resample(values.copyOfRange(values.size / 3, values.size), count / 2)
        val r0 = size.minDimension * innerRatio * 0.92f
        val reach = size.minDimension * 0.5f - r0
        val half = PI.toFloat() / count

        fun polar(angle: Float, r: Float) = Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)

        fun drawPetal(angle: Float, length: Float, width: Float, brush: Brush, edge: Color) {
            petal.reset()
            val a0 = angle - half * width
            val a1 = angle + half * width
            val tip = polar(angle, r0 + length)
            val start = polar(a0, r0)
            petal.moveTo(start.x, start.y)
            val c1 = polar(a0 - half * 0.3f, r0 + length * 0.55f)
            val c2 = polar(angle - half * 0.35f, r0 + length * 0.95f)
            petal.cubicTo(c1.x, c1.y, c2.x, c2.y, tip.x, tip.y)
            val c3 = polar(angle + half * 0.35f, r0 + length * 0.95f)
            val c4 = polar(a1 + half * 0.3f, r0 + length * 0.55f)
            val end = polar(a1, r0)
            petal.cubicTo(c3.x, c3.y, c4.x, c4.y, end.x, end.y)
            petal.close()
            drawPath(petal, brush)
            drawPath(petal, edge, style = Stroke(width = 1.2f * density))
        }

        val spin = t * 0.15f
        val outerBrush = Brush.radialGradient(listOf(color.copy(alpha = 0.85f), lerp(color, Color.White, 0.4f).copy(alpha = 0.5f)), center, r0 + reach)
        val innerBrush = Brush.radialGradient(listOf(accent.copy(alpha = 0.9f), accent.copy(alpha = 0.4f)), center, r0 + reach * 0.7f)
        for (i in 0 until count) {
            // Petal i and its mirror image use the same band.
            val band = if (i < count / 2) i else count - 1 - i
            val outer = reach * (0.18f + 0.82f * lows[band].coerceIn(0f, 1f))
            drawPetal(spin + i * 2 * half, outer, 0.9f, outerBrush, Color.White.copy(alpha = 0.35f))
        }
        for (i in 0 until count) {
            val band = if (i < count / 2) i else count - 1 - i
            val inner = reach * (0.1f + 0.5f * highs[band].coerceIn(0f, 1f))
            drawPetal(-spin * 1.5f + (i * 2 + 1) * half, inner, 0.7f, innerBrush, Color.White.copy(alpha = 0.25f))
        }
    }
}

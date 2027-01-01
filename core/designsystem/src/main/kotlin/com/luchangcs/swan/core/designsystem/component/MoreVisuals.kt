package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * State a visual keeps while Now Playing is closed (rings in flight, particles, the drift clock…), so a paused visual
 * reopens exactly as it was left instead of empty or reset. One visual of each kind is on screen at a time.
 */
private object VisualMemory {
    private val states = HashMap<String, Any>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(key: String, create: () -> T): T = synchronized(states) { states.getOrPut(key, create) as T }
}

@Composable
internal fun <T : Any> rememberVisualState(key: String, create: () -> T): T = remember(key) { VisualMemory.get(key, create) }

/**
 * Seconds that advance only while [running], so a visual comes to rest when playback pauses (and no frames are asked
 * for meanwhile). Read it inside the draw block: then each frame only redraws, without recomposing. Kept per [key]
 * across Now Playing being reopened.
 */
@Composable
internal fun rememberRunningClock(running: Boolean, key: String): State<Float> {
    val t = rememberVisualState("clock:$key") { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) t.floatValue += ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
            }
        }
    }
    return t
}

/**
 * True while [playing] and for [tailMs] after it stops: for visuals that wind down (falling peaks, dying flames). Also
 * true for a moment when first shown paused, so flames or peaks kept from before burn down instead of hanging.
 */
@Composable
internal fun rememberWindingDown(playing: Boolean, tailMs: Long): Boolean {
    var tail by remember { mutableStateOf(true) }
    LaunchedEffect(playing) {
        if (playing) {
            tail = true
        } else if (tail) {
            delay(tailMs)
            tail = false
        }
    }
    return playing || tail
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
fun LedMatrix(values: FloatArray, color: Color, modifier: Modifier = Modifier, topRatio: Float = 0.42f, playing: Boolean = true) {
    val columns = 20
    val peaks = rememberVisualState("led.peaks") { FloatArray(columns) }
    val holds = rememberVisualState("led.holds") { LongArray(columns) }
    // Keeps drawing every frame (also for a moment after a pause) so falling peaks finish their drop.
    val tick = rememberRunningClock(rememberWindingDown(playing, 2_000), "led")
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

private class RippleMemory {
    val ripples = ArrayList<Ripple>()
    val clock = mutableFloatStateOf(0f)
    var baseline = 0f
    var lastSpawn = -10f
}

/** Rings spreading out from the cover on every bass hit, over a soft glow that breathes with the music. */
@Composable
fun RippleRings(bass: Float, color: Color, modifier: Modifier = Modifier, innerRatio: Float = 0.25f, playing: Boolean = true) {
    val memory = rememberVisualState("ripple") { RippleMemory() }
    val ripples = memory.ripples
    val clock = memory.clock
    val bassNow by rememberUpdatedState(bass)
    val playingNow by rememberUpdatedState(playing)
    // Rings stand still while paused, so the loop only runs during playback.
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = 0L
        var baseline by memory::baseline
        var lastSpawn by memory::lastSpawn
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
    val clock = rememberRunningClock(playing, "aurora")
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
    val clock = rememberRunningClock(playing, "bloom")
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

private class Spark(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float)

private val FlameColors = listOf(Color(0xFFFFF6C8), Color(0xFFFFC93C), Color(0xFFFF7A00), Color(0xFFD62508), Color(0xFF6E0A02))

/**
 * Flames: bars in fire colors (yellow tips, deep red roots) that flicker and die down slowly, throwing sparks
 * upward on loud bands. Drawn below [topRatio] of the height (the cover sits above).
 */
@Composable
fun FlameBars(values: FloatArray, modifier: Modifier = Modifier, topRatio: Float = 0.43f, playing: Boolean = true) {
    val columns = 22
    val heat = rememberVisualState("flames.heat") { FloatArray(columns) }
    val sparks = rememberVisualState("flames.sparks") { ArrayList<Spark>() }
    val lastT = rememberVisualState("flames.last") { floatArrayOf(0f) }
    val random = remember { Random(7) }
    // Still ticking for a while after a pause, so flames burn down and sparks finish when the music stops.
    val clock = rememberRunningClock(rememberWindingDown(playing, 3_000), "flames")
    val playingNow by rememberUpdatedState(playing)
    Canvas(modifier) {
        val t = clock.value
        val dt = (t - lastT[0]).coerceIn(0f, 0.1f)
        lastT[0] = t
        val v = resample(values, columns)
        val top = size.height * topRatio
        val bottom = size.height * 0.96f
        val gap = 3f * density
        val w = (size.width - gap * (columns + 1)) / columns
        for (c in 0 until columns) {
            // Rises at once, burns down over about a second.
            heat[c] = maxOf(v[c].coerceIn(0f, 1f), heat[c] - dt * 0.9f)
            val flicker = 0.9f + 0.1f * sin(t * 23f + c * 1.7f) * sin(t * 9f + c)
            val h = ((bottom - top) * heat[c] * flicker).coerceAtLeast(2f * density)
            val x = gap + c * (w + gap)
            val y = bottom - h
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(0xFFFF5A00).copy(alpha = 0f), Color(0xFFFF5A00).copy(alpha = 0.28f)), startY = y - w, endY = bottom),
                topLeft = Offset(x - w * 0.35f, y - w), size = Size(w * 1.7f, h + w),
                cornerRadius = CornerRadius(w),
            )
            drawRoundRect(
                Brush.verticalGradient(FlameColors, startY = y, endY = bottom),
                topLeft = Offset(x, y), size = Size(w, h),
                cornerRadius = CornerRadius(w / 2),
            )
            if (playingNow && v[c] > 0.45f && random.nextFloat() < v[c] * dt * 9f && sparks.size < 90) {
                sparks += Spark(x + w / 2, y, (random.nextFloat() - 0.5f) * 40f * density, -(60f + random.nextFloat() * 140f) * density * (0.5f + v[c]), 1f)
            }
        }
        val it = sparks.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.life -= dt * 0.9f
            s.x += s.vx * dt
            s.y += s.vy * dt
            if (s.life <= 0f || s.y < top - (bottom - top) * 0.2f) { it.remove(); continue }
            drawCircle(lerp(Color(0xFFFF6A00), Color(0xFFFFF1A8), s.life).copy(alpha = s.life), radius = (1.2f + 1.8f * s.life) * density, center = Offset(s.x, s.y))
        }
    }
}

/**
 * Sea mist: the spectrum as a glowing wave line; earlier waves drift upward, widen and fade like layers of mist,
 * in sea blues. Drawn below [topRatio] of the height (the cover sits above).
 */
@Composable
fun MistWaves(values: FloatArray, modifier: Modifier = Modifier, topRatio: Float = 0.43f, playing: Boolean = true) {
    val points = 28
    val depth = 18
    val history = rememberVisualState("mist.history") { ArrayList<FloatArray>() }
    val lastPush = rememberVisualState("mist.last") { floatArrayOf(0f) }
    val path = remember { Path() }
    // The mist stops swaying while paused, like the other visuals.
    val clock = rememberRunningClock(playing, "mist")
    val playingNow by rememberUpdatedState(playing)
    Canvas(modifier) {
        val t = clock.value
        if (t - lastPush[0] > 0.055f) {
            lastPush[0] = t
            val v = resample(values, points)
            // Mirrored: lows swell in the middle, highs ripple at both edges.
            history.add(0, FloatArray(points) { i -> v[((points / 2 - 1) - minOf(i, points - 1 - i)) * 2] * if (playingNow) 1f else 0f })
            while (history.size > depth) history.removeAt(history.lastIndex)
        }
        val top = size.height * topRatio
        val base = size.height * 0.86f
        val amp = (base - top) * 0.55f
        for (age in history.indices.reversed()) {
            val wave = history[age]
            val k = age / (depth - 1f)
            val lift = (base - top) * 0.5f * k
            val spread = 1f + k * 0.25f
            path.reset()
            var px = 0f
            var py = 0f
            for (i in 0 until points) {
                val x = size.width / 2 + (size.width * (i / (points - 1f)) - size.width / 2) * spread
                val sway = sin(t * 1.3f + i * 0.5f + age * 0.35f) * 4f * density
                val y = base - lift - amp * wave[i].coerceIn(0f, 1f) + sway
                if (i == 0) path.moveTo(x, y) else path.quadraticTo(px, py, (px + x) / 2, (py + y) / 2)
                px = x
                py = y
            }
            path.lineTo(px, py)
            val color = lerp(Color(0xFFBFF7FF), lerp(Color(0xFF2EC4E6), Color(0xFF123C8C), k), minOf(1f, k * 3f))
            val alpha = (1f - k) * 0.9f
            if (age == 0) drawPath(path, color.copy(alpha = 0.35f), style = Stroke(width = 9f * density))
            drawPath(path, color.copy(alpha = alpha), style = Stroke(width = (if (age == 0) 3f else 1.6f) * density))
        }
    }
}

/**
 * Kaleidoscope: glowing strands mirrored into eight slices around the cover, bent by the spectrum, slowly turning
 * and cycling through colors, each leaving a short trail.
 */
@Composable
fun KaleidoStrands(values: FloatArray, bass: Float, modifier: Modifier = Modifier, innerRatio: Float = 0.2f, playing: Boolean = true) {
    val clock = rememberRunningClock(playing, "kaleido")
    val path = remember { Path() }
    val pulse = rememberSmoothed(bass, attack = 0.5f, release = 0.08f)
    Canvas(modifier) {
        val t = clock.value
        val slices = 8
        val half = PI.toFloat() / slices
        val v = resample(values, 12)
        val r0 = size.minDimension * innerRatio
        val r1 = size.minDimension * 0.5f
        drawCircle(
            Brush.radialGradient(listOf(Color.hsv(hue(t * 25f), 0.6f, 1f).copy(alpha = 0.25f + 0.35f * pulse), Color.Transparent), center, r1),
            radius = r1,
        )
        val steps = 12
        for (trail in 2 downTo 0) {
            val tt = t - trail * 0.07f
            for (s in 0 until 3) {
                path.reset()
                var px = 0f
                var py = 0f
                for (k in 0..steps) {
                    val f = k / steps.toFloat()
                    val r = r0 + (r1 - r0) * f
                    val band = v[(k + s * 4) % v.size].coerceIn(0f, 1f)
                    val angle = half * (sin(tt * (0.8f + s * 0.35f) + k * 0.45f + s * 2.1f) * (0.25f + 0.7f * band))
                    val x = center.x + cos(angle) * r
                    val y = center.y + sin(angle) * r
                    // Smooth curve through the midpoints.
                    if (k == 0) path.moveTo(x, y) else path.quadraticTo(px, py, (px + x) / 2, (py + y) / 2)
                    px = x
                    py = y
                }
                path.lineTo(px, py)
                val color = Color.hsv(hue(tt * 40f + s * 120f), 0.65f, 1f).copy(alpha = if (trail == 0) 0.95f else 0.35f / trail)
                val stroke = Stroke(width = (if (trail == 0) 2.6f else 1.6f) * density, cap = StrokeCap.Round)
                for (i in 0 until slices) {
                    val deg = i * 360f / slices + tt * 12f
                    withTransform({ rotate(deg, center) }) {
                        drawPath(path, color, style = stroke)
                        withTransform({ scale(1f, -1f, center) }) { drawPath(path, color, style = stroke) }
                    }
                }
            }
        }
    }
}

/** Wraps any angle into 0..360 (trails look back in time, so it can start negative). */
private fun hue(degrees: Float): Float = ((degrees % 360f) + 360f) % 360f

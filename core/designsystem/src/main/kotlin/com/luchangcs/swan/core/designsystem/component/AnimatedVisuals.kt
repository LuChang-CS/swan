package com.luchangcs.swan.core.designsystem.component

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.theme.Motion
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** AGSL runtime shaders exist from Android 13. */
val shadersSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * Apple Music style flowing backdrop: large soft blobs in the cover's colors drifting on slow Lissajous paths,
 * breathing with [energy] (the bass, 0..1). Pure Canvas, so it works on every supported Android version. [energy] is
 * read while drawing only, so the music moving it doesn't recompose anything.
 */
@Composable
fun FlowBackground(colors: CoverColors?, energy: () -> Float, modifier: Modifier = Modifier, playing: Boolean = true) {
    // The color covering most of the cover sets the tone (black for a red face on black, a lighter one for a light
    // cover); the blobs stay below a luminance where white text is still readable, helped by the scrim at the bottom
    // where the controls are.
    val base = colors?.backdrop?.withMaxLuminance(0.2f) ?: Color(0xFF1B1530)
    val palette = remember(colors) {
        val c = colors
        if (c == null) listOf(Color(0xFF6C4BFF), Color(0xFFB44CE0), Color(0xFFF0507C), Color(0xFF2B1B5A))
        else {
            // The cover's colors in proportion to their area (not its small accents), so a blue cover flows in blues.
            val filled = c.swatches.take(4) + List((4 - c.swatches.size).coerceAtLeast(0)) { i -> listOf(c.dominant, c.darkMuted, c.lightMuted)[i % 3] }
            filled.map { it.withMaxLuminance(0.34f) }
        }
    }
    // A new song's colors blend in over a moment instead of switching in one frame (read while drawing only).
    val baseAnim = animateColorAsState(base, tween(Motion.COLOR_BLEND_MS), label = "flowBase")
    val animated = palette.mapIndexed { i, c -> animateColorAsState(c, tween(Motion.COLOR_BLEND_MS), label = "flow$i") }
    // The blobs drift while music plays and rest while paused (a full-screen redraw every frame otherwise).
    val clock = rememberRunningClock(playing, "flow")
    val pulse = rememberSmoothedState(energy)
    Canvas(modifier) {
        val t = clock.value / FLOW_CYCLE_S % 1f
        drawRect(baseAnim.value)
        val w = size.width
        val h = size.height
        val big = max(w, h)
        animated.forEachIndexed { i, state ->
            val color = state.value
            val k1 = 3 + i
            val k2 = 2 + (i * 2) % 5
            val ph = i * 1.7f
            val a = 2 * PI.toFloat() * t
            val cx = w * (0.5f + 0.38f * sin(a * k1 + ph))
            val cy = h * (0.5f + 0.32f * cos(a * k2 + ph * 1.3f))
            val r = big * (0.42f + 0.08f * sin(a * (k1 + k2) + ph)) * (1f + pulse.value * 0.18f)
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = 0.78f), color.copy(alpha = 0.32f), color.copy(alpha = 0f)), Offset(cx, cy), r),
                radius = r, center = Offset(cx, cy),
            )
        }
        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.14f), 0.4f to Color.Black.copy(alpha = 0.02f), 1f to Color.Black.copy(alpha = 0.5f)))
    }
}

/** Glowing oscilloscope line of the latest audio snippet. */
@Composable
fun Oscilloscope(samples: FloatArray, color: Color, modifier: Modifier = Modifier) {
    val path = remember { Path() }
    // Auto gain so quiet passages still draw a lively line (capped so silence stays flat).
    val peak = samples.maxOfOrNull { abs(it) } ?: 0f
    val gain = rememberSmoothed((0.85f / peak.coerceAtLeast(0.12f)).coerceAtMost(6f), attack = 0.2f, release = 0.05f)
    Canvas(modifier) {
        if (samples.isEmpty()) return@Canvas
        path.reset()
        val mid = size.height / 2
        val amp = size.height * 0.42f
        val step = size.width / (samples.size - 1).coerceAtLeast(1)
        samples.forEachIndexed { i, v ->
            // Taper both ends so the line fades into the frame instead of ending abruptly.
            val edge = sin(PI.toFloat() * i / (samples.size - 1)).coerceAtLeast(0f)
            val y = mid - (v * gain).coerceIn(-1f, 1f) * amp * edge
            if (i == 0) path.moveTo(0f, y) else path.lineTo(i * step, y)
        }
        drawPath(path, color.copy(alpha = 0.18f), style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, color.copy(alpha = 0.35f), style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, Color.White, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val maxLife: Float, val radius: Float, val color: Int)

/** Particles streaming out of a ring (the cover sits inside); emission rate and speed follow the bass. */
@Composable
fun ParticleField(bass: Float, treble: Float, colors: List<Color>, modifier: Modifier = Modifier, innerRatio: Float = 0.3f, playing: Boolean = true) {
    val particles = rememberVisualState("particles") { ArrayList<Particle>(MAX_PARTICLES) }
    // Paused: the stream slows to a standstill (and picks up again on play) instead of carrying on by itself.
    val motion = animateFloatAsState(if (playing) 1f else 0f, tween(700), label = "particles")
    var frame by remember { mutableLongStateOf(0L) }
    val bassNow by rememberUpdatedState(bass)
    val trebleNow by rememberUpdatedState(treble)
    val random = remember { Random(42) }
    var lastNanos by remember { mutableLongStateOf(0L) }
    // Runs until the stream has come to a standstill after a pause; nothing is drawn anew while it stands still.
    LaunchedEffect(playing) {
        lastNanos = 0L
        while (playing || motion.value > 0f) {
            withFrameNanos { now ->
                val m = motion.value
                val dt = (if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1e9f).coerceAtMost(0.05f)) * m
                lastNanos = now
                val it = particles.iterator()
                while (it.hasNext()) {
                    val p = it.next()
                    p.life -= dt
                    if (p.life <= 0f) { it.remove(); continue }
                    // Slight swirl: rotate velocity a little each frame.
                    val s = 0.6f * dt
                    val nvx = p.vx - p.vy * s
                    val nvy = p.vy + p.vx * s
                    p.vx = nvx * (1f - 0.25f * dt)
                    p.vy = nvy * (1f - 0.25f * dt)
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                }
                val emit = ((2.5f + bassNow * 12f + trebleNow * 4f) * m).toInt()
                repeat(emit) {
                    if (particles.size >= MAX_PARTICLES) return@repeat
                    val a = random.nextFloat() * 2f * PI.toFloat()
                    val speed = 0.10f + bassNow * 0.55f + random.nextFloat() * 0.12f
                    val life = 1.4f + random.nextFloat() * 1.6f
                    particles += Particle(
                        x = cos(a) * innerRatio, y = sin(a) * innerRatio,
                        vx = cos(a) * speed, vy = sin(a) * speed,
                        life = life, maxLife = life,
                        radius = 0.003f + random.nextFloat() * 0.007f + bassNow * 0.004f,
                        color = random.nextInt(colors.size.coerceAtLeast(1)),
                    )
                }
                frame = now
            }
        }
    }
    Canvas(modifier) {
        if (frame < 0) return@Canvas // reading the frame state redraws every frame
        val half = size.minDimension / 2
        particles.forEach { p ->
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            val c = colors.getOrElse(p.color) { Color.White }
            val center = Offset(this.center.x + p.x * half, this.center.y + p.y * half)
            val r = p.radius * half * 2
            drawCircle(c.copy(alpha = alpha * 0.22f), radius = r * 3f, center = center)
            drawCircle(c.copy(alpha = alpha), radius = r, center = center)
        }
    }
}

private const val MAX_PARTICLES = 420
private const val FLOW_CYCLE_S = 90f
private const val SETTLED = 0.001f

/** Low-pass a jumpy 0..1 value so visuals breathe instead of flicker. */
@Composable
fun rememberSmoothed(value: Float, attack: Float = 0.35f, release: Float = 0.06f): Float {
    // Starts at the current value: a visual that appears doesn't swell up from nothing.
    var smooth by remember { mutableFloatStateOf(value) }
    val target by rememberUpdatedState(value)
    LaunchedEffect(Unit) {
        while (true) {
            // Settled: wait for the value to move instead of asking for every frame.
            if (abs(target - smooth) < SETTLED) {
                smooth = target
                snapshotFlow { target }.first { abs(it - smooth) >= SETTLED }
            }
            withFrameNanos {
                val k = if (target > smooth) attack else release
                smooth += (target - smooth) * k
            }
        }
    }
    return smooth
}

/** [rememberSmoothed] for a value that changes every frame: [value] is read outside composition, and so is the result. */
@Composable
fun rememberSmoothedState(value: () -> Float, attack: Float = 0.35f, release: Float = 0.06f): State<Float> {
    val source by rememberUpdatedState(value)
    val smooth = remember { mutableFloatStateOf(Snapshot.withoutReadObservation(value)) }
    LaunchedEffect(Unit) {
        while (true) {
            if (abs(source() - smooth.floatValue) < SETTLED) {
                smooth.floatValue = source()
                snapshotFlow { source() }.first { abs(it - smooth.floatValue) >= SETTLED }
            }
            withFrameNanos {
                val target = source()
                val k = if (target > smooth.floatValue) attack else release
                smooth.floatValue += (target - smooth.floatValue) * k
            }
        }
    }
    return smooth
}

private const val NEBULA_SRC = """
uniform float2 res;
uniform float time;
uniform float bass;
uniform float mid;
uniform float treble;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

half4 main(float2 frag) {
    float2 uv = (frag - 0.5 * res) / min(res.x, res.y);
    float r = length(uv);
    float a = atan(uv.y, uv.x);
    float t = time * 0.22;
    float2 p = uv * (2.6 - bass * 0.6);
    for (int i = 1; i < 6; i++) {
        float fi = float(i);
        p += float2(0.55 / fi * sin(fi * p.y + t + 0.3 * fi) + 0.7,
                    0.45 / fi * sin(fi * p.x + t * 1.3 + 0.3 * fi) - 1.4);
    }
    float v = 0.5 + 0.5 * sin(p.x + p.y);
    float w = 0.5 + 0.5 * sin(p.x * 0.7 - p.y * 1.3 + t * 2.0);
    half3 col = mix(c1.rgb, c2.rgb, v);
    col = mix(col, c3.rgb, w * 0.55);
    float ringR = 0.31 + bass * 0.06 + 0.012 * sin(a * 7.0 + time * 1.8) * (0.4 + treble * 2.0);
    float ring = smoothstep(0.035, 0.0, abs(r - ringR));
    float halo = smoothstep(0.16, 0.0, abs(r - ringR)) * (0.2 + mid * 0.5);
    col += half3(1.0) * (ring * (0.45 + treble * 0.7)) + col * halo;
    float alpha = smoothstep(0.5, 0.3, r);
    col = col * (0.72 + 0.5 * bass);
    return half4(col * alpha, alpha);
}
"""

/** Swirling AGSL nebula with a pulsing halo ring; only call when [shadersSupported]. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun NebulaShader(bass: Float, mid: Float, treble: Float, colors: List<Color>, modifier: Modifier = Modifier, playing: Boolean = true) {
    val shader = remember { RuntimeShader(NEBULA_SRC) }
    val brush = remember(shader) { ShaderBrush(shader) }
    var time by rememberVisualState("nebula") { mutableFloatStateOf(0f) }
    // Drifts to a stop while paused.
    val motion = animateFloatAsState(if (playing) 1f else 0f, tween(900), label = "nebula")
    LaunchedEffect(playing) {
        var last = withFrameNanos { it }
        while (playing || motion.value > 0f) withFrameNanos {
            time += (it - last) / 1e9f * motion.value
            last = it
        }
    }
    // Very light palettes would bloom into a white blob; pull them down to a mid tone.
    val c = (colors + List((3 - colors.size).coerceAtLeast(0)) { Color.White }).map { col ->
        val l = col.luminance()
        if (l > 0.45f) lerp(col, Color.Black, ((l - 0.45f) * 1.2f).coerceAtMost(0.55f)) else col
    }
    Canvas(modifier) {
        shader.setFloatUniform("res", size.width, size.height)
        shader.setFloatUniform("time", time)
        shader.setFloatUniform("bass", bass)
        shader.setFloatUniform("mid", mid)
        shader.setFloatUniform("treble", treble)
        shader.setColorUniform("c1", c[0].copy(alpha = 1f).toArgb())
        shader.setColorUniform("c2", c[1].copy(alpha = 1f).toArgb())
        shader.setColorUniform("c3", c[2].copy(alpha = 1f).toArgb())
        drawRect(brush)
    }
}

/** Bars with a soft reflection below the baseline; they never rise above [topRatio] of the height (the cover's spot). */
@Composable
fun ReflectedBars(values: FloatArray, color: Color, modifier: Modifier = Modifier, topRatio: Float = 0.03f) {
    Canvas(modifier) {
        val n = values.size
        if (n == 0) return@Canvas
        val gap = 4.dp.toPx()
        val w = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
        val base = size.height * 0.8f
        val tallest = base - size.height * topRatio
        values.forEachIndexed { i, raw ->
            val v = raw.coerceIn(0.02f, 1f)
            val h = tallest * v
            val x = i * (w + gap)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White, color), startY = base - h, endY = base),
                topLeft = Offset(x, base - h), size = Size(w, h),
                cornerRadius = CornerRadius(w / 2),
            )
            val rh = h * 0.42f
            drawRoundRect(
                Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent), startY = base + gap, endY = base + gap + rh),
                topLeft = Offset(x, base + gap), size = Size(w, rh),
                cornerRadius = CornerRadius(w / 2),
            )
        }
    }
}

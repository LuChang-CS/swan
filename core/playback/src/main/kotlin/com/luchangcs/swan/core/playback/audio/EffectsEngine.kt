package com.luchangcs.swan.core.playback.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** What the DSP should do; immutable so it can be swapped atomically from any thread. */
data class EffectsParams(
    /** Per-band EQ gain in dB, or null when the EQ is off. */
    val eqGainsDb: FloatArray? = null,
    val eqFrequencies: FloatArray = DEFAULT_FREQUENCIES,
    /** Overall gain in dB: EQ preamp + ReplayGain. */
    val gainDb: Float = 0f,
    /** −1 (left) … 1 (right). */
    val balance: Float = 0f,
    val mono: Boolean = false,
    /** Soft-limit peaks above −1 dBFS instead of hard clipping. */
    val limiter: Boolean = true,
) {
    val isNeutral: Boolean
        get() = (eqGainsDb == null || eqGainsDb.all { abs(it) < 0.05f }) && abs(gainDb) < 0.01f && abs(balance) < 0.001f && !mono

    override fun equals(other: Any?): Boolean = other is EffectsParams &&
        eqGainsDb.contentEqualsNullable(other.eqGainsDb) && eqFrequencies.contentEquals(other.eqFrequencies) &&
        gainDb == other.gainDb && balance == other.balance && mono == other.mono && limiter == other.limiter

    override fun hashCode(): Int = (eqGainsDb?.contentHashCode() ?: 0) * 31 + gainDb.hashCode() * 17 + balance.hashCode() + mono.hashCode() + limiter.hashCode()

    companion object {
        val DEFAULT_FREQUENCIES = floatArrayOf(31.25f, 62.5f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f)
        private fun FloatArray?.contentEqualsNullable(o: FloatArray?) = if (this == null) o == null else o != null && contentEquals(o)
    }
}

/**
 * Graphic EQ (RBJ peaking biquads), gain, balance, mono and a soft limiter on interleaved float PCM.
 * Gain changes are ramped to avoid clicks. Not thread safe: [process] runs on the audio thread, [params] may be
 * replaced from anywhere and is picked up at the next buffer.
 */
class EffectsEngine {
    @Volatile var params: EffectsParams = EffectsParams()

    private var sampleRate = 44_100
    private var channels = 2
    private var applied: EffectsParams? = null
    private var bands: Array<Biquad> = emptyArray()
    /** Filter state: [band][channel][2]. */
    private var state: Array<Array<FloatArray>> = emptyArray()
    private var currentGain = 1f
    private var currentLeft = 1f
    private var currentRight = 1f

    fun configure(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate
        this.channels = channels
        applied = null
        reset()
    }

    fun reset() {
        state = Array(bands.size) { Array(channels) { FloatArray(2) } }
    }

    val isNeutral: Boolean get() = params.isNeutral && currentGain == 1f && currentLeft == 1f && currentRight == 1f

    fun process(samples: FloatArray, frames: Int) {
        val p = params
        if (p != applied) rebuild(p)
        val targetGain = 10f.pow(p.gainDb / 20f)
        val targetLeft = if (channels >= 2) (1f - p.balance).coerceIn(0f, 1f) else 1f
        val targetRight = if (channels >= 2) (1f + p.balance).coerceIn(0f, 1f) else 1f
        // Reach the target within ~20 ms.
        val ramp = 1f - exp(-1f / (0.02f * sampleRate))
        val ch = channels
        var i = 0
        for (f in 0 until frames) {
            currentGain += (targetGain - currentGain) * ramp
            currentLeft += (targetLeft - currentLeft) * ramp
            currentRight += (targetRight - currentRight) * ramp
            if (p.mono && ch >= 2) {
                val m = (samples[i] + samples[i + 1]) * 0.5f
                samples[i] = m
                samples[i + 1] = m
            }
            for (c in 0 until ch) {
                var x = samples[i + c] * currentGain
                for (b in bands.indices) x = bands[b].process(x, state[b][c])
                if (ch >= 2) x *= if (c == 0) currentLeft else if (c == 1) currentRight else 1f
                samples[i + c] = if (p.limiter) softLimit(x) else x.coerceIn(-1f, 1f)
            }
            i += ch
        }
        if (abs(currentGain - targetGain) < 1e-4f) currentGain = targetGain
        if (abs(currentLeft - targetLeft) < 1e-4f) currentLeft = targetLeft
        if (abs(currentRight - targetRight) < 1e-4f) currentRight = targetRight
    }

    private fun rebuild(p: EffectsParams) {
        val gains = p.eqGainsDb
        val old = bands
        bands = if (gains == null) emptyArray() else p.eqFrequencies.indices
            .filter { abs(gains.getOrElse(it) { 0f }) >= 0.05f && p.eqFrequencies[it] < sampleRate * 0.45f }
            .map { Biquad.peaking(p.eqFrequencies[it], gains[it], Q, sampleRate) }
            .toTypedArray()
        // Keep filter memory when only coefficients change to avoid clicks while dragging sliders.
        if (old.size != bands.size || state.size != bands.size || state.firstOrNull()?.size != channels) reset()
        applied = p
    }

    companion object {
        private const val Q = 1.2f
        private const val KNEE = 0.89f // −1 dBFS

        fun softLimit(x: Float): Float {
            val a = abs(x)
            if (a <= KNEE) return x
            val over = (a - KNEE) / (1f - KNEE)
            val y = KNEE + (1f - KNEE) * tanh(over)
            return if (x < 0) -y else y
        }
    }
}

/** Transposed direct form II biquad with normalized coefficients. */
class Biquad(private val b0: Float, private val b1: Float, private val b2: Float, private val a1: Float, private val a2: Float) {
    fun process(x: Float, z: FloatArray): Float {
        val y = b0 * x + z[0]
        z[0] = b1 * x - a1 * y + z[1]
        z[1] = b2 * x - a2 * y
        return y
    }

    /** Linear magnitude response at [freq], for tests and drawing the EQ curve. */
    fun magnitudeAt(freq: Float, sampleRate: Int): Double {
        val w = 2 * PI * freq / sampleRate
        val cos1 = cos(w); val sin1 = sin(w); val cos2 = cos(2 * w); val sin2 = sin(2 * w)
        val nr = b0 + b1 * cos1 + b2 * cos2; val ni = -(b1 * sin1 + b2 * sin2)
        val dr = 1 + a1 * cos1 + a2 * cos2; val di = -(a1 * sin1 + a2 * sin2)
        return sqrt((nr * nr + ni * ni) / (dr * dr + di * di))
    }

    companion object {
        fun peaking(freq: Float, gainDb: Float, q: Float, sampleRate: Int): Biquad {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2 * PI * freq / sampleRate
            val alpha = sin(w0) / (2 * q)
            val cosW = cos(w0)
            val a0 = 1 + alpha / a
            return Biquad(
                ((1 + alpha * a) / a0).toFloat(),
                ((-2 * cosW) / a0).toFloat(),
                ((1 - alpha * a) / a0).toFloat(),
                ((-2 * cosW) / a0).toFloat(),
                ((1 - alpha / a) / a0).toFloat(),
            )
        }
    }
}

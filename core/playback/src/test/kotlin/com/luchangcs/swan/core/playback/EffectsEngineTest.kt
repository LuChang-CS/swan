package com.luchangcs.swan.core.playback

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.playback.audio.Biquad
import com.luchangcs.swan.core.playback.audio.EffectsEngine
import com.luchangcs.swan.core.playback.audio.EffectsParams
import org.junit.Test
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EffectsEngineTest {
    private val sr = 44_100

    private fun sine(freq: Float, amp: Float, frames: Int, channels: Int = 2) = FloatArray(frames * channels) { i ->
        (amp * sin(2 * PI * freq * (i / channels) / sr)).toFloat()
    }

    private fun rmsDb(x: FloatArray, from: Int = x.size / 2): Double {
        var s = 0.0
        for (i in from until x.size) s += x[i] * x[i]
        return 20 * log10(sqrt(s / (x.size - from)))
    }

    private fun run(params: EffectsParams, input: FloatArray, channels: Int = 2): FloatArray {
        val e = EffectsEngine()
        e.configure(sr, channels)
        e.params = params
        val buf = input.copyOf()
        e.process(buf, buf.size / channels)
        return buf
    }

    @Test fun peakingFilterHitsItsGainAtTheCenter() {
        val f = Biquad.peaking(1_000f, 6f, 1.2f, sr)
        assertThat(20 * log10(f.magnitudeAt(1_000f, sr))).isWithin(0.05).of(6.0)
        assertThat(20 * log10(f.magnitudeAt(31f, sr))).isWithin(0.3).of(0.0)
    }

    @Test fun eqBoostsOnlyItsBand() {
        val gains = FloatArray(10).also { it[1] = 6f } // 62.5 Hz
        val low = run(EffectsParams(eqGainsDb = gains, limiter = false), sine(62.5f, 0.1f, sr))
        val high = run(EffectsParams(eqGainsDb = gains, limiter = false), sine(4_000f, 0.1f, sr))
        val ref = rmsDb(sine(62.5f, 0.1f, sr))
        assertThat(rmsDb(low) - ref).isWithin(0.5).of(6.0)
        assertThat(rmsDb(high) - ref).isWithin(0.3).of(0.0)
    }

    @Test fun gainIsRampedAndReachesTarget() {
        val out = run(EffectsParams(gainDb = -6f), sine(440f, 0.5f, sr))
        assertThat(rmsDb(out) - rmsDb(sine(440f, 0.5f, sr))).isWithin(0.1).of(-6.0)
        // First sample is still close to unity gain: no sudden jump.
        val first = run(EffectsParams(gainDb = -20f), FloatArray(2) { 0.5f })
        assertThat(first[0]).isGreaterThan(0.45f)
    }

    @Test fun limiterKeepsPeaksBelowFullScale() {
        val out = run(EffectsParams(gainDb = 12f), sine(440f, 0.9f, 4_410))
        assertThat(out.maxOf { kotlin.math.abs(it) }).isAtMost(1f)
        assertThat(EffectsEngine.softLimit(0.5f)).isEqualTo(0.5f)
    }

    @Test fun balanceAndMono() {
        val stereo = FloatArray(2 * 4_410) { if (it % 2 == 0) 0.4f else 0f }
        val mono = run(EffectsParams(mono = true, limiter = false), stereo)
        assertThat(mono[mono.size - 2]).isWithin(1e-4f).of(0.2f)
        assertThat(mono[mono.size - 1]).isWithin(1e-4f).of(0.2f)
        val right = run(EffectsParams(balance = 1f, limiter = false), FloatArray(sr) { 0.4f })
        assertThat(right[right.size - 2]).isWithin(1e-3f).of(0f)
        assertThat(right[right.size - 1]).isWithin(1e-3f).of(0.4f)
    }

    @Test fun neutralParamsAreDetected() {
        assertThat(EffectsParams().isNeutral).isTrue()
        assertThat(EffectsParams(eqGainsDb = FloatArray(10)).isNeutral).isTrue()
        assertThat(EffectsParams(gainDb = -3f).isNeutral).isFalse()
    }
}

class ReplayGainTest {
    private val info = com.luchangcs.swan.core.data.repository.ReplayGainInfo(trackGain = -8f, trackPeak = 0.9f, albumGain = -6f, albumPeak = 1.0f, albumId = 1)
    private val base = com.luchangcs.swan.core.data.settings.AudioSettings(replayGain = com.luchangcs.swan.core.data.settings.ReplayGainMode.TRACK)

    @Test fun modes() {
        val g = com.luchangcs.swan.core.playback.audio.ReplayGain
        assertThat(g.gainDb(base.copy(replayGain = com.luchangcs.swan.core.data.settings.ReplayGainMode.OFF), info, false)).isEqualTo(0f)
        assertThat(g.gainDb(base, info, true)).isEqualTo(-8f)
        assertThat(g.gainDb(base.copy(replayGain = com.luchangcs.swan.core.data.settings.ReplayGainMode.ALBUM), info, false)).isEqualTo(-6f)
        assertThat(g.gainDb(base.copy(replayGain = com.luchangcs.swan.core.data.settings.ReplayGainMode.SMART), info, true)).isEqualTo(-6f)
        assertThat(g.gainDb(base.copy(replayGain = com.luchangcs.swan.core.data.settings.ReplayGainMode.SMART), info, false)).isEqualTo(-8f)
    }

    @Test fun preampClippingAndMissingTags() {
        val g = com.luchangcs.swan.core.playback.audio.ReplayGain
        // +10 dB preamp would push a 0.9 peak over full scale: limited to −20·log10(0.9) ≈ 0.915 dB.
        assertThat(g.gainDb(base.copy(rgPreampDb = 10f), info, false)).isWithin(0.01f).of(0.915f)
        assertThat(g.gainDb(base.copy(rgPreampDb = 10f, preventClipping = false), info, false)).isEqualTo(2f)
        assertThat(g.gainDb(base.copy(noRgPreampDb = -4f), null, false)).isEqualTo(-4f)
    }

    @Test fun garbageTagsAreIgnored() {
        val g = com.luchangcs.swan.core.playback.audio.ReplayGain
        val bad = info.copy(trackGain = 999f, trackPeak = Float.NaN, albumGain = Float.POSITIVE_INFINITY)
        // No usable gain: treated like a song without ReplayGain tags.
        assertThat(g.gainDb(base.copy(noRgPreampDb = -3f), bad, false)).isEqualTo(-3f)
        assertThat(g.gainDb(base, info.copy(trackGain = 999f), false)).isEqualTo(-6f)
    }
}

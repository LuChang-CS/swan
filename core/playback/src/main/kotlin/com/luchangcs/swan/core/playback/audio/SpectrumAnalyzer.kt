package com.luchangcs.swan.core.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.log10
import kotlin.math.pow

/**
 * Real-time spectrum of the audio being played, computed from decoded PCM inside the ExoPlayer pipeline
 * (no RECORD_AUDIO permission, works on every device). Analysis only runs while [start] has active callers.
 */
@Singleton
@UnstableApi
class SpectrumAnalyzer @Inject constructor() {
    private val ring = FloatArray(RING)
    private var writePos = 0
    private val lock = Any()
    @Volatile private var sampleRate = 44_100
    @Volatile private var capturing = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var users = 0

    private val _bands = MutableStateFlow(FloatArray(BANDS))
    /** Smoothed band magnitudes, 0..1, low → high frequency, log spaced. */
    val bands: StateFlow<FloatArray> = _bands.asStateFlow()

    /** Short-term bass energy 0..1, for cover pulsing. */
    private val _bass = MutableStateFlow(0f)
    val bass: StateFlow<Float> = _bass.asStateFlow()

    private val _wave = MutableStateFlow(FloatArray(WAVE_POINTS))
    /** Latest time-domain snippet (−1..1), aligned to a rising zero crossing so an oscilloscope stays steady. */
    val wave: StateFlow<FloatArray> = _wave.asStateFlow()

    val processor: AudioProcessor = Processor()

    @Synchronized
    fun start() {
        users++
        capturing = true
        if (job?.isActive == true) return
        job = scope.launch { analyzeLoop() }
    }

    @Synchronized
    fun stop() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) {
            capturing = false
            job?.cancel()
            job = null
            _bands.value = FloatArray(BANDS)
            _bass.value = 0f
            _wave.value = FloatArray(WAVE_POINTS)
        }
    }

    private suspend fun analyzeLoop() {
        val fft = Fft(FFT_SIZE)
        val window = FloatArray(FFT_SIZE)
        val mags = FloatArray(FFT_SIZE / 2)
        val smooth = FloatArray(BANDS)
        var lastWrite = -1
        var silentFrames = 0
        while (scope.isActive) {
            val wp: Int
            synchronized(lock) {
                wp = writePos
                for (i in 0 until FFT_SIZE) window[i] = ring[(wp - FFT_SIZE + i + RING) % RING]
            }
            // No new audio (paused): decay to zero.
            if (wp == lastWrite) silentFrames++ else silentFrames = 0
            lastWrite = wp
            if (silentFrames > 2) java.util.Arrays.fill(window, 0f)
            _wave.value = scopeSnippet(window)
            fft.magnitudes(window, mags)
            val sr = sampleRate
            for (b in 0 until BANDS) {
                val lo = bandEdge(b, sr)
                val hi = bandEdge(b + 1, sr).coerceAtLeast(lo + 1)
                var peak = 0f
                for (k in lo until hi.coerceAtMost(mags.size)) peak = maxOf(peak, mags[k])
                // dB scale mapped to 0..1 (−60 dB … 0 dB) with a gentle high-frequency tilt.
                val db = 20 * log10(peak.coerceAtLeast(1e-6f) * (1f + b * 0.06f))
                val target = ((db + 60f) / 60f).coerceIn(0f, 1f)
                smooth[b] = if (target > smooth[b]) smooth[b] + (target - smooth[b]) * 0.6f else smooth[b] * 0.86f + target * 0.14f
            }
            _bands.value = smooth.copyOf()
            _bass.value = (smooth[0] + smooth[1] + smooth[2]) / 3f
            delay(FRAME_MS)
        }
    }

    private fun scopeSnippet(window: FloatArray): FloatArray {
        val span = WAVE_POINTS * WAVE_STEP
        var start = window.size - span
        for (i in window.size - span - 1 downTo window.size - span - 1024) {
            if (i < 1) break
            if (window[i - 1] < 0f && window[i] >= 0f) { start = i; break }
        }
        return FloatArray(WAVE_POINTS) { window[start + it * WAVE_STEP] }
    }

    /** Log-spaced FFT bin boundaries from 40 Hz to 16 kHz. */
    private fun bandEdge(band: Int, sr: Int): Int {
        val f = 40.0 * (16_000.0 / 40.0).pow(band.toDouble() / BANDS)
        return (f / sr * FFT_SIZE).toInt().coerceIn(1, FFT_SIZE / 2)
    }

    private inner class Processor : BaseAudioProcessor() {
        private var channels = 2
        private var encoding = C.ENCODING_PCM_16BIT

        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            encoding = inputAudioFormat.encoding
            channels = inputAudioFormat.channelCount.coerceAtLeast(1)
            sampleRate = inputAudioFormat.sampleRate
            // Pass-through: output format equals input format.
            return inputAudioFormat
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val size = inputBuffer.remaining()
            if (size == 0) return
            if (capturing) capture(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
            replaceOutputBuffer(size).put(inputBuffer).flip()
        }

        private fun capture(buf: ByteBuffer) {
            synchronized(lock) {
                when (encoding) {
                    C.ENCODING_PCM_16BIT -> {
                        val frames = buf.remaining() / (2 * channels)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until channels) sum += buf.short.toFloat() / 32768f
                            ring[writePos] = sum / channels
                            writePos = (writePos + 1) % RING
                        }
                    }
                    C.ENCODING_PCM_FLOAT -> {
                        val frames = buf.remaining() / (4 * channels)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until channels) sum += buf.float
                            ring[writePos] = sum / channels
                            writePos = (writePos + 1) % RING
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    companion object {
        const val BANDS = 48
        private const val FFT_SIZE = 2048
        private const val RING = 8192
        private const val FRAME_MS = 16L
        const val WAVE_POINTS = 256
        private const val WAVE_STEP = 2
    }
}

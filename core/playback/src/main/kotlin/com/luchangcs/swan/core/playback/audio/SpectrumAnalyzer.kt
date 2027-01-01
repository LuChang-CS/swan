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
import java.util.Arrays
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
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
    /** Frames captured so far (the ring holds the latest [RING]). */
    private var written = 0L
    /** [written] when the pipeline was last flushed (seek, new song): what follows starts playing about then. */
    private var flushedAt = 0L
    private var flushes = 0
    private val lock = Any()
    @Volatile private var sampleRate = 44_100
    @Volatile private var capturing = false
    /** When audio last came through while capturing (0 = never). */
    @Volatile private var lastCaptureNanos = 0L

    /**
     * The player is playing. While paused the pipeline still decodes ahead (a restored or newly picked song fills the
     * device buffer before it starts), and none of that may show as movement until it is actually heard.
     */
    @Volatile var playing = false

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

    /**
     * Audio is decoded in bursts, well ahead of what is heard. Instead of always analysing the newest samples (which
     * jump with each burst and look silent in between, hence the flicker), a cursor walks through the captured audio
     * in real time, a little behind the decoder, so the visuals follow what is actually playing.
     */
    private suspend fun analyzeLoop() {
        val fft = Fft(FFT_SIZE)
        val window = FloatArray(FFT_SIZE)
        val mags = FloatArray(FFT_SIZE / 2)
        val smooth = FloatArray(BANDS)
        val waveSmooth = FloatArray(WAVE_POINTS)
        var cursor = -1.0
        var seenFlushes = -1
        var lastNanos = System.nanoTime()
        var starvedFrames = 0
        // Flushed (seek, new song) and not played since: playback starts from the flush, not [lag] before the newest.
        var freshFlush = false
        // Started while paused (Now Playing opened on a paused song): the ring still holds audio from whenever the
        // visuals last ran. Begin silent instead of replaying a burst of it; playback picks up as on any resume.
        if (lastNanos - lastCaptureNanos > IDLE_NANOS) {
            synchronized(lock) {
                cursor = written.toDouble()
                seenFlushes = flushes
            }
            starvedFrames = RESUME_FRAMES + 1
        }
        while (scope.isActive) {
            val now = System.nanoTime()
            val sr = sampleRate
            val lag = sr * LAG_SECONDS
            val isPlaying = playing
            synchronized(lock) {
                val w = written
                when {
                    seenFlushes != flushes -> {
                        // After a seek or a new song, playback restarts with the first samples captured after the flush.
                        freshFlush = seenFlushes >= 0
                        cursor = if (freshFlush) flushedAt.toDouble() else w - lag
                        seenFlushes = flushes
                    }
                    !isPlaying -> Unit
                    // Resuming after a pause: the device still holds about [lag] of earlier audio to play first.
                    starvedFrames > RESUME_FRAMES && w > cursor && !freshFlush -> cursor = w - lag
                    else -> {
                        cursor += (now - lastNanos) / 1e9 * sr
                        // Only once audio after the flush is actually playing (a new song can take a while to start).
                        if (cursor < w) freshFlush = false
                    }
                }
                val starved = !isPlaying || cursor >= w
                cursor = cursor.coerceIn((w - RING + FFT_SIZE).toDouble().coerceAtLeast(0.0), w.toDouble())
                starvedFrames = if (starved) starvedFrames + 1 else 0
                val end = cursor.toLong()
                for (i in 0 until FFT_SIZE) {
                    val pos = end - FFT_SIZE + i
                    window[i] = if (pos < 0) 0f else ring[(pos % RING).toInt()]
                }
            }
            lastNanos = now
            // Nothing new to play (paused or stopped): fall quietly to zero.
            if (starvedFrames > 2) Arrays.fill(window, 0f)
            // Already at rest: publish nothing (each new array would redraw the visuals) and look less often.
            if (starvedFrames > 2 && smooth.all { it < REST } && waveSmooth.all { abs(it) < REST }) {
                if (_bands.value.any { it != 0f } || _bass.value != 0f || _wave.value.any { it != 0f }) {
                    Arrays.fill(smooth, 0f)
                    Arrays.fill(waveSmooth, 0f)
                    _bands.value = FloatArray(BANDS)
                    _bass.value = 0f
                    _wave.value = FloatArray(WAVE_POINTS)
                }
                delay(IDLE_FRAME_MS)
                continue
            }
            val snippet = scopeSnippet(window)
            for (i in waveSmooth.indices) waveSmooth[i] = waveSmooth[i] * 0.55f + snippet[i] * 0.45f
            _wave.value = waveSmooth.copyOf()
            fft.magnitudes(window, mags)
            for (b in 0 until BANDS) {
                val lo = bandEdge(b, sr)
                val hi = bandEdge(b + 1, sr).coerceAtLeast(lo + 1)
                var peak = 0f
                for (k in lo until hi.coerceAtMost(mags.size)) peak = maxOf(peak, mags[k])
                // dB scale mapped to 0..1 (−60 dB … 0 dB) with a gentle high-frequency tilt.
                val db = 20 * log10(peak.coerceAtLeast(1e-6f) * (1f + b * 0.06f))
                val target = ((db + 60f) / 60f).coerceIn(0f, 1f)
                // Rises quickly, falls slowly: lively without flickering.
                smooth[b] = if (target > smooth[b]) smooth[b] + (target - smooth[b]) * 0.4f else smooth[b] * 0.92f + target * 0.08f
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

        override fun onFlush() {
            synchronized(lock) {
                flushedAt = written
                flushes++
            }
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val size = inputBuffer.remaining()
            if (size == 0) return
            if (capturing) capture(inputBuffer.duplicate().order(ByteOrder.nativeOrder()))
            replaceOutputBuffer(size).put(inputBuffer).flip()
        }

        private fun capture(buf: ByteBuffer) {
            lastCaptureNanos = System.nanoTime()
            synchronized(lock) {
                when (encoding) {
                    C.ENCODING_PCM_16BIT -> {
                        val frames = buf.remaining() / (2 * channels)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until channels) sum += buf.short.toFloat() / 32768f
                            ring[(written % RING).toInt()] = sum / channels
                            written++
                        }
                    }
                    C.ENCODING_PCM_FLOAT -> {
                        val frames = buf.remaining() / (4 * channels)
                        for (f in 0 until frames) {
                            var sum = 0f
                            for (c in 0 until channels) sum += buf.float
                            ring[(written % RING).toInt()] = sum / channels
                            written++
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    companion object {
        const val BANDS = 48
        private const val IDLE_NANOS = 400_000_000L
        private const val FFT_SIZE = 2048
        /** About 3 s at 44.1 kHz: room for everything decoded ahead of playback. */
        private const val RING = 1 shl 17
        /** How far playback typically trails the decoder (the device's audio buffer). */
        private const val LAG_SECONDS = 0.35
        private const val RESUME_FRAMES = 10
        private const val FRAME_MS = 16L
        private const val IDLE_FRAME_MS = 50L
        private const val REST = 0.002f
        const val WAVE_POINTS = 256
        private const val WAVE_STEP = 2
    }
}

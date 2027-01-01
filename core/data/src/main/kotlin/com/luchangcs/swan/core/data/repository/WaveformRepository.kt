package com.luchangcs.swan.core.data.repository

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import com.luchangcs.swan.core.data.scan.LevelSampler
import com.luchangcs.swan.core.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext
import kotlin.math.sqrt

/**
 * Loudness envelope of a track for the waveform seek bar. Instead of decoding the whole file it seeks to [POINTS]
 * evenly spaced positions and decodes a short window at each (well under a second for a typical song), then caches
 * the result on disk keyed by the file's modification time.
 */
@Singleton
class WaveformRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val samplers: Set<@JvmSuppressWildcards LevelSampler>,
) {
    private val memory = LruCache<String, FloatArray>(48)
    private val decodeLock = Mutex()

    suspend fun load(song: Song): FloatArray? = withContext(Dispatchers.IO) {
        val stamp = song.path.takeIf { it.isNotEmpty() }?.let { File(it).lastModified() } ?: 0L
        val key = "${song.id}-$stamp"
        memory.get(key)?.let { return@withContext it }
        val file = File(File(context.cacheDir, "waveforms"), "${song.id}.wf")
        readCache(file, stamp)?.let { memory.put(key, it); return@withContext it }
        // One decode at a time: skipping through a queue quickly should not spin up several codecs.
        val wave = decodeLock.withLock {
            coroutineContext.ensureActive()
            runCatching { extract(song) }.getOrNull()
                ?: if (song.isCueTrack) null else samplers.firstNotNullOfOrNull { s -> runCatching { s.levels(song.path, song.durationMs, POINTS)?.let { shape(it) } }.getOrNull() }
        } ?: return@withContext null
        memory.put(key, wave)
        runCatching { writeCache(file, stamp, wave) }
        wave
    }

    private fun readCache(file: File, stamp: Long): FloatArray? = runCatching {
        if (!file.exists()) return null
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != VERSION || input.readLong() != stamp) return null
            FloatArray(input.readInt()) { input.readFloat() }
        }
    }.getOrNull()

    private fun writeCache(file: File, stamp: Long, wave: FloatArray) {
        file.parentFile?.mkdirs()
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeInt(VERSION)
            out.writeLong(stamp)
            out.writeInt(wave.size)
            wave.forEach(out::writeFloat)
        }
    }

    private suspend fun extract(song: Song): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (song.path.isNotEmpty() && File(song.path).canRead()) extractor.setDataSource(song.path)
            else extractor.setDataSource(context, Uri.parse(song.uri), null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val fileUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else song.startMs * 1000 + song.durationMs * 1000
            // CUE tracks only sample their own slice of the file.
            val startUs = song.startMs * 1000
            val durationUs = (song.endMs?.times(1000) ?: fileUs) - startUs
            if (durationUs <= 0) return null
            codec = MediaCodec.createDecoderByType(mime).apply { configure(format, null, null, 0); start() }
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            val info = MediaCodec.BufferInfo()
            val levels = FloatArray(POINTS)
            for (p in 0 until POINTS) {
                coroutineContext.ensureActive()
                val target = startUs + durationUs * (p + 0.5) / POINTS
                extractor.seekTo(target.toLong(), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                codec.flush()
                var sumSq = 0.0
                var count = 0
                var inputDone = false
                var guard = 0
                while (count < WINDOW_SAMPLES && guard++ < 64) {
                    if (!inputDone) {
                        val ii = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (ii >= 0) {
                            val buffer = codec.getInputBuffer(ii)!!
                            val n = extractor.readSampleData(buffer, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(ii, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val oi = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                    when {
                        oi >= 0 -> {
                            val out = codec.getOutputBuffer(oi)
                            if (out != null && info.size > 0) {
                                out.position(info.offset)
                                out.limit(info.offset + info.size)
                                val buf = out.slice().order(ByteOrder.nativeOrder())
                                when (encoding) {
                                    AudioFormat.ENCODING_PCM_FLOAT -> while (buf.remaining() >= 4) { val v = buf.float; sumSq += v * v; count++ }
                                    AudioFormat.ENCODING_PCM_32BIT -> while (buf.remaining() >= 4) { val v = buf.int / 2.147483648e9; sumSq += v * v; count++ }
                                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> while (buf.remaining() >= 3) {
                                        val b0 = buf.get().toInt() and 0xFF
                                        val b1 = buf.get().toInt() and 0xFF
                                        val b2 = buf.get().toInt()
                                        val v = ((b2 shl 16) or (b1 shl 8) or b0) / 8_388_608.0
                                        sumSq += v * v; count++
                                    }
                                    AudioFormat.ENCODING_PCM_8BIT -> while (buf.remaining() >= 1) { val v = ((buf.get().toInt() and 0xFF) - 128) / 128.0; sumSq += v * v; count++ }
                                    else -> while (buf.remaining() >= 2) { val v = buf.short / 32768.0; sumSq += v * v; count++ }
                                }
                            }
                            codec.releaseOutputBuffer(oi, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                        oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val f = codec.outputFormat
                            if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                }
                levels[p] = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
            }
            return shape(levels)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    companion object {
        const val POINTS = 64
        private const val VERSION = 2
        private const val WINDOW_SAMPLES = 16384
        private const val TIMEOUT_US = 10_000L

        /** Normalizes RMS levels to 0..1 (linear, so loud masters still show verse / chorus contrast). */
        fun shape(levels: FloatArray): FloatArray? {
            val max = levels.maxOrNull() ?: return null
            if (max <= 1e-5f) return null
            return FloatArray(levels.size) { (levels[it] / max).coerceIn(0.06f, 1f) }
        }
    }
}

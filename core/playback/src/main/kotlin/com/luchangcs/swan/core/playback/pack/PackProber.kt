package com.luchangcs.swan.core.playback.pack

import android.net.Uri
import android.os.ParcelFileDescriptor
import com.luchangcs.swan.core.data.scan.AudioProber
import com.luchangcs.swan.core.data.scan.LevelSampler
import com.luchangcs.swan.core.data.scan.ProbedAudio
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import kotlin.math.sqrt

/** Lets the library scanner learn durations of pack-only formats (WMA, TAK, DSD …) from the decoder pack. */
class PackProber @Inject constructor(private val pack: DecoderPack) : AudioProber {
    override fun probe(path: String): ProbedAudio? {
        if (!DecoderPack.needsPack(path)) return null
        val service = pack.service() ?: return null
        val format = pack.format(service, Uri.fromFile(File(path)))
        if (format.durationUs <= 0) return null
        // The pack reports its output rate, which for DSD is a PCM rate rather than the file's own.
        val rate = format.sampleRate.takeUnless { format.codec.startsWith("dsd") }
        return ProbedAudio(format.durationUs / 1000, rate)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PackProberModule {
    @Binds
    @IntoSet
    abstract fun packProber(prober: PackProber): AudioProber
}

/** Waveform levels for pack-only formats: decodes a short window at each point through the pack. */
class PackLevelSampler @Inject constructor(private val pack: DecoderPack) : LevelSampler {
    override fun levels(path: String, durationMs: Long, points: Int): FloatArray? {
        if (!DecoderPack.needsPack(path) || durationMs <= 0) return null
        val service = pack.service() ?: return null
        val source = Uri.fromFile(File(path))
        val format = pack.format(service, source)
        val window = ByteArray(WINDOW_FRAMES * format.channels * 4)
        return FloatArray(points) { p ->
            val startUs = durationMs * 1000 * (2 * p + 1) / (2 * points)
            val pipe = ParcelFileDescriptor.createPipe()
            pack.openFile(source).use { service.start(it, startUs, pipe[1]) }
            pipe[1].close()
            var read = 0
            ParcelFileDescriptor.AutoCloseInputStream(pipe[0]).use { input ->
                while (read < window.size) {
                    val n = input.read(window, read, window.size - read)
                    if (n < 0) break
                    read += n
                }
            }
            val buf = ByteBuffer.wrap(window, 0, read - read % 4).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            var sum = 0.0
            val count = buf.remaining()
            while (buf.hasRemaining()) { val v = buf.get(); sum += v * v }
            if (count > 0) sqrt(sum / count).toFloat() else 0f
        }
    }

    private companion object {
        const val WINDOW_FRAMES = 8192
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class PackLevelSamplerModule {
    @Binds
    @IntoSet
    abstract fun packSampler(sampler: PackLevelSampler): LevelSampler
}

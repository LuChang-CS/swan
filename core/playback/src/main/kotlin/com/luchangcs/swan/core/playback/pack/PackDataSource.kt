package com.luchangcs.swan.core.playback.pack

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Serves a decoder pack stream as a WAV file (float PCM), so ExoPlayer's own WAV extractor handles duration and
 * seeking: a seek reopens this source at a byte offset, which maps to a time the pack starts decoding from.
 */
@UnstableApi
internal class PackDataSource(private val pack: DecoderPack) : BaseDataSource(/* isNetwork = */ false) {
    private var uri: Uri? = null
    private var input: InputStream? = null
    private var header = ByteArray(0)
    private var headerPos = 0
    private var skip = 0L
    private var remaining = 0L
    private var opened = false
    /** Bytes of audio still expected when the length is known, to tell a finished song from a pack that died. */
    private var earlyEndTolerance = Long.MAX_VALUE

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val source = DecoderPack.unwrap(dataSpec.uri) ?: throw DataSourceException(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        val service = pack.service() ?: throw PackMissingException()
        val format = pack.format(service, source)
        val blockAlign = format.channels * 4
        // Unknown duration: claim three hours; playback simply ends when the pack runs out of samples.
        val durationUs = format.durationUs.takeIf { it > 0 } ?: (3 * 3600 * 1_000_000L)
        val frames = durationUs * format.sampleRate / 1_000_000
        val dataSize = min(frames * blockAlign, MAX_DATA_SIZE / blockAlign * blockAlign)
        val wav = wavHeader(format.sampleRate, format.channels, dataSize)
        val total = wav.size + dataSize
        val position = dataSpec.position
        if (position > total) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)

        val dataPosition = (position - wav.size).coerceAtLeast(0)
        val startFrame = dataPosition / blockAlign
        header = if (position < wav.size) wav.copyOfRange(position.toInt(), wav.size) else ByteArray(0)
        headerPos = 0
        skip = dataPosition - startFrame * blockAlign

        val pipe = ParcelFileDescriptor.createPipe()
        pack.openFile(source).use { file -> service.start(file, startFrame * 1_000_000 / format.sampleRate, pipe[1]) }
        pipe[1].close()
        input = ParcelFileDescriptor.AutoCloseInputStream(pipe[0])
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else total - position
        earlyEndTolerance = if (format.durationUs > 0) (format.sampleRate.toLong() * blockAlign * EARLY_END_SECONDS) else Long.MAX_VALUE
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT
        val want = min(length.toLong(), remaining).toInt()
        val n = if (headerPos < header.size) {
            val c = min(want, header.size - headerPos)
            System.arraycopy(header, headerPos, buffer, offset, c)
            headerPos += c
            c
        } else {
            val stream = input ?: return C.RESULT_END_OF_INPUT
            while (skip > 0) {
                val s = stream.skip(skip)
                if (s <= 0) return C.RESULT_END_OF_INPUT
                skip -= s
            }
            val r = stream.read(buffer, offset, want)
            if (r < 0) {
                // Much of a known length missing and the pack gone: an error, not the end of the song (which
                // would skip ahead silently and count as a full play).
                if (remaining > earlyEndTolerance && !pack.isConnected) throw IOException("The decoder pack stopped")
                return C.RESULT_END_OF_INPUT
            }
            r
        }
        remaining -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        try {
            input?.close() // the pack sees EPIPE and stops decoding
        } finally {
            input = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    companion object {
        private const val MAX_DATA_SIZE = 0xFFFF_FFFFL - 64
        private const val EARLY_END_SECONDS = 5L

        /** 44-byte RIFF/WAVE header for interleaved 32-bit float PCM. */
        fun wavHeader(sampleRate: Int, channels: Int, dataSize: Long): ByteArray {
            val blockAlign = channels * 4
            return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt((36 + dataSize).toInt()); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(3 /* IEEE float */); putShort(channels.toShort())
                putInt(sampleRate); putInt(sampleRate * blockAlign); putShort(blockAlign.toShort()); putShort(32)
                put("data".toByteArray()); putInt(dataSize.toInt())
            }.array()
        }
    }
}

/** Sends `swanpack://` URIs to the decoder pack and everything else to Media3's default data source. */
@UnstableApi
internal class RoutingDataSource(private val pack: PackDataSource, private val default: DataSource) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        pack.addTransferListener(transferListener)
        default.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val target = if (dataSpec.uri.scheme == DecoderPack.SCHEME) pack else default
        active = target
        return target.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }

    class Factory(private val context: Context, private val pack: DecoderPack) : DataSource.Factory {
        private val defaults = DefaultDataSource.Factory(context)
        override fun createDataSource(): DataSource = RoutingDataSource(PackDataSource(pack), defaults.createDataSource())
    }
}

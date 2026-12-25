package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readFully
import com.luchangcs.swan.core.metadata.io.startsWithAscii
import com.luchangcs.swan.core.metadata.io.u24be
import com.luchangcs.swan.core.metadata.io.u8

/** Native FLAC: `fLaC` followed by metadata blocks (STREAMINFO, VORBIS_COMMENT, PICTURE, …). */
internal object FlacReader {
    private const val STREAMINFO = 0
    private const val VORBIS_COMMENT = 4
    private const val PICTURE = 6

    fun read(source: RandomAccessSource, start: Long, builder: MetadataBuilder, readPictures: Boolean) {
        if (!source.readFully(start, 4).startsWithAscii("fLaC")) return
        var pos = start + 4
        var last = false
        var guard = 0
        while (!last && pos + 4 <= source.length && guard++ < 1024) {
            val header = source.readFully(pos, 4)
            last = header.u8(0) and 0x80 != 0
            val type = header.u8(0) and 0x7F
            val len = header.u24be(1)
            val body = pos + 4
            when (type) {
                STREAMINFO -> builder.audio = streamInfo(source.readFully(body, minOf(len, 34)), source.length, body + len)
                VORBIS_COMMENT -> VorbisComments.parse(source.readFully(body, len), 0, builder, readPictures)
                PICTURE -> {
                    builder.hasPicture = true
                    if (readPictures) VorbisComments.parsePictureBlock(source.readFully(body, len), 0)?.let { builder.pictures += it }
                }
            }
            pos = body + len
        }
        builder.audio = builder.audio?.let { a ->
            val audioBytes = source.length - pos
            val kbps = a.durationMs?.takeIf { it > 0 }?.let { (audioBytes * 8 / it).toInt() }
            a.copy(bitrate = kbps)
        }
    }

    private fun streamInfo(b: ByteArray, fileLength: Long, audioStart: Long): AudioProperties {
        if (b.size < 18) return AudioProperties(AudioFormat.FLAC)
        // Bytes 10..17: 20 bits sample rate, 3 bits channels-1, 5 bits bps-1, 36 bits total samples.
        val sampleRate = (b.u8(10) shl 12) or (b.u8(11) shl 4) or (b.u8(12) shr 4)
        val channels = ((b.u8(12) shr 1) and 0x07) + 1
        val bitDepth = (((b.u8(12) and 0x01) shl 4) or (b.u8(13) shr 4)) + 1
        val totalSamples = ((b.u8(13) and 0x0F).toLong() shl 32) or
            (b.u8(14).toLong() shl 24) or (b.u8(15).toLong() shl 16) or (b.u8(16).toLong() shl 8) or b.u8(17).toLong()
        val duration = if (sampleRate > 0 && totalSamples > 0) totalSamples * 1000 / sampleRate else null
        return AudioProperties(AudioFormat.FLAC, duration, sampleRate.takeIf { it > 0 }, bitDepth, channels)
    }
}

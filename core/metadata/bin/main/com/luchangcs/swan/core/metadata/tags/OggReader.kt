package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readFully
import com.luchangcs.swan.core.metadata.io.readUpTo
import com.luchangcs.swan.core.metadata.io.startsWithAscii
import com.luchangcs.swan.core.metadata.io.u32le
import com.luchangcs.swan.core.metadata.io.u8
import java.io.ByteArrayOutputStream

/** Ogg Vorbis / Opus / FLAC-in-Ogg: identification + comment headers, duration from the last granule. */
internal object OggReader {
    fun read(src: RandomAccessSource, b: MetadataBuilder, pics: Boolean) {
        val packets = firstPackets(src, 3)
        val id = packets.getOrNull(0) ?: return
        var sampleRate: Int? = null
        var channels: Int? = null
        var format = AudioFormat.VORBIS
        var preSkip = 0
        when {
            id.size >= 30 && id[0] == 1.toByte() && id.startsWithAscii("vorbis", 1) -> {
                channels = id.u8(11)
                sampleRate = id.u32le(12).toInt()
                packets.getOrNull(1)?.takeIf { it.size > 7 && it[0] == 3.toByte() && it.startsWithAscii("vorbis", 1) }
                    ?.let { VorbisComments.parse(it, 7, b, pics) }
            }
            id.startsWithAscii("OpusHead") && id.size >= 19 -> {
                format = AudioFormat.OPUS
                channels = id.u8(9)
                preSkip = id.u8(10) or (id.u8(11) shl 8)
                sampleRate = 48000
                packets.getOrNull(1)?.takeIf { it.startsWithAscii("OpusTags") }?.let { VorbisComments.parse(it, 8, b, pics) }
            }
            else -> return
        }
        val granule = lastGranule(src)
        val durationMs = if (granule != null && sampleRate != null && sampleRate > 0) (granule - preSkip) * 1000 / sampleRate else null
        val kbps = durationMs?.takeIf { it > 0 }?.let { (src.length * 8 / it).toInt() }
        b.audio = AudioProperties(format, durationMs, sampleRate, null, channels, kbps)
    }

    /** Reassembles the first [count] packets of the first logical stream. */
    private fun firstPackets(src: RandomAccessSource, count: Int): List<ByteArray> {
        val packets = mutableListOf<ByteArray>()
        val current = ByteArrayOutputStream()
        var pos = 0L
        var pages = 0
        while (packets.size < count && pos + 27 <= src.length && pages++ < 64) {
            val h = src.readFully(pos, 27)
            if (!h.startsWithAscii("OggS")) break
            val segCount = h.u8(26)
            val table = src.readFully(pos + 27, segCount)
            var dataPos = pos + 27 + segCount
            for (i in 0 until segCount) {
                val len = table.u8(i)
                if (current.size() + len > 16 * 1024 * 1024) return packets
                current.write(src.readFully(dataPos, len))
                dataPos += len
                if (len < 255) {
                    packets += current.toByteArray()
                    current.reset()
                    if (packets.size >= count) break
                }
            }
            pos = dataPos
        }
        return packets
    }

    private fun lastGranule(src: RandomAccessSource): Long? {
        val tailSize = minOf(src.length, 65_536L).toInt()
        val tail = src.readUpTo(src.length - tailSize, tailSize)
        var i = tail.size - 27
        while (i >= 0) {
            if (tail.startsWithAscii("OggS", i)) {
                var g = 0L
                for (k in 7 downTo 0) g = (g shl 8) or tail.u8(i + 6 + k).toLong()
                return g.takeIf { it > 0 }
            }
            i--
        }
        return null
    }
}

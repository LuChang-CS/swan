package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readFully
import com.luchangcs.swan.core.metadata.io.u16be
import com.luchangcs.swan.core.metadata.io.u16le
import com.luchangcs.swan.core.metadata.io.u32be
import com.luchangcs.swan.core.metadata.io.u32le
import com.luchangcs.swan.core.metadata.text.TextDecoding
import kotlin.math.pow

/** WAV (RIFF, little endian) and AIFF (big endian) containers. */
internal object RiffReader {
    private val INFO_KEYS = mapOf(
        "INAM" to "TITLE", "IART" to "ARTIST", "IPRD" to "ALBUM", "ICRD" to "DATE", "IGNR" to "GENRE",
        "ITRK" to "TRACKNUMBER", "IPRT" to "TRACKNUMBER", "ICMT" to "COMMENT", "ICMP" to "COMPOSER",
    )

    fun readWav(src: RandomAccessSource, b: MetadataBuilder, pics: Boolean) {
        var pos = 12L
        var channels: Int? = null
        var sampleRate: Int? = null
        var bits: Int? = null
        var byteRate = 0L
        var dataSize = 0L
        val info = MetadataBuilder()
        while (pos + 8 <= src.length) {
            val h = src.readFully(pos, 8)
            val id = String(h, 0, 4, Charsets.ISO_8859_1)
            val size = h.u32le(4)
            val body = pos + 8
            when (id) {
                "fmt " -> {
                    val f = src.readFully(body, minOf(size, 16L).toInt())
                    if (f.size >= 16) {
                        channels = f.u16le(2)
                        sampleRate = f.u32le(4).toInt()
                        byteRate = f.u32le(8)
                        bits = f.u16le(14)
                    }
                }
                "data" -> dataSize = minOf(size, src.length - body)
                "id3 ", "ID3 " -> Id3Reader.readV2(src, body, b, pics)
                "LIST" -> if (size >= 4 && String(src.readFully(body, 4), Charsets.ISO_8859_1) == "INFO") {
                    infoList(src.readFully(body + 4, (size - 4).coerceAtMost(1L shl 20).toInt()), info)
                }
            }
            if (size < 0 || id == "data" && size == 0xFFFFFFFFL) break
            pos = body + size + (size and 1)
        }
        // ID3 chunk wins; RIFF INFO only fills gaps.
        val infoMeta = info.build()
        if (!b.has("TITLE")) b.add("TITLE", infoMeta.title)
        if (!b.has("ARTIST")) b.addAll("ARTIST", infoMeta.artists)
        if (!b.has("ALBUM")) b.add("ALBUM", infoMeta.album)
        if (!b.has("DATE")) b.add("DATE", infoMeta.date)
        if (!b.has("GENRE")) b.addAll("GENRE", infoMeta.genres)
        if (!b.has("TRACKNUMBER")) infoMeta.trackNumber?.let { b.add("TRACKNUMBER", it.toString()) }
        val durationMs = if (byteRate > 0) dataSize * 1000 / byteRate else null
        b.audio = AudioProperties(AudioFormat.WAV, durationMs, sampleRate, bits, channels, (byteRate * 8 / 1000).toInt().takeIf { it > 0 })
    }

    private fun infoList(d: ByteArray, b: MetadataBuilder) {
        var p = 0
        while (p + 8 <= d.size) {
            val id = String(d, p, 4, Charsets.ISO_8859_1)
            val size = d.u32le(p + 4).toInt()
            if (size < 0 || p + 8 + size > d.size) break
            var end = p + 8 + size
            while (end > p + 8 && d[end - 1] == 0.toByte()) end--
            INFO_KEYS[id]?.let { b.add(it, TextDecoding.decodeLegacy(d, p + 8, end - p - 8)) }
            p += 8 + size + (size and 1)
        }
    }

    fun readAiff(src: RandomAccessSource, b: MetadataBuilder, pics: Boolean) {
        var pos = 12L
        var channels: Int? = null
        var frames = 0L
        var bits: Int? = null
        var rate: Double? = null
        while (pos + 8 <= src.length) {
            val h = src.readFully(pos, 8)
            val id = String(h, 0, 4, Charsets.ISO_8859_1)
            val size = h.u32be(4)
            val body = pos + 8
            when (id) {
                "COMM" -> {
                    val c = src.readFully(body, minOf(size, 18L).toInt())
                    if (c.size >= 18) {
                        channels = c.u16be(0)
                        frames = c.u32be(2)
                        bits = c.u16be(6)
                        rate = extended80(c, 8)
                    }
                }
                "ID3 ", "id3 " -> Id3Reader.readV2(src, body, b, pics)
                "NAME" -> if (!b.has("TITLE")) b.add("TITLE", TextDecoding.decodeLegacy(src.readFully(body, size.toInt())))
                "AUTH" -> if (!b.has("ARTIST")) b.add("ARTIST", TextDecoding.decodeLegacy(src.readFully(body, size.toInt())))
            }
            pos = body + size + (size and 1)
        }
        val sr = rate?.toInt()
        val durationMs = if (sr != null && sr > 0) frames * 1000 / sr else null
        val kbps = if (sr != null && bits != null && channels != null) sr * bits * channels / 1000 else null
        b.audio = AudioProperties(AudioFormat.AIFF, durationMs, sr, bits, channels, kbps)
    }

    /** IEEE 754 80-bit extended precision (AIFF sample rate). */
    private fun extended80(b: ByteArray, i: Int): Double {
        val exponent = ((b[i].toInt() and 0x7F) shl 8) or (b[i + 1].toInt() and 0xFF)
        var mantissa = 0.0
        for (k in 0 until 8) mantissa = mantissa * 256 + (b[i + 2 + k].toInt() and 0xFF)
        return mantissa * 2.0.pow(exponent - 16383 - 63)
    }
}

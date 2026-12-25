package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readFully
import com.luchangcs.swan.core.metadata.io.u16be
import com.luchangcs.swan.core.metadata.io.u32be
import com.luchangcs.swan.core.metadata.io.u64be
import com.luchangcs.swan.core.metadata.io.u8

/** MPEG-4 audio (M4A / ALAC / AAC): iTunes-style `ilst` metadata and stream properties. */
internal object Mp4Reader {
    private val CONTAINERS = setOf("moov", "trak", "mdia", "minf", "stbl", "udta", "ilst", "edts")

    private class State {
        var timescale = 0L
        var duration = 0L
        var codec: String? = null
        var channels: Int? = null
        var sampleRate: Int? = null
        var bitDepth: Int? = null
        var mdatSize = 0L
    }

    fun read(source: RandomAccessSource, builder: MetadataBuilder, readPictures: Boolean) {
        val state = State()
        walk(source, 0, source.length, builder, readPictures, state, depth = 0)
        val durationMs = if (state.timescale > 0) state.duration * 1000 / state.timescale else null
        val format = when (state.codec) {
            "alac" -> AudioFormat.ALAC
            "mp4a" -> AudioFormat.AAC
            "fLaC" -> AudioFormat.FLAC
            "Opus" -> AudioFormat.OPUS
            else -> AudioFormat.MP4
        }
        builder.audio = AudioProperties(
            format = format,
            durationMs = durationMs,
            sampleRate = state.sampleRate,
            bitDepth = state.bitDepth.takeIf { format == AudioFormat.ALAC || format == AudioFormat.FLAC },
            channels = state.channels,
            bitrate = durationMs?.takeIf { it > 0 }?.let { (state.mdatSize * 8 / it).toInt() },
        )
    }

    private fun walk(src: RandomAccessSource, start: Long, end: Long, b: MetadataBuilder, pics: Boolean, st: State, depth: Int) {
        var pos = start
        while (pos + 8 <= end && depth < 12) {
            val h = src.readFully(pos, 8)
            var size = h.u32be(0)
            val type = String(h, 4, 4, Charsets.ISO_8859_1)
            var headerLen = 8
            if (size == 1L) {
                size = src.readFully(pos + 8, 8).u64be(0)
                headerLen = 16
            } else if (size == 0L) {
                size = end - pos
            }
            if (size < headerLen || pos + size > end) break
            val bodyStart = pos + headerLen
            val bodyEnd = pos + size
            when {
                type == "mdat" -> st.mdatSize += size - headerLen
                type == "meta" -> walk(src, bodyStart + 4, bodyEnd, b, pics, st, depth + 1)
                type in CONTAINERS -> walk(src, bodyStart, bodyEnd, b, pics, st, depth + 1)
                type == "mvhd" -> mvhd(src.readFully(bodyStart, minOf(32L, bodyEnd - bodyStart).toInt()), st)
                type == "stsd" -> stsd(src.readFully(bodyStart, minOf(128L, bodyEnd - bodyStart).toInt()), st)
                depth >= 1 && isIlstItem(type) -> item(type, src, bodyStart, bodyEnd, b, pics)
            }
            pos = bodyEnd
        }
    }

    private fun isIlstItem(type: String) = type[0] == '\u00A9' || type == "----" || type in ITEM_KEYS || type in SPECIAL

    private val ITEM_KEYS = mapOf(
        "\u00A9nam" to "TITLE", "\u00A9ART" to "ARTIST", "aART" to "ALBUMARTIST", "\u00A9alb" to "ALBUM",
        "\u00A9gen" to "GENRE", "\u00A9wrt" to "COMPOSER", "\u00A9day" to "DATE", "sonm" to "TITLESORT",
        "soar" to "ARTISTSORT", "soal" to "ALBUMSORT", "soaa" to "ALBUMARTISTSORT", "\u00A9cmt" to "COMMENT",
        "\u00A9lyr" to "LYRICS", "\u00A9too" to "ENCODER",
    )
    private val SPECIAL = setOf("trkn", "disk", "gnre", "cpil", "tmpo", "covr")

    private fun item(type: String, src: RandomAccessSource, start: Long, end: Long, b: MetadataBuilder, pics: Boolean) {
        if (type == "covr" && !pics) {
            b.hasPicture = true
            return
        }
        val body = src.readFully(start, (end - start).coerceAtMost(64L * 1024 * 1024).toInt())
        var p = 0
        var freeName: String? = null
        while (p + 8 <= body.size) {
            val size = body.u32be(p).toInt()
            val t = String(body, p + 4, 4, Charsets.ISO_8859_1)
            if (size < 8 || p + size > body.size) break
            when (t) {
                "name" -> freeName = String(body, p + 12, size - 12, Charsets.UTF_8)
                "data" -> {
                    val dataType = body.u32be(p + 8).toInt() and 0xFFFFFF
                    val v = body.copyOfRange(p + 16, p + size)
                    value(type, freeName, dataType, v, b)
                }
            }
            p += size
        }
    }

    private fun value(type: String, freeName: String?, dataType: Int, v: ByteArray, b: MetadataBuilder) {
        when (type) {
            "trkn", "disk" -> if (v.size >= 6) {
                val n = v.u16be(2)
                val total = v.u16be(4)
                val key = if (type == "trkn") "TRACKNUMBER" else "DISCNUMBER"
                b.add(key, if (total > 0) "$n/$total" else "$n")
            }
            "gnre" -> if (v.size >= 2) Id3Reader.GENRES.getOrNull(v.u16be(0) - 1)?.let { b.add("GENRE", it) }
            "cpil" -> if (v.isNotEmpty()) b.add("COMPILATION", v.u8(0).toString())
            "tmpo" -> if (v.size >= 2) b.add("BPM", v.u16be(0).toString())
            "covr" -> {
                b.hasPicture = true
                val mime = when (dataType) {
                    14 -> "image/png"
                    27 -> "image/bmp"
                    else -> "image/jpeg"
                }
                b.pictures += EmbeddedPicture(mime, 3, "", v)
            }
            "----" -> freeName?.let { b.add(it, String(v, Charsets.UTF_8)) }
            else -> ITEM_KEYS[type]?.let { b.add(it, String(v, Charsets.UTF_8)) }
        }
    }

    private fun mvhd(d: ByteArray, st: State) {
        if (d.size < 20) return
        if (d.u8(0) == 1) {
            if (d.size < 32) return
            st.timescale = d.u32be(20)
            st.duration = d.u64be(24)
        } else {
            st.timescale = d.u32be(12)
            st.duration = d.u32be(16)
        }
    }

    private fun stsd(d: ByteArray, st: State) {
        // version/flags(4) count(4) | entry: size(4) type(4) reserved(6) ref(2) version(2) rev(2) vendor(4)
        // channels(2) sampleSize(2) compression(2) packet(2) sampleRate(4, 16.16)
        if (d.size < 8 + 36) return
        val e = 8
        st.codec = String(d, e + 4, 4, Charsets.ISO_8859_1)
        st.channels = d.u16be(e + 24)
        st.bitDepth = d.u16be(e + 26)
        st.sampleRate = (d.u32be(e + 32) shr 16).toInt().takeIf { it > 0 }
    }
}

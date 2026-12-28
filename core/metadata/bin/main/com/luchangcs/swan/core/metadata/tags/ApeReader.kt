package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readFully
import com.luchangcs.swan.core.metadata.io.readUpTo
import com.luchangcs.swan.core.metadata.io.startsWithAscii
import com.luchangcs.swan.core.metadata.io.u16le
import com.luchangcs.swan.core.metadata.io.u32le

/** APEv1/v2 tags (end of APE, WavPack, MPC and some MP3 files) and Monkey's Audio stream properties. */
internal object ApeReader {
    private val KEYS = mapOf(
        "TITLE" to "TITLE", "ARTIST" to "ARTIST", "ALBUM ARTIST" to "ALBUMARTIST", "ALBUMARTIST" to "ALBUMARTIST",
        "ALBUM" to "ALBUM", "GENRE" to "GENRE", "COMPOSER" to "COMPOSER", "YEAR" to "DATE", "TRACK" to "TRACKNUMBER",
        "DISC" to "DISCNUMBER", "COMMENT" to "COMMENT", "LYRICS" to "LYRICS", "TITLESORT" to "TITLESORT",
        "ARTISTSORT" to "ARTISTSORT", "ALBUMSORT" to "ALBUMSORT", "LYRICIST" to "LYRICIST", "CUESHEET" to "CUESHEET",
    )

    /** Reads an APE tag that ends at [end] (before an optional ID3v1 tag); returns true if one was found. */
    fun readTag(src: RandomAccessSource, end: Long, b: MetadataBuilder, pics: Boolean): Boolean {
        if (end < 32) return false
        val footer = src.readFully(end - 32, 32)
        if (!footer.startsWithAscii("APETAGEX")) return false
        val tagSize = footer.u32le(12) // items + footer
        val count = footer.u32le(16).toInt()
        if (tagSize < 32 || tagSize > end) return false
        val items = src.readFully(end - tagSize, (tagSize - 32).toInt())
        var p = 0
        repeat(count.coerceAtMost(4096)) {
            if (p + 8 > items.size) return@repeat
            val size = items.u32le(p).toInt()
            val flags = items.u32le(p + 4).toInt()
            var k = p + 8
            while (k < items.size && items[k] != 0.toByte()) k++
            val key = String(items, p + 8, k - p - 8, Charsets.ISO_8859_1)
            val vStart = k + 1
            if (size < 0 || vStart + size > items.size) return true
            val binary = (flags shr 1) and 0x03 == 1
            if (binary) {
                if (key.startsWith("Cover Art", ignoreCase = true)) {
                    b.hasPicture = true
                    if (pics) {
                        var z = vStart
                        while (z < vStart + size && items[z] != 0.toByte()) z++
                        val name = String(items, vStart, z - vStart, Charsets.UTF_8).lowercase()
                        val mime = if (name.endsWith(".png")) "image/png" else "image/jpeg"
                        b.pictures += EmbeddedPicture(mime, if (key.contains("Front", true)) 3 else 0, name, items.copyOfRange(z + 1, vStart + size))
                    }
                }
            } else {
                val value = String(items, vStart, size, Charsets.UTF_8)
                val mapped = KEYS[key.uppercase()] ?: key
                value.split('\u0000').forEach { b.add(mapped, it) }
            }
            p = vStart + size
        }
        return true
    }

    /** Monkey's Audio header (version ≥ 3.98). */
    fun monkeysAudio(src: RandomAccessSource, start: Long): AudioProperties? {
        val d = src.readUpTo(start, 128)
        if (!d.startsWithAscii("MAC ") || d.size < 76) return null
        val version = d.u16le(4)
        if (version < 3980) return AudioProperties(AudioFormat.APE)
        val descriptorBytes = d.u32le(8).toInt()
        val h = descriptorBytes
        if (h + 24 > d.size) return AudioProperties(AudioFormat.APE)
        val blocksPerFrame = d.u32le(h + 4)
        val finalFrameBlocks = d.u32le(h + 8)
        val totalFrames = d.u32le(h + 12)
        val bits = d.u16le(h + 16)
        val channels = d.u16le(h + 18)
        val sampleRate = d.u32le(h + 20).toInt()
        val samples = if (totalFrames > 0) (totalFrames - 1) * blocksPerFrame + finalFrameBlocks else 0
        val durationMs = if (sampleRate > 0) samples * 1000 / sampleRate else null
        val kbps = durationMs?.takeIf { it > 0 }?.let { (src.length * 8 / it).toInt() }
        return AudioProperties(AudioFormat.APE, durationMs, sampleRate, bits, channels, kbps)
    }
}

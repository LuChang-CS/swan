package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.u32be
import com.luchangcs.swan.core.metadata.io.u32le
import java.util.Base64

/** Vorbis comment block shared by FLAC, Ogg Vorbis and Opus. */
internal object VorbisComments {
    /** Parses a comment block starting at [offset] (vendor length first). */
    fun parse(data: ByteArray, offset: Int, builder: MetadataBuilder, readPictures: Boolean) {
        var p = offset
        fun u32(): Long = data.u32le(p).also { p += 4 }
        if (p + 4 > data.size) return
        val vendorLen = u32().toInt()
        p += vendorLen
        if (p + 4 > data.size) return
        val count = u32()
        repeat(count.coerceAtMost(10_000).toInt()) {
            if (p + 4 > data.size) return
            val len = u32().toInt()
            if (len < 0 || p + len > data.size) return
            val entry = String(data, p, len, Charsets.UTF_8)
            p += len
            val eq = entry.indexOf('=')
            if (eq <= 0) return@repeat
            val key = entry.substring(0, eq)
            val value = entry.substring(eq + 1)
            if (key.equals("METADATA_BLOCK_PICTURE", ignoreCase = true)) {
                builder.hasPicture = true
                if (readPictures) {
                    runCatching { Base64.getDecoder().decode(value.trim()) }.getOrNull()
                        ?.let { parsePictureBlock(it, 0) }
                        ?.let { builder.pictures += it }
                }
            } else {
                builder.add(key, value)
            }
        }
    }

    /** FLAC PICTURE block layout (also used base64-encoded in Ogg). */
    fun parsePictureBlock(data: ByteArray, offset: Int): EmbeddedPicture? {
        var p = offset
        fun u32(): Int = data.u32be(p).toInt().also { p += 4 }
        return runCatching {
            val type = u32()
            val mimeLen = u32()
            val mime = String(data, p, mimeLen, Charsets.US_ASCII); p += mimeLen
            val descLen = u32()
            val desc = String(data, p, descLen, Charsets.UTF_8); p += descLen
            p += 16 // width, height, depth, colors
            val len = u32()
            EmbeddedPicture(mime.ifBlank { "image/*" }, type, desc, data.copyOfRange(p, p + len))
        }.getOrNull()
    }
}

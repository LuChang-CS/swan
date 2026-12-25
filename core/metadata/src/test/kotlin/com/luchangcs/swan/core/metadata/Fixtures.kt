package com.luchangcs.swan.core.metadata

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Builds tiny but structurally valid audio files in memory for tag reader tests. */
object Fixtures {
    fun be32(v: Long) = ByteBuffer.allocate(4).putInt(v.toInt()).array()
    fun le32(v: Long) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v.toInt()).array()
    fun le16(v: Int) = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array()
    fun be16(v: Int) = ByteBuffer.allocate(2).putShort(v.toShort()).array()
    fun bytes(vararg parts: ByteArray): ByteArray = ByteArrayOutputStream().apply { parts.forEach { write(it) } }.toByteArray()
    fun ascii(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    // ---------- FLAC ----------
    fun flac(comments: List<String>, sampleRate: Int = 44100, bits: Int = 16, channels: Int = 2, seconds: Int = 180, picture: ByteArray? = null): ByteArray {
        val total = sampleRate.toLong() * seconds
        val packed = (sampleRate.toLong() shl 44) or ((channels - 1).toLong() shl 41) or ((bits - 1).toLong() shl 36) or total
        val streamInfo = bytes(be16(4096), be16(4096), ByteArray(3), ByteArray(3), ByteBuffer.allocate(8).putLong(packed).array(), ByteArray(16))
        val vendor = ascii("test")
        val vc = bytes(le32(vendor.size.toLong()), vendor, le32(comments.size.toLong()), *comments.map { val b = it.toByteArray(); bytes(le32(b.size.toLong()), b) }.toTypedArray())
        fun block(type: Int, last: Boolean, body: ByteArray) = bytes(byteArrayOf(((if (last) 0x80 else 0) or type).toByte()), ByteBuffer.allocate(4).putInt(body.size).array().copyOfRange(1, 4), body)
        val pic = picture?.let {
            val mime = ascii("image/jpeg")
            bytes(be32(3), be32(mime.size.toLong()), mime, be32(0), ByteArray(16), be32(it.size.toLong()), it)
        }
        return bytes(
            ascii("fLaC"),
            block(0, false, streamInfo),
            block(4, pic == null, vc),
            *(if (pic != null) arrayOf(block(6, true, pic)) else emptyArray()),
            ByteArray(1000),
        )
    }

    // ---------- ID3v2 ----------
    fun synchsafe(n: Int) = byteArrayOf(((n shr 21) and 0x7F).toByte(), ((n shr 14) and 0x7F).toByte(), ((n shr 7) and 0x7F).toByte(), (n and 0x7F).toByte())

    fun id3Frame(major: Int, id: String, body: ByteArray): ByteArray =
        bytes(ascii(id), if (major == 4) synchsafe(body.size) else be32(body.size.toLong()), byteArrayOf(0, 0), body)

    fun textFrame(major: Int, id: String, encoding: Int, vararg values: String): ByteArray {
        val cs = when (encoding) { 1 -> Charsets.UTF_16; 3 -> Charsets.UTF_8; 0 -> Charsets.ISO_8859_1; else -> Charsets.UTF_16BE }
        val sep = if (encoding == 1 || encoding == 2) byteArrayOf(0, 0) else byteArrayOf(0)
        val joined = values.map { it.toByteArray(cs) }.reduceIndexed { i, acc, b -> if (i == 0) b else bytes(acc, sep, b) }
        return id3Frame(major, id, bytes(byteArrayOf(encoding.toByte()), joined))
    }

    fun rawTextFrame(major: Int, id: String, encoding: Int, raw: ByteArray) = id3Frame(major, id, bytes(byteArrayOf(encoding.toByte()), raw))

    fun id3(major: Int, vararg frames: ByteArray): ByteArray {
        val body = bytes(*frames, ByteArray(64))
        return bytes(ascii("ID3"), byteArrayOf(major.toByte(), 0, 0), synchsafe(body.size), body)
    }

    /** MPEG-1 Layer III 128 kbps 44.1 kHz stereo frames with a Xing header declaring [frames] frames. */
    fun mp3Frames(frames: Int, withXing: Boolean = true): ByteArray {
        val frameSize = 144 * 128_000 / 44100 // 417
        val header = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
        val out = ByteArrayOutputStream()
        repeat(if (withXing) 4 else frames) { k ->
            val f = ByteArray(frameSize)
            header.copyInto(f)
            if (k == 0 && withXing) {
                ascii("Xing").copyInto(f, 4 + 32)
                be32(1).copyInto(f, 4 + 32 + 4)
                be32(frames.toLong()).copyInto(f, 4 + 32 + 8)
            }
            out.write(f)
        }
        return out.toByteArray()
    }

    // ---------- MP4 ----------
    fun atom(type: String, vararg children: ByteArray): ByteArray {
        val body = bytes(*children)
        return bytes(be32((body.size + 8).toLong()), type.toByteArray(Charsets.ISO_8859_1), body)
    }

    fun ilstText(type: String, value: String) = atom(type, atom("data", be32(1), be32(0), value.toByteArray()))

    fun m4a(title: String, artist: String, track: Int, total: Int, timescale: Long = 44100, duration: Long = 44100L * 200): ByteArray {
        val mvhd = atom("mvhd", ByteArray(4), ByteArray(8), be32(timescale), be32(duration), ByteArray(80))
        val entry = bytes(be32(36), ascii("alac"), ByteArray(6), be16(1), ByteArray(8), be16(2), be16(24), ByteArray(4), be32(48000L shl 16))
        val stsd = atom("stsd", ByteArray(4), be32(1), entry)
        val trak = atom("trak", atom("mdia", atom("minf", atom("stbl", stsd))))
        val trkn = atom("trkn", atom("data", be32(0), be32(0), be16(0), be16(track), be16(total), be16(0)))
        val ilst = atom("ilst", ilstText("\u00A9nam", title), ilstText("\u00A9ART", artist), trkn,
            atom("----", atom("mean", ByteArray(4), ascii("com.apple.iTunes")), atom("name", ByteArray(4), ascii("ARTISTS")), atom("data", be32(1), be32(0), "A".toByteArray())))
        val meta = atom("meta", ByteArray(4), atom("hdlr", ByteArray(25)), ilst)
        val moov = atom("moov", mvhd, trak, atom("udta", meta))
        return bytes(atom("ftyp", ascii("M4A "), be32(0)), moov, atom("mdat", ByteArray(5000)))
    }

    // ---------- WAV ----------
    fun wav(infoTitleGbk: String, seconds: Int = 2): ByteArray {
        val fmt = bytes(ascii("fmt "), le32(16), le16(1), le16(2), le32(44100), le32(44100L * 4), le16(4), le16(16))
        val title = infoTitleGbk.toByteArray(charset("GB18030")) + 0
        val inam = bytes(ascii("INAM"), le32(title.size.toLong()), title, if (title.size % 2 == 1) ByteArray(1) else ByteArray(0))
        val list = bytes(ascii("LIST"), le32((4 + inam.size).toLong()), ascii("INFO"), inam)
        val dataLen = 44100 * 4 * seconds
        val data = bytes(ascii("data"), le32(dataLen.toLong()), ByteArray(dataLen))
        val body = bytes(ascii("WAVE"), fmt, list, data)
        return bytes(ascii("RIFF"), le32(body.size.toLong()), body)
    }
}

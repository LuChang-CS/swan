package com.luchangcs.swan.core.metadata.tags

import com.luchangcs.swan.core.metadata.io.RandomAccessSource
import com.luchangcs.swan.core.metadata.io.readUpTo
import com.luchangcs.swan.core.metadata.io.startsWithAscii
import com.luchangcs.swan.core.metadata.io.u32be
import com.luchangcs.swan.core.metadata.io.u8

/** MPEG-1/2/2.5 Layer III stream properties (CBR, or VBR via Xing/Info/VBRI headers). */
internal object MpegAudio {
    private val BITRATES_V1_L3 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)
    private val BITRATES_V2_L3 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)
    private val BITRATES_V1_L2 = intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384, 0)
    private val SAMPLE_RATES = arrayOf(intArrayOf(11025, 12000, 8000), intArrayOf(0, 0, 0), intArrayOf(22050, 24000, 16000), intArrayOf(44100, 48000, 32000))

    private data class Frame(val version: Int, val layer: Int, val bitrate: Int, val sampleRate: Int, val channels: Int, val samplesPerFrame: Int, val size: Int)

    private fun header(b: ByteArray, i: Int): Frame? {
        if (i + 4 > b.size) return null
        if (b.u8(i) != 0xFF || b.u8(i + 1) and 0xE0 != 0xE0) return null
        val version = (b.u8(i + 1) shr 3) and 0x03 // 0=2.5, 2=2, 3=1
        val layerBits = (b.u8(i + 1) shr 1) and 0x03 // 1=III, 2=II, 3=I
        val brIndex = b.u8(i + 2) shr 4
        val srIndex = (b.u8(i + 2) shr 2) and 0x03
        if (version == 1 || layerBits == 0 || brIndex == 0 || brIndex == 15 || srIndex == 3) return null
        val layer = 4 - layerBits
        val bitrate = when {
            version == 3 && layer == 3 -> BITRATES_V1_L3[brIndex]
            version == 3 && layer == 2 -> BITRATES_V1_L2[brIndex]
            else -> BITRATES_V2_L3[brIndex]
        }
        val sampleRate = SAMPLE_RATES[version][srIndex]
        val padding = (b.u8(i + 2) shr 1) and 0x01
        val channels = if ((b.u8(i + 3) shr 6) == 3) 1 else 2
        val spf = when {
            layer == 1 -> 384
            layer == 3 && version != 3 -> 576
            else -> 1152
        }
        val size = if (layer == 1) (12 * bitrate * 1000 / sampleRate + padding) * 4 else spf / 8 * bitrate * 1000 / sampleRate + padding
        return Frame(version, layer, bitrate, sampleRate, channels, spf, size)
    }

    fun properties(source: RandomAccessSource, audioStart: Long, audioEnd: Long): AudioProperties? {
        val buf = source.readUpTo(audioStart, 64 * 1024)
        var i = 0
        var frame: Frame? = null
        // Require two consecutive valid headers to avoid false sync words.
        while (i < buf.size - 4) {
            val f = header(buf, i)
            if (f != null && f.size > 0 && (i + f.size >= buf.size - 4 || header(buf, i + f.size) != null)) { frame = f; break }
            i++
        }
        frame ?: return null
        val side = when {
            frame.version == 3 -> if (frame.channels == 1) 17 else 32
            else -> if (frame.channels == 1) 9 else 17
        }
        val x = i + 4 + side
        val audioBytes = (audioEnd - audioStart - i).coerceAtLeast(0)
        var frames: Long? = null
        // The header may sit right at the end of what was read (a truncated file): check before reading past it.
        if ((buf.startsWithAscii("Xing", x) || buf.startsWithAscii("Info", x)) && x + 12 <= buf.size) {
            val flags = buf.u32be(x + 4)
            if (flags and 0x1L != 0L) frames = buf.u32be(x + 8)
        } else if (buf.startsWithAscii("VBRI", i + 36) && i + 36 + 18 <= buf.size) {
            frames = buf.u32be(i + 36 + 14)
        }
        val durationMs = if (frames != null && frames > 0) {
            frames * frame.samplesPerFrame * 1000 / frame.sampleRate
        } else if (frame.bitrate > 0) {
            audioBytes * 8 / frame.bitrate
        } else null
        val kbps = if (frames != null && durationMs != null && durationMs > 0) (audioBytes * 8 / durationMs).toInt() else frame.bitrate
        return AudioProperties(AudioFormat.MP3, durationMs, frame.sampleRate, null, frame.channels, kbps)
    }
}

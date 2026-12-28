package com.luchangcs.swan.core.metadata.text

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Decoding for text whose encoding is not declared reliably: ID3 "ISO-8859-1" frames, ID3v1, RIFF INFO
 * chunks and `.lrc` files. Chinese files very often store GBK in these places, so a strict UTF-8 → GB18030 →
 * Big5 → ISO-8859-1 cascade is used.
 */
object TextDecoding {
    private val GB18030: Charset = Charset.forName("GB18030")
    private val BIG5: Charset? = runCatching { Charset.forName("Big5") }.getOrNull()
    private val SHIFT_JIS: Charset? = runCatching { Charset.forName("Shift_JIS") }.getOrNull()

    fun decodeLegacy(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size - offset): String {
        if (length <= 0) return ""
        if ((offset until offset + length).all { bytes[it] >= 0 }) return String(bytes, offset, length, Charsets.ISO_8859_1)
        strict(Charsets.UTF_8, bytes, offset, length)?.let { return it }
        strict(GB18030, bytes, offset, length)?.takeIf { looksLikeCjk(it) }?.let { return it }
        BIG5?.let { cs -> strict(cs, bytes, offset, length)?.takeIf { looksLikeCjk(it) }?.let { return it } }
        SHIFT_JIS?.let { cs -> strict(cs, bytes, offset, length)?.takeIf { looksLikeCjk(it) }?.let { return it } }
        return String(bytes, offset, length, Charsets.ISO_8859_1)
    }

    /** Decodes a whole text file (lyrics): BOM detection, then [decodeLegacy]. */
    fun decodeFile(bytes: ByteArray): String = when {
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
            String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> decodeLegacy(bytes)
    }

    /** Re-interprets a string that was decoded as ISO-8859-1 although it held legacy CJK bytes. */
    fun repairLatin1(text: String): String {
        if (text.none { it.code in 0x80..0xFF }) return text
        if (text.any { it.code > 0xFF }) return text
        return decodeLegacy(text.toByteArray(Charsets.ISO_8859_1))
    }

    private fun strict(charset: Charset, bytes: ByteArray, offset: Int, length: Int): String? = try {
        charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes, offset, length))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun looksLikeCjk(text: String): Boolean {
        var cjk = 0
        var weird = 0
        for (ch in text) {
            when (Character.UnicodeBlock.of(ch)) {
                Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS, Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION,
                Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS, Character.UnicodeBlock.HIRAGANA,
                Character.UnicodeBlock.KATAKANA, Character.UnicodeBlock.HANGUL_SYLLABLES,
                -> cjk++
                Character.UnicodeBlock.PRIVATE_USE_AREA, Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS -> weird++
                else -> {}
            }
        }
        return cjk > 0 && weird * 4 <= cjk
    }
}

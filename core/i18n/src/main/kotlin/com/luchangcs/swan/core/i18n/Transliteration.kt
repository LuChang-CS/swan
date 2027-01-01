package com.luchangcs.swan.core.i18n

import java.text.Normalizer

/**
 * Platform transliteration backend. On Android this is backed by `android.icu`; in JVM tests by ICU4J.
 * Implementations must be thread-safe.
 */
interface Transliteration {
    /** Toneless lowercase Mandarin pinyin for one Han code point (`ü` written as `v`), or null if unknown. */
    fun pinyinOf(codePoint: Int): String?

    /** Best-effort lowercase ASCII Latin transliteration of [text] in any script (kana, Hangul, Cyrillic, …). */
    fun toLatin(text: String): String

    /** Tone (1–4, 5 = neutral) of the reading [pinyinOf] gives for one Han code point; 0 when unknown. */
    fun toneOf(codePoint: Int): Int = 0

    companion object {
        /** Tone of a pinyin syllable written with tone marks (`fēng` → 1, `fèng` → 4, no mark → 5). */
        fun toneOfMarked(syllable: String): Int {
            val decomposed = Normalizer.normalize(syllable, Normalizer.Form.NFD)
            return when {
                '\u0304' in decomposed -> 1
                '\u0301' in decomposed -> 2
                '\u030C' in decomposed -> 3
                '\u0300' in decomposed -> 4
                decomposed.isBlank() -> 0
                else -> 5
            }
        }
    }
}

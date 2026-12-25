package com.luchangcs.swan.core.i18n

/**
 * Platform transliteration backend. On Android this is backed by `android.icu`; in JVM tests by ICU4J.
 * Implementations must be thread-safe.
 */
interface Transliteration {
    /** Toneless lowercase Mandarin pinyin for one Han code point (`ü` written as `v`), or null if unknown. */
    fun pinyinOf(codePoint: Int): String?

    /** Best-effort lowercase ASCII Latin transliteration of [text] in any script (kana, Hangul, Cyrillic, …). */
    fun toLatin(text: String): String
}

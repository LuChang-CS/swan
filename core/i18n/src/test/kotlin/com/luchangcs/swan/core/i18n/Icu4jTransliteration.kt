package com.luchangcs.swan.core.i18n

import com.ibm.icu.text.Transliterator
import java.text.Normalizer

/** Test double mirroring the Android implementation, backed by ICU4J instead of android.icu. */
object Icu4jTransliteration : Transliteration {
    private val hanLatin = Transliterator.getInstance("Han-Latin")
    private val anyLatin = Transliterator.getInstance("Any-Latin; Latin-ASCII; Lower")
    private val umlaut = Regex("[üǖǘǚǜ]")
    private val marks = Regex("\\p{Mn}+")

    override fun pinyinOf(codePoint: Int): String? {
        val raw = synchronized(hanLatin) { hanLatin.transliterate(String(Character.toChars(codePoint))) }
        val ascii = Normalizer.normalize(raw.lowercase().replace(umlaut, "v"), Normalizer.Form.NFD).replace(marks, "")
        return ascii.trim().takeIf { it.isNotEmpty() && it.all { c -> c in 'a'..'z' } }
    }

    override fun toLatin(text: String): String = synchronized(anyLatin) { anyLatin.transliterate(text) }

    override fun toneOf(codePoint: Int): Int =
        Transliteration.toneOfMarked(synchronized(hanLatin) { hanLatin.transliterate(String(Character.toChars(codePoint))) }.trim())
}

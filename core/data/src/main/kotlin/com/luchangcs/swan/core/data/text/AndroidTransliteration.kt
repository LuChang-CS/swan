package com.luchangcs.swan.core.data.text

import android.icu.text.Transliterator
import com.luchangcs.swan.core.i18n.Transliteration
import java.text.Normalizer

/** [Transliteration] backed by the platform ICU (`android.icu`, API 29+). */
class AndroidTransliteration : Transliteration {
    private val hanLatin: Transliterator = Transliterator.getInstance("Han-Latin")
    private val anyLatin: Transliterator = Transliterator.getInstance("Any-Latin; Latin-ASCII; Lower")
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

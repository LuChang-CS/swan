package com.luchangcs.swan.core.i18n

import java.text.Normalizer

/**
 * Finds the parts of a displayed text that a search query matched, to emphasize them in results.
 *
 * Mirrors [SearchMatcher]: the text as typed (`hun` in Five Hundred Miles), its full pinyin (`zhoujie` → 周杰),
 * or its initials (`zjl` → 周杰伦, `fhm` → Five Hundred Miles). Characters are read one by one, so a polyphonic
 * character read differently in a phrase may go unhighlighted; the result still shows, just without emphasis.
 */
class SearchHighlighter(private val pinyinOf: (Int) -> String?) {
    /** Character ranges (inclusive) of [text] to emphasize; empty when the match isn't visible in this text. */
    fun ranges(text: String, query: SearchMatcher.Query): List<IntRange> {
        if (query.isEmpty || text.isEmpty()) return emptyList()
        // Char-by-char lowercase keeps every offset valid for [text].
        val lower = String(CharArray(text.length) { text[it].lowercaseChar() })
        direct(lower, query.raw).takeIf { it.isNotEmpty() }?.let { return it }
        if (query.compact.any { it !in 'a'..'z' && it !in '0'..'9' }) return emptyList()
        val tokens = tokens(text)
        if (tokens.isEmpty()) return emptyList()
        return spelled(tokens, query.compact).ifEmpty { initials(tokens, query.compact) }
    }

    private fun direct(lower: String, needle: String): List<IntRange> {
        if (needle.isEmpty()) return emptyList()
        val out = mutableListOf<IntRange>()
        var from = 0
        while (true) {
            val at = lower.indexOf(needle, from)
            if (at < 0) break
            out += at until at + needle.length
            from = at + needle.length
        }
        return out
    }

    /** A romanized word: a Han character's syllable or a run of Latin letters and digits, at [start] in the text. */
    private class Token(val text: String, val start: Int, val end: Int, val han: Boolean)

    private fun tokens(text: String): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val size = Character.charCount(cp)
            val latin = fold(cp)
            when {
                Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN -> {
                    pinyinOf(cp)?.takeIf { it.isNotEmpty() }?.let { out += Token(it, i, i + size, han = true) }
                    i += size
                }
                latin != null -> {
                    // A Latin word: keep the offsets of each folded letter so a partial match ends inside the word.
                    val start = i
                    val sb = StringBuilder()
                    while (i < text.length) {
                        val c = text.codePointAt(i)
                        val f = fold(c) ?: break
                        sb.append(f)
                        i += Character.charCount(c)
                    }
                    if (sb.length == i - start) out += Token(sb.toString(), start, i, han = false)
                }
                else -> i += size
            }
        }
        return out
    }

    /** Lowercase ASCII letter or digit for [cp] (accents dropped), or null for anything else. */
    private fun fold(cp: Int): Char? {
        if (!Character.isLetterOrDigit(cp) || Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN) return null
        val base = Normalizer.normalize(String(Character.toChars(cp)), Normalizer.Form.NFD).firstOrNull()?.lowercaseChar() ?: return null
        return base.takeIf { it in 'a'..'z' || it in '0'..'9' }
    }

    /** Whole syllables / words in a row, the last one possibly only begun (`zhoujieL` → 周杰伦). */
    private fun spelled(tokens: List<Token>, q: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = 0
        while (start < tokens.size) {
            var pos = 0
            var t = start
            var end = -1
            while (t < tokens.size) {
                val word = tokens[t].text
                val rest = q.length - pos
                if (rest <= word.length && word.startsWith(q.substring(pos))) {
                    end = if (tokens[t].han || rest == word.length) tokens[t].end else tokens[t].start + rest
                    break
                }
                if (!q.startsWith(word, pos)) break
                pos += word.length
                t++
            }
            if (end > 0) {
                out += tokens[start].start until end
                start = t + 1
            } else {
                start++
            }
        }
        return out
    }

    /** First letters of consecutive syllables / words. */
    private fun initials(tokens: List<Token>, q: String): List<IntRange> {
        val firsts = String(CharArray(tokens.size) { tokens[it].text[0] })
        val out = mutableListOf<IntRange>()
        var from = 0
        while (true) {
            val at = firsts.indexOf(q, from)
            if (at < 0) break
            // Han characters light up whole; Latin words by their first letter (Five Hundred Miles for `fhm`).
            for (t in at until at + q.length) out += tokens[t].start until (if (tokens[t].han) tokens[t].end else tokens[t].start + 1)
            from = at + q.length
        }
        return out
    }
}

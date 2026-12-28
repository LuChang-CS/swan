package com.luchangcs.swan.core.i18n

import java.text.Normalizer

/**
 * Precomputed, locale-independent ordering data for one piece of text (a title, an artist name, …).
 *
 * @property key compare with plain binary (`BINARY` collation in SQLite) to get the user-facing order.
 * @property bucket the fast-scroller index label: `A`–`Z`, or [OTHER_BUCKET] for digits/symbols.
 * @property romanized space separated Latin tokens, e.g. `zhou jie lun` for 周杰伦.
 * @property initials first letter of each token, e.g. `zjl`.
 */
data class SortInfo(
    val key: String,
    val bucket: String,
    val romanized: String,
    val initials: String,
) {
    /** Text that [SearchMatcher] matches queries against: original, romanization (words kept apart) and initials. */
    fun searchText(original: String): String =
        "${original.lowercase()}\u0001$romanized\u0001$initials"

    companion object {
        const val OTHER_BUCKET = "#"
    }
}

data class SortOptions(
    /** Leading words to ignore, e.g. `The Beatles` sorts under B. Empty disables the feature. */
    val ignoredArticles: Set<String> = DEFAULT_ARTICLES,
    /** Treat runs of digits as numbers so that `Track 2` sorts before `Track 10`. */
    val naturalNumbers: Boolean = true,
) {
    companion object {
        val DEFAULT_ARTICLES = setOf("the", "a", "an")
    }
}

enum class TextKind {
    /** Song, album or playlist titles. */
    TITLE,

    /** Person or band names: the first Han character uses surname readings (曾 → zeng). */
    NAME,
}

/**
 * Builds [SortInfo]s so that lists can be ordered with a simple string comparison:
 *
 * - Han characters are converted to toneless pinyin (with phrase and surname corrections), other scripts
 *   are transliterated to Latin; Chinese and Latin text therefore interleave alphabetically (阿杜 next to Adele).
 * - Different characters with the same reading do not interleave: every 哀… title comes before every 爱… title
 *   (each syllable is followed by its character in the key), like a pinyin dictionary.
 * - Text whose first significant character is not a letter is grouped under `#` and sorted after `Z`.
 * - An explicit sort tag from the file (`TITLESORT`, `TSOP`, …) always wins.
 */
class SortKeyGenerator(
    private val transliteration: Transliteration,
    private val dictionary: PinyinDictionary = PinyinDictionary.bundled(),
    private val options: SortOptions = SortOptions(),
) {
    fun generate(text: String, kind: TextKind = TextKind.TITLE, sortTag: String? = null): SortInfo {
        // A kana / Hangul reading for a Chinese or Latin title (some taggers write Japanese readings for every song)
        // would file it under '#': such a tag is ignored and the title read as usual.
        val source = sortTag?.takeIf { it.isNotBlank() && !(firstScript(it) in FOREIGN_SOUND_SCRIPTS && firstScript(text) !in FOREIGN_SOUND_SCRIPTS) } ?: text
        val normalized = Normalizer.normalize(source, Normalizer.Form.NFKC).trim()
        val tokens = tokenize(stripArticle(normalized), kind)
        val romanized = tokens.joinToString(" ") { it.text }
        val initials = tokens.joinToString("") { it.text.take(1) }
        val first = romanized.firstOrNull()
        // Kana and Hangul at the start go to '#': their sound has to be known to look them up under a letter, which
        // is a lot to ask of most Chinese readers. (Kanji are read as Chinese characters, like other Han text.)
        val firstScript = firstScript(stripArticle(normalized))
        val isLetter = first != null && first in 'a'..'z' && firstScript !in FOREIGN_SOUND_SCRIPTS
        val bucket = if (isLetter) first.uppercaseChar().toString() else SortInfo.OTHER_BUCKET
        val body = tokens.joinToString(" ") { t ->
            val text = if (options.naturalNumbers) padNumbers(t.text) else t.text
            // Syllable, tone, character: 风 fēng before 凤 fèng, like a dictionary; one character's titles stay together.
            if (t.han != null) "$text${t.tone}$HAN_TIE${t.han}" else text
        }
        // '~' sorts after every lowercase letter, so the '#' group ends up last.
        val key = buildString {
            if (!isLetter) append('~')
            append(body)
            append('\u0001')
            append(text.lowercase())
        }
        return SortInfo(key = key, bucket = bucket, romanized = romanized, initials = initials)
    }

    /** Script of the first letter or digit of [text], or null when it has none. */
    private fun firstScript(text: String): Character.UnicodeScript? =
        text.codePoints().filter { Character.isLetterOrDigit(it) }.findFirst().let { if (it.isPresent) Character.UnicodeScript.of(it.asInt) else null }

    private fun stripArticle(text: String): String {
        if (options.ignoredArticles.isEmpty()) return text
        val space = text.indexOf(' ')
        if (space <= 0) return text
        val word = text.substring(0, space).lowercase()
        val rest = text.substring(space + 1).trimStart()
        return if (word in options.ignoredArticles && rest.isNotEmpty()) rest else text
    }

    /** One romanized word; [han] is the character a pinyin syllable was read from, [tone] its tone (0 = unknown). */
    private data class Token(val text: String, val han: String? = null, val tone: Int = 0)

    private fun tokenize(text: String, kind: TextKind): List<Token> {
        val tokens = mutableListOf<Token>()
        val latin = StringBuilder()
        val other = StringBuilder()
        var firstHan = kind == TextKind.NAME

        fun flushLatin() {
            if (latin.isNotEmpty()) {
                tokens += splitWords(foldLatin(latin.toString())).map(::Token)
                latin.clear()
            }
        }

        fun flushOther() {
            if (other.isNotEmpty()) {
                tokens += splitWords(transliteration.toLatin(other.toString())).map(::Token)
                other.clear()
            }
        }

        val cps = text.codePoints().toArray()
        var i = 0
        while (i < cps.size) {
            val cp = cps[i]
            when {
                isHan(cp) -> {
                    flushLatin()
                    flushOther()
                    val (syllables, consumed) = hanRun(cps, i, surname = firstHan)
                    tokens += if (syllables.size == consumed) {
                        syllables.mapIndexed { k, syllable ->
                            val c = cps[i + k]
                            // The platform's tone only fits when its reading is the one used (not a phrase correction).
                            val tone = if (transliteration.pinyinOf(c) == syllable) transliteration.toneOf(c) else 0
                            Token(syllable, String(Character.toChars(c)), tone)
                        }
                    } else {
                        syllables.map(::Token)
                    }
                    i += consumed
                    firstHan = false
                    continue
                }
                isLatinOrDigit(cp) || Character.isWhitespace(cp) || !Character.isLetter(cp) -> {
                    flushOther()
                    latin.appendCodePoint(cp)
                }
                else -> {
                    flushLatin()
                    other.appendCodePoint(cp)
                }
            }
            i++
        }
        flushLatin()
        flushOther()
        return tokens.filter { it.text.isNotEmpty() }
    }

    /** Converts the Han characters starting at [start], preferring the longest dictionary match. */
    private fun hanRun(cps: IntArray, start: Int, surname: Boolean): Pair<List<String>, Int> {
        if (surname) {
            for (len in minOf(dictionary.maxSurnameLength, cps.size - start) downTo 1) {
                val candidate = String(cps, start, len)
                if (!candidate.codePoints().allMatch(::isHan)) continue
                dictionary.surname(candidate)?.let { return it to len }
            }
        }
        for (len in minOf(dictionary.maxPhraseLength, cps.size - start) downTo 2) {
            val candidate = String(cps, start, len)
            if (!candidate.codePoints().allMatch(::isHan)) continue
            dictionary.phrase(candidate)?.let { return it to len }
        }
        val cp = cps[start]
        dictionary.char(String(cps, start, 1))?.let { return it to 1 }
        val pinyin = transliteration.pinyinOf(cp)?.takeIf { it.isNotBlank() }
            ?: transliteration.toLatin(String(Character.toChars(cp)))
        return listOf(pinyin) to 1
    }

    private fun padNumbers(token: String): String =
        NUMBER.replace(token) { m ->
            val digits = m.value.trimStart('0').ifEmpty { "0" }
            if (digits.length >= NUMBER_WIDTH) digits else "0".repeat(NUMBER_WIDTH - digits.length) + digits
        }

    private companion object {
        const val NUMBER_WIDTH = 10
        /** Below space and letters, so a syllable's character is compared before the next syllable. */
        const val HAN_TIE = '\u0002'
        val NUMBER = Regex("\\d+")
        val FOREIGN_SOUND_SCRIPTS = setOf(Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL)
        val NON_WORD = Regex("[^a-z0-9]+")
        val DIACRITICS = Regex("\\p{Mn}+")

        fun isHan(cp: Int): Boolean = Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN

        fun isLatinOrDigit(cp: Int): Boolean =
            Character.isDigit(cp) || Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN

        fun splitWords(text: String): List<String> =
            text.lowercase().split(NON_WORD).filter { it.isNotEmpty() }

        /** Folds accents and special Latin letters to ASCII: `Señorita` → `senorita`, `ß` → `ss`. */
        fun foldLatin(text: String): String {
            val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD).replace(DIACRITICS, "")
            return buildString(decomposed.length) {
                for (ch in decomposed) {
                    when (ch) {
                        'ß' -> append("ss")
                        'æ', 'Æ' -> append("ae")
                        'œ', 'Œ' -> append("oe")
                        'ø', 'Ø' -> append('o')
                        'đ', 'Đ' -> append('d')
                        'ł', 'Ł' -> append('l')
                        'þ', 'Þ' -> append("th")
                        else -> append(ch)
                    }
                }
            }
        }
    }
}

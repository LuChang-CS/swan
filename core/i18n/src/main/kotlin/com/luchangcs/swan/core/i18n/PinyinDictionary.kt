package com.luchangcs.swan.core.i18n

/**
 * Overrides for readings the generic per-character transliteration gets wrong:
 * multi-character phrases (`重庆 → chong qing`), surnames (`曾 → zeng`) and single characters whose
 * transliteration default is not the most common reading (`长 → chang`).
 *
 * Text format, one entry per line: `<hanzi> <syllable> <syllable> …`; `#` starts a comment.
 */
class PinyinDictionary(
    private val phrases: Map<String, List<String>>,
    private val surnames: Map<String, List<String>>,
    private val chars: Map<String, List<String>> = emptyMap(),
) {
    val maxPhraseLength: Int = phrases.keys.maxOfOrNull { it.codePointCount(0, it.length) } ?: 0
    val maxSurnameLength: Int = surnames.keys.maxOfOrNull { it.codePointCount(0, it.length) } ?: 0

    fun phrase(text: String): List<String>? = phrases[text]

    fun surname(text: String): List<String>? = surnames[text]

    fun char(text: String): List<String>? = chars[text]

    companion object {
        val EMPTY = PinyinDictionary(emptyMap(), emptyMap())

        fun parse(text: String): Map<String, List<String>> = buildMap {
            text.lineSequence()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .forEach { line ->
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 2) put(parts[0], parts.drop(1).map { it.lowercase() })
                }
        }

        /** Loads the dictionaries bundled with this module. */
        fun bundled(): PinyinDictionary {
            fun load(name: String): Map<String, List<String>> =
                PinyinDictionary::class.java.getResourceAsStream(name)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { parse(it.readText()) }
                    .orEmpty()
            return PinyinDictionary(load("pinyin-phrases.txt"), load("pinyin-surnames.txt"), load("pinyin-chars.txt"))
        }
    }
}

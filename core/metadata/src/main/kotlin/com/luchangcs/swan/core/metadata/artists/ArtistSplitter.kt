package com.luchangcs.swan.core.metadata.artists

/**
 * Splits artist tag values such as `周杰伦/费玉清` or `Taylor Swift feat. Ed Sheeran` into individual artists.
 *
 * @param separators symbols split anywhere (spaces around them are trimmed); words such as `feat.` split only as
 *   whole words. Matching is case-insensitive.
 * @param exceptions names that must never be split (`AC/DC`, `Simon & Garfunkel`, …).
 */
class ArtistSplitter(
    separators: Collection<String> = DEFAULT_SEPARATORS,
    exceptions: Collection<String> = DEFAULT_EXCEPTIONS,
) {
    private val symbolSeparators = separators.filter { s -> s.trim().none { it.isLetter() } }.map { it.trim() }.filter { it.isNotEmpty() }
    private val wordSeparators = separators.filter { s -> s.trim().any { it.isLetter() } }.map { it.trim() }
    private val exceptions = exceptions.filter { it.isNotBlank() }.sortedByDescending { it.length }

    private val splitRegex: Regex? = run {
        val parts = mutableListOf<String>()
        // Longest first so that "//" wins over "/".
        symbolSeparators.sortedByDescending { it.length }.forEach { parts += "\\s*" + Regex.escape(it) + "\\s*" }
        wordSeparators.sortedByDescending { it.length }.forEach { w ->
            val core = Regex.escape(w.trimEnd('.'))
            val dot = if (w.endsWith('.')) "\\.?" else ""
            parts += "(?:\\s+|\\s*[(\\[（【]\\s*)$core$dot(?=\\s|$)\\s*"
        }
        if (parts.isEmpty()) null else Regex(parts.joinToString("|"), RegexOption.IGNORE_CASE)
    }

    fun split(values: Collection<String>): List<String> = values.flatMap { split(it) }.distinctBy { it.lowercase() }

    fun split(value: String): List<String> {
        val text = value.trim()
        if (text.isEmpty()) return emptyList()
        // Protect exception names with placeholders.
        val protected = mutableListOf<String>()
        var work = text
        exceptions.forEach { ex ->
            val regex = Regex(Regex.escape(ex), RegexOption.IGNORE_CASE)
            work = regex.replace(work) { m ->
                protected += m.value
                "\u0000${protected.size - 1}\u0000"
            }
        }
        val pieces = splitRegex?.split(work) ?: listOf(work)
        return pieces
            .map { p -> PLACEHOLDER.replace(p) { protected[it.groupValues[1].toInt()] } }
            .map { it.trimUnbalancedBrackets() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    /** Featured artists mentioned in a title: `Song (feat. A & B)` → [A, B]. */
    fun featuredInTitle(title: String): List<String> {
        val m = FEAT_IN_TITLE.find(title) ?: return emptyList()
        return split(m.groupValues[1])
    }

    /**
     * Drops brackets left over from splitting ("A (feat. B)" → "A", "B)") but keeps balanced ones that belong to the
     * name ("Inside Llewyn Davis (Original Soundtrack)").
     */
    private fun String.trimUnbalancedBrackets(): String {
        var s = trim()
        fun opens() = s.count { it in OPENERS }
        fun closes() = s.count { it in CLOSERS }
        while (s.isNotEmpty() && s.last() in CLOSERS && closes() > opens()) s = s.dropLast(1).trim()
        while (s.isNotEmpty() && s.first() in OPENERS && opens() > closes()) s = s.drop(1).trim()
        return s
    }

    companion object {
        private const val OPENERS = "([（【"
        private const val CLOSERS = ")]）】"
        private val PLACEHOLDER = Regex("\u0000(\\d+)\u0000")
        private val FEAT_IN_TITLE = Regex("[(\\[（【]\\s*(?:feat\\.?|ft\\.?|featuring)\\s+([^)\\]）】]+)[)\\]）】]", RegexOption.IGNORE_CASE)

        val DEFAULT_SEPARATORS = listOf("/", "//", "\\", "\\\\", ";", "；", "、", "&", "feat.", "ft.", "featuring")

        /** Optional separators users can enable in settings. */
        val OPTIONAL_SEPARATORS = listOf(",", "，", "x", "×", "vs.", "with", "+", "|")

        val DEFAULT_EXCEPTIONS = listOf(
            "AC/DC", "Simon & Garfunkel", "Earth, Wind & Fire", "Hall & Oates", "Daryl Hall & John Oates",
            "Brooks & Dunn", "Mumford & Sons", "Florence + the Machine", "Crosby, Stills, Nash & Young",
            "Emerson, Lake & Palmer", "Peter, Paul and Mary", "Kool & the Gang", "Sly & the Family Stone",
            "Bob Marley & The Wailers", "Belle & Sebastian", "Iron & Wine", "Ike & Tina Turner",
            "Captain & Tennille", "Chase & Status", "Above & Beyond", "Marina & the Diamonds",
            "Echo & the Bunnymen", "Huey Lewis & The News", "Derek & The Dominos", "Hootie & the Blowfish",
            "Prince & The Revolution", "Bob Seger & The Silver Bullet Band", "Sam & Dave", "Tears for Fears",
        )
    }
}

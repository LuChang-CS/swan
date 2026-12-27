package com.luchangcs.swan.core.i18n

import java.text.Normalizer

/**
 * Matches user queries against [SortInfo.searchText], so `zjl`, `zhoujielun`, `zhou jie` and `周杰` all find 周杰伦.
 */
object SearchMatcher {
    /** Normalized forms of a query: as typed (lowercase) and with all whitespace removed. */
    data class Query(val raw: String, val compact: String) {
        val isEmpty: Boolean get() = compact.isEmpty()
    }

    fun prepare(query: String): Query {
        val raw = Normalizer.normalize(query, Normalizer.Form.NFKC).trim().lowercase()
        return Query(raw, raw.replace(WHITESPACE, ""))
    }

    fun matches(searchText: String, query: Query): Boolean {
        if (query.isEmpty) return true
        val parts = searchText.split('\u0001')
        val original = parts.getOrElse(0) { "" }
        if (original.contains(query.raw) || original.replace(WHITESPACE, "").contains(query.compact)) return true
        return spelled(parts.getOrElse(1) { "" }, query.compact) || parts.getOrElse(2) { "" }.contains(query.compact)
    }

    /**
     * Pinyin (or other romanization) typed from the start of a syllable on, across syllables: `qingchun` and `chun`
     * find 致青春, but `hun` doesn't (it is only the end of chun).
     */
    private fun spelled(romanized: String, q: String): Boolean {
        val compact = StringBuilder(romanized.length)
        val starts = ArrayList<Int>()
        for (word in romanized.split(' ')) {
            if (word.isEmpty()) continue
            starts += compact.length
            compact.append(word)
        }
        return starts.any { compact.startsWith(q, it) }
    }

    /** Ranking used by search results: exact prefix matches first, then initials, then anywhere. */
    fun score(searchText: String, query: Query): Int {
        val parts = searchText.split('\u0001')
        val original = parts.getOrElse(0) { "" }
        val compact = parts.getOrElse(1) { "" }.replace(" ", "")
        val initials = parts.getOrElse(2) { "" }
        return when {
            original == query.raw -> 0
            original.startsWith(query.raw) -> 1
            compact.startsWith(query.compact) -> 2
            initials.startsWith(query.compact) -> 3
            else -> 4
        }
    }

    private val WHITESPACE = Regex("\\s+")
}

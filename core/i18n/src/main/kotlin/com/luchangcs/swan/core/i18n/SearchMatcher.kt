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
        return parts.drop(1).any { it.contains(query.compact) }
    }

    /** Ranking used by search results: exact prefix matches first, then initials, then anywhere. */
    fun score(searchText: String, query: Query): Int {
        val parts = searchText.split('\u0001')
        val original = parts.getOrElse(0) { "" }
        val compact = parts.getOrElse(1) { "" }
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

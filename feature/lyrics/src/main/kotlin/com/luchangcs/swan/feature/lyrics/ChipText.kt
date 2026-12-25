package com.luchangcs.swan.feature.lyrics

import kotlin.math.ceil

/**
 * The Android 16 status bar chip hides its text entirely when it is wider than a small fixed width,
 * so a lyric line is shown as a sequence of short pieces that advance while the line plays.
 * Width is counted in half-width units: CJK / full-width characters are 2, everything else 1.
 */
object ChipText {
    const val DEFAULT_BUDGET = 8
    private const val MIN_PIECE_MS = 700L
    private const val MAX_PIECE_MS = 2_500L
    private val PUNCTUATION = Regex("[\\s,.!?;:，。、！？；：…·\"“”'‘’()（）\\[\\]【】《》〈〉「」『』~～—-]+")

    fun chunks(line: String, budget: Int = DEFAULT_BUDGET): List<String> {
        val phrases = line.split(PUNCTUATION).filter { it.isNotEmpty() }
        val units = phrases.flatMap { split(it, budget) }
        val out = mutableListOf<String>()
        for (u in units) {
            val last = out.lastOrNull()
            if (last != null && width(last) + 1 + width(u) <= budget) out[out.lastIndex] = "$last $u" else out += u
        }
        return out
    }

    /**
     * Index of the piece to show [positionMs] into a line starting at [startMs]. Each piece gets an equal share
     * of the line's duration within sane bounds; long lines (or lines without a known end) loop through the pieces.
     */
    fun indexAt(count: Int, startMs: Long, endMs: Long?, positionMs: Long): Int {
        if (count <= 1) return 0
        val share = if (endMs != null && endMs > startMs) (endMs - startMs) / count else MAX_PIECE_MS
        val per = share.coerceIn(MIN_PIECE_MS, MAX_PIECE_MS)
        val elapsed = (positionMs - startMs).coerceAtLeast(0)
        return ((elapsed / per) % count).toInt()
    }

    fun width(s: String): Int = s.codePointsList().sumOf { cpWidth(it) }

    /** Splits one phrase (no punctuation) into near-equal pieces that each fit [budget]. */
    private fun split(phrase: String, budget: Int): List<String> {
        val total = width(phrase)
        if (total <= budget) return listOf(phrase)
        val tokens = tokenize(phrase).flatMap { t -> if (t != " " && width(t) > budget) hardSplit(t, budget) else listOf(t) }
        var pieces = ceil(total / budget.toDouble()).toInt()
        var remaining = total
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var used = 0
        fun flush() {
            val s = current.toString().trim()
            if (s.isNotEmpty()) { out += s; pieces = (pieces - 1).coerceAtLeast(1) }
            current.clear()
            used = 0
        }
        for (t in tokens) {
            val w = width(t)
            remaining -= w
            if (t == " ") {
                if (used > 0) { current.append(' '); used++ }
                continue
            }
            val target = ceil((used + w + remaining) / pieces.toDouble()).toInt().coerceAtMost(budget)
            if (used > 0 && used + w > target && (used + w > budget || used + w - target >= target - used)) flush()
            current.append(t)
            used += w
        }
        flush()
        return out
    }

    private fun hardSplit(word: String, budget: Int): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var used = 0
        for (cp in word.codePointsList()) {
            val w = cpWidth(cp)
            if (used + w > budget) { out += sb.toString(); sb.clear(); used = 0 }
            sb.append(cp); used += w
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    private fun cpWidth(cp: String): Int = if (isWide(cp.codePointAt(0))) 2 else 1

    private fun isWide(c: Int): Boolean =
        c in 0x1100..0x115F || c in 0x2E80..0xA4CF || c in 0xAC00..0xD7A3 || c in 0xF900..0xFAFF ||
            c in 0xFE30..0xFE4F || c in 0xFF00..0xFF60 || c in 0xFFE0..0xFFE6 || c in 0x20000..0x3FFFD

    /** Latin words stay together; every wide character is its own token. */
    private fun tokenize(s: String): List<String> {
        val tokens = mutableListOf<String>()
        val word = StringBuilder()
        fun endWord() { if (word.isNotEmpty()) { tokens += word.toString(); word.clear() } }
        for (cp in s.codePointsList()) {
            when {
                cp.isBlank() -> { endWord(); tokens += " " }
                isWide(cp.codePointAt(0)) -> { endWord(); tokens += cp }
                else -> word.append(cp)
            }
        }
        endWord()
        return tokens
    }

    private fun String.codePointsList(): List<String> {
        val out = ArrayList<String>(length)
        var i = 0
        while (i < length) {
            val n = Character.charCount(codePointAt(i))
            out += substring(i, i + n)
            i += n
        }
        return out
    }
}

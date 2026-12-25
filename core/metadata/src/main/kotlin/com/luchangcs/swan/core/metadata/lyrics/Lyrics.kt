package com.luchangcs.swan.core.metadata.lyrics

data class LyricsWord(val startMs: Long, val endMs: Long?, val text: String)

data class LyricsLine(
    val startMs: Long,
    /** Start of the next line (or the explicit end time), used for karaoke progress. */
    val endMs: Long?,
    val text: String,
    val translation: String? = null,
    /** Word / syllable timing (enhanced LRC, TTML); empty for line-synced lyrics. */
    val words: List<LyricsWord> = emptyList(),
)

data class Lyrics(
    val lines: List<LyricsLine>,
    /** False for plain text lyrics without timestamps. */
    val synced: Boolean,
    val tags: Map<String, String> = emptyMap(),
) {
    val hasTranslation: Boolean get() = lines.any { it.translation != null }
    val hasWordTiming: Boolean get() = lines.any { it.words.isNotEmpty() }

    /** Index of the line active at [positionMs], or -1 before the first line. */
    fun indexAt(positionMs: Long): Int {
        if (!synced || lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.lastIndex
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }

    fun shifted(offsetMs: Long): Lyrics = if (offsetMs == 0L) this else copy(
        lines = lines.map { l ->
            l.copy(
                startMs = (l.startMs + offsetMs).coerceAtLeast(0),
                endMs = l.endMs?.let { (it + offsetMs).coerceAtLeast(0) },
                words = l.words.map { w -> w.copy(startMs = (w.startMs + offsetMs).coerceAtLeast(0), endMs = w.endMs?.let { (it + offsetMs).coerceAtLeast(0) }) },
            )
        },
    )
}

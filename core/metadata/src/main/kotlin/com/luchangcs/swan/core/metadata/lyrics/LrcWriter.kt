package com.luchangcs.swan.core.metadata.lyrics

/** A line in the lyrics editor: [timeMs] is null until the line has been synced; [words] keep word-by-word timing. */
data class EditableLine(val timeMs: Long?, val text: String, val words: List<LyricsWord> = emptyList()) {
    /** Stamped at [time]: word timing moves along with the line (it can't be placed on a line that had no time). */
    fun at(time: Long): EditableLine {
        val delta = time - (timeMs ?: return copy(timeMs = time, words = emptyList()))
        return copy(timeMs = time, words = words.map { w -> w.copy(startMs = (w.startMs + delta).coerceAtLeast(0), endMs = w.endMs?.let { (it + delta).coerceAtLeast(0) }) })
    }
}

object LrcWriter {
    fun timestamp(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return "%02d:%02d.%02d".format(t / 60_000, (t / 1000) % 60, (t % 1000) / 10)
    }

    /**
     * Synced lines become `[mm:ss.xx]text`, or `[mm:ss.xx]<mm:ss.xx>word<mm:ss.xx>word<end>` (enhanced LRC) with word
     * timing; translations share their line's timestamp (the common bilingual LRC form).
     */
    fun write(lines: List<EditableLine>, tags: Map<String, String> = emptyMap()): String = buildString {
        tags.forEach { (k, v) -> append('[').append(k).append(':').append(v).append("]\n") }
        lines.forEach { l ->
            if (l.timeMs != null) append('[').append(timestamp(l.timeMs)).append(']')
            val words = l.words.takeIf { l.timeMs != null && it.isNotEmpty() && it.joinToString("") { w -> w.text }.trim() == l.text.trim() }
            if (words == null) {
                append(l.text)
            } else {
                words.forEach { w -> append('<').append(timestamp(w.startMs)).append('>').append(w.text) }
                words.last().endMs?.let { append('<').append(timestamp(it)).append('>') }
            }
            append('\n')
        }
    }

    /**
     * Turns parsed lyrics back into editable lines, keeping translations as separate lines with the same time. A line
     * that ends well before the next one (an instrumental break) is followed by an empty timed line, as LRC marks it.
     */
    fun toEditable(lyrics: Lyrics): List<EditableLine> = lyrics.lines.flatMapIndexed { i, l ->
        val time = if (lyrics.synced) l.startMs else null
        val next = lyrics.lines.getOrNull(i + 1)?.startMs
        val gap = l.endMs?.takeIf { time != null && next != null && next - it >= GAP_MS }
        listOfNotNull(
            EditableLine(time, l.text, if (time != null) l.words else emptyList()),
            l.translation?.let { EditableLine(time, it) },
            gap?.let { EditableLine(it, "") },
        )
    }

    /**
     * Lines from the text tab, in order: a line's timestamps are kept (one line per timestamp), lines without one stay
     * in place unsynced (parsing it as LRC would drop them), and tags such as `[ti:…]` are skipped. Word timing tags
     * of a line with one timestamp are kept as its words.
     */
    fun fromText(text: String): List<EditableLine> {
        // `[offset:+500]` moves every line earlier by that much (as when the file is played); the editor stores the
        // times as heard.
        val offset = text.lineSequence().firstNotNullOfOrNull { OFFSET.matchEntire(it.trim())?.groupValues?.get(1)?.toLongOrNull() } ?: 0L
        val lines = parseLines(text)
        if (offset == 0L) return lines
        return lines.map { l ->
            l.copy(
                timeMs = l.timeMs?.let { (it - offset).coerceAtLeast(0) },
                words = l.words.map { w -> w.copy(startMs = (w.startMs - offset).coerceAtLeast(0), endMs = w.endMs?.let { (it - offset).coerceAtLeast(0) }) },
            )
        }
    }

    private fun parseLines(text: String): List<EditableLine> = text.lines().flatMap { raw ->
        var rest = raw.trim()
        if (rest.isEmpty() || META_LINE.matches(rest)) return@flatMap emptyList()
        val times = mutableListOf<Long>()
        while (true) {
            val m = TIME_TAG.matchAt(rest, 0) ?: break
            val frac = m.groupValues[3]
            times += m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 +
                (if (frac.isEmpty()) 0 else frac.padEnd(3, '0').take(3).toLong())
            rest = rest.substring(m.range.last + 1)
        }
        val (line, words) = if (times.size == 1) LyricsParser.wordTiming(rest, times[0]) else rest.replace(WORD_TAG, "").trim() to emptyList()
        when {
            times.isEmpty() -> listOf(EditableLine(null, line))
            // An empty timed line marks where the previous line ends (a break); keep it.
            line.isEmpty() -> times.map { EditableLine(it, "") }
            else -> times.map { EditableLine(it, line, words) }
        }
    }

    /** Breaks shorter than this aren't worth an end marker (TTML lines often end a moment before the next). */
    private const val GAP_MS = 1_000L
    private val TIME_TAG = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val WORD_TAG = Regex("[<\\[]\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?[>\\]]")
    private val META_LINE = Regex("^\\[[a-zA-Z#]+:.*]$")
    private val OFFSET = Regex("^\\[offset:\\s*([+-]?\\d+)\\s*]$", RegexOption.IGNORE_CASE)
}

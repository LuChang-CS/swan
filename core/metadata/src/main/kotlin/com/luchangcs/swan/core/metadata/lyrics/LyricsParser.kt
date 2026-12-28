package com.luchangcs.swan.core.metadata.lyrics

/**
 * Parses LRC (incl. multiple time tags per line, `[offset:]`, word timing as enhanced `<mm:ss.xx>` tags or as
 * further `[mm:ss.xx]` tags inside the line),
 * bilingual LRC (two lines with the same timestamp → original + translation), basic TTML, and plain text.
 */
object LyricsParser {
    private val TIME_TAG = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
    private val META_TAG = Regex("^\\[([a-zA-Z#]+):(.*)]\\s*$")
    /** A time tag inside the text of a line: `<00:01.50>` (enhanced LRC) or `[00:01.50]`. */
    private val WORD_TAG = Regex("[<\\[](\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?[>\\]]")

    fun parse(text: String): Lyrics {
        val clean = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val trimmed = clean.trimStart()
        if (trimmed.startsWith("<?xml") || trimmed.startsWith("<tt")) return TtmlParser.parse(trimmed)
        return if (TIME_TAG.containsMatchIn(clean)) parseLrc(clean) else parsePlain(clean)
    }

    private fun parsePlain(text: String) = Lyrics(
        lines = text.lines().map { it.trim() }.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
            .map { LyricsLine(0, null, it) },
        synced = false,
    )

    private fun ms(m: String, s: String, frac: String?): Long {
        val f = when (frac?.length) {
            null, 0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return m.toLong() * 60_000 + s.toLong() * 1000 + f
    }

    private data class Raw(val time: Long, val text: String, val words: List<LyricsWord>, val order: Int)

    private fun parseLrc(text: String): Lyrics {
        val tags = linkedMapOf<String, String>()
        val raws = mutableListOf<Raw>()
        var order = 0
        for (line in text.lines()) {
            val l = line.trim()
            if (l.isEmpty()) continue
            val times = mutableListOf<Long>()
            var rest = l
            while (true) {
                val m = TIME_TAG.matchAt(rest, 0) ?: break
                times += ms(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                rest = rest.substring(m.range.last + 1)
            }
            if (times.isEmpty()) {
                META_TAG.matchEntire(l)?.let { tags[it.groupValues[1].lowercase()] = it.groupValues[2].trim() }
                continue
            }
            val (lineText, words) = wordTiming(rest, times.singleOrNull())
            times.forEach { t -> raws += Raw(t, lineText, if (times.size == 1) words else emptyList(), order++) }
        }
        val offset = tags["offset"]?.trim()?.toLongOrNull() ?: 0L
        val sorted = raws.sortedWith(compareBy({ it.time }, { it.order }))

        val merged = mutableListOf<LyricsLine>()
        var i = 0
        while (i < sorted.size) {
            val r = sorted[i]
            var translation: String? = null
            var j = i + 1
            // Same timestamp → the following line is a translation; but after a "女：" marker it is the line being sung.
            if (r.text.isNotEmpty() && !SPEAKER_LINE.matches(r.text)) {
                while (j < sorted.size && sorted[j].time == r.time) {
                    if (translation == null && sorted[j].text.isNotEmpty() && sorted[j].text != r.text) translation = sorted[j].text
                    j++
                }
            }
            merged += LyricsLine(r.time - offset, null, r.text, translation, r.words.map { it.copy(startMs = it.startMs - offset, endMs = it.endMs?.minus(offset)) })
            i = j
        }
        // End time = next line start; drop empty "gap" lines afterwards.
        val withEnds = merged.mapIndexed { k, line ->
            val next = merged.getOrNull(k + 1)?.startMs
            val words = line.words.mapIndexed { w, word -> if (word.endMs == null) word.copy(endMs = line.words.getOrNull(w + 1)?.startMs ?: next) else word }
            line.copy(startMs = line.startMs.coerceAtLeast(0), endMs = next, words = words)
        }.filter { it.text.isNotEmpty() }
        return Lyrics(withEnds, synced = true, tags = tags)
    }

    /**
     * `<00:01.00>Hel<00:01.50>lo` → ("Hello", words). Text before the first tag is kept as plain text, except in the
     * `[00:01.00]Hel[00:01.50]lo` form, where it is the first word and starts at the line's own time ([lineStart]).
     * A tag with no text after it ends the word before it.
     */
    internal fun wordTiming(rest: String, lineStart: Long?): Pair<String, List<LyricsWord>> {
        val matches = WORD_TAG.findAll(rest).toList()
        if (matches.isEmpty()) return rest.trim() to emptyList()
        val words = mutableListOf<LyricsWord>()
        var prefix = rest.substring(0, matches.first().range.first)
        if (lineStart != null && matches.first().value.startsWith("[") && prefix.isNotBlank()) {
            words += LyricsWord(lineStart, null, prefix)
            prefix = ""
        }
        matches.forEachIndexed { k, m ->
            val start = ms(m.groupValues[1], m.groupValues[2], m.groupValues[3])
            val end = matches.getOrNull(k + 1)?.range?.first ?: rest.length
            val word = rest.substring(m.range.last + 1, end)
            if (word.isNotEmpty()) words += LyricsWord(start, null, word)
            else if (words.isNotEmpty() && words.last().endMs == null) words[words.lastIndex] = words.last().copy(endMs = start)
        }
        val text = (prefix + words.joinToString("") { it.text }).trim()
        return text to words
    }
}

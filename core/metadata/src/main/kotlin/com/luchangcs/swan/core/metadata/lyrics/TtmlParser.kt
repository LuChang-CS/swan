package com.luchangcs.swan.core.metadata.lyrics

/** Minimal TTML (Apple Music style) parser: `<p begin end>` lines with optional timed `<span>` words. */
internal object TtmlParser {
    private val P = Regex("<p\\b([^>]*)>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL))
    private val SPAN = Regex("<span\\b([^>]*)>(.*?)</span>", setOf(RegexOption.DOT_MATCHES_ALL))
    private val ATTR = Regex("([\\w:]+)\\s*=\\s*\"([^\"]*)\"")
    private val TAG = Regex("<[^>]+>")

    fun parse(xml: String): Lyrics {
        val lines = P.findAll(xml).mapNotNull { m ->
            val attrs = attrs(m.groupValues[1])
            val begin = attrs["begin"]?.let(::time) ?: return@mapNotNull null
            val end = attrs["end"]?.let(::time)
            val body = m.groupValues[2]
            var translation: String? = null
            val words = mutableListOf<LyricsWord>()
            val spans = SPAN.findAll(body).toList()
            spans.forEachIndexed { i, s ->
                val a = attrs(s.groupValues[1])
                val content = unescape(TAG.replace(s.groupValues[2], ""))
                when {
                    a["ttm:role"] == "x-translation" -> translation = content.trim()
                    a["ttm:role"] == "x-roman" -> {}
                    a["begin"] != null -> {
                        // The space between word spans belongs to the word, so the words add up to the line text.
                        val gap = TAG.replace(body.substring(s.range.last + 1, spans.getOrNull(i + 1)?.range?.first ?: body.length), "")
                        val spaced = gap.isNotEmpty() && gap.isBlank() && content.isNotEmpty() && !content.last().isWhitespace()
                        words += LyricsWord(time(a["begin"]!!) ?: begin, a["end"]?.let(::time), if (spaced) "$content " else content)
                    }
                }
            }
            words.lastOrNull()?.let { last -> words[words.lastIndex] = last.copy(text = last.text.trimEnd()) }
            val withoutSpecial = SPAN.replace(body) { s -> if (attrs(s.groupValues[1])["ttm:role"] != null) "" else s.value }
            val text = unescape(TAG.replace(withoutSpecial, "")).replace(Regex("\\s+"), " ").trim()
            LyricsLine(begin, end, text, translation, words)
        }.filter { it.text.isNotEmpty() }.sortedBy { it.startMs }.toList()
        return Lyrics(lines, synced = lines.isNotEmpty())
    }

    private fun attrs(s: String) = ATTR.findAll(s).associate { it.groupValues[1] to it.groupValues[2] }

    /** "12.3s", "1:02.5", "00:01:02.500", "62500ms". */
    fun time(v: String): Long? {
        val t = v.trim()
        return when {
            t.endsWith("ms") -> t.dropLast(2).toDoubleOrNull()?.toLong()
            t.endsWith("s") -> t.dropLast(1).toDoubleOrNull()?.let { (it * 1000).toLong() }
            ':' in t -> {
                val parts = t.split(':')
                var seconds = 0.0
                parts.forEach { p -> seconds = seconds * 60 + (p.toDoubleOrNull() ?: return null) }
                (seconds * 1000).toLong()
            }
            else -> t.toDoubleOrNull()?.let { (it * 1000).toLong() }
        }
    }

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
}

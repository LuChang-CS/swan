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
) {
    /** Credit lines such as "作词 : 方文山", "母带处理：…" or "Composer: …" that many LRC sources prepend. */
    val isCredit: Boolean get() = text.length <= 200 && CREDIT.containsMatchIn(text)

    /** A line that only says who sings next ("女：", "郭：", "Jay:"); the sung line follows it. */
    val isSpeaker: Boolean get() = text.length <= 12 && SPEAKER_LINE.matches(text)
}

/** "女：", "郭：", "Jay:" alone on a line. */
internal val SPEAKER_LINE = Regex("""^\s*[^\s:：]{1,8}\s*[:：]\s*$""")

private val CREDIT = Regex(
    """^\s*(""" +
        // A role, optionally with a few characters around it ("音乐总监", "母带处理"); duet markers like "女：" don't match.
        """\p{IsHan}{0,4}(作词|作曲|编曲|填词|谱曲|词曲|原曲|原唱|演唱|制作|监制|混音|母带|录音|和声|和音|吉他|贝斯|键盘|弦乐|鼓手|""" +
        """出品|发行|企划|统筹|总监|策划|宣传|版权)\p{IsHan}{0,4}|词|曲|鼓|OP|SP|ISRC|""" +
        """lyrics?|lyrics by|lyricist|words by|music by|composer|composed by|written by|arranger|arranged by|producer|produced by|""" +
        """mixed by|mastered by)\s*[:：]""",
    RegexOption.IGNORE_CASE,
)

// A short label with a value: "乐队：…", "古筝编写：…", "鼓/打击乐：…", "Engineered by：…", "母带Master tape：…". Sentence
// punctuation never appears in one, so a sung line with a colon in it ("他说：…，…") isn't taken for a label.
private val LABEL = Regex("""^\s*([\p{L}\p{N}][\p{L}\p{N} /&·・.'()（）-]{0,29}?)\s*[:：]\s*\S""")
// "Who sings" markers, not credits ("合声" — harmony vocals — is a credit).
private val DUET = Regex("男|女|男声|女声|男生|女生|合|合唱|齐唱|对白|男女|男女合唱")

/** "他说：…", "He said: …": someone speaking in the song, not a label. */
private val SPEECH = Regex("""(说|道|问|讲|喊|叫|答)$|\b(said|says|asked|told)$""", RegexOption.IGNORE_CASE)

/** A "Title - Artist" line this long before the first sung line is the title, not a line of the song. */
private const val TITLE_PAUSE_MS = 5_000L

/** Title lines are at most this long (a long one names a featured artist and the recording). */
private const val HEADER_MAX_LENGTH = 160

private val BRACKETED = Regex("""\([^)]*\)|（[^）]*）|\[[^\]]*\]|【[^】]*】|《[^》]*》|「[^」]*」""")
private val SEPARATORS = Regex("""[\s\-–—_~·•|/\\:：,，.。、&＆]*""")

private fun withoutBrackets(s: String) = s.replace(BRACKETED, "").trim().takeIf { it.isNotEmpty() }

/** About the longest a syllable is held in a line (a CJK character, or a word in other scripts). */
private const val SYLLABLE_MS = 700L

/** The least time a line is taken to be sung in. */
private const val MIN_LINE_MS = 3_000L

/** About how long [text] takes to sing at most, counting a syllable for each CJK character and each other word. */
private fun likelySungMs(text: String): Long {
    var syllables = 0
    var inWord = false
    for (c in text) {
        val script = Character.UnicodeScript.of(c.code)
        when {
            script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA ||
                script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.HANGUL -> { syllables++; inWord = false }
            c.isLetterOrDigit() -> { if (!inWord) syllables++; inWord = true }
            else -> inWord = false
        }
    }
    return maxOf(MIN_LINE_MS, syllables * SYLLABLE_MS)
}

/**
 * True when [text] is made of [names] (title, artist) and nothing else but separators and bracketed extras:
 * "Title", "Artist - Title", "琴师-音频怪物", "Title (Live) - Artist". A sung line that merely contains the title
 * ("Yesterday, all my troubles…") is not.
 */
private fun namesOnly(text: String, names: List<String>): Boolean {
    var rest = text
    var found = false
    names.filter { it.isNotBlank() }.distinct().sortedByDescending { it.length }.forEach { name ->
        val i = rest.indexOf(name, ignoreCase = true)
        if (i >= 0) {
            rest = rest.removeRange(i, i + name.length)
            found = true
        }
    }
    return found && SEPARATORS.matches(rest.replace(BRACKETED, ""))
}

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

    /** Indices of the lines that are actually sung: everything but leading / trailing credits (empty range if none). */
    fun sungRange(): IntRange {
        if (!synced) return lines.indices
        val title = tags["ti"]?.takeIf { it.isNotBlank() }
        val artist = tags["ar"]?.takeIf { it.isNotBlank() }
        // Around the lyrics, any short label with a value ("乐队：…", "古筝编写：…") is a credit too, unless it comes back
        // in other lines: then it names a singer ("周杰伦：…" on every verse of a duet), and a credit appears only once.
        fun LyricsLine.label() = if (text.length <= 200) LABEL.find(text)?.groupValues?.get(1)?.trim()?.takeUnless { SPEECH.containsMatchIn(it) } else null
        val labelCounts = lines.mapNotNull { it.label() }.groupingBy { it }.eachCount()
        fun LyricsLine.isEdgeCredit() = isCredit || label()?.let { !DUET.matches(it) && (labelCounts[it] ?: 0) < 2 } == true
        // Many sources open with the title ("小幸运", "Title - Artist", "Artist - Title"), sometimes with the album or film
        // it's from: up to two such lines are recognised by the credits that follow them, or a single one by the tags or
        // (with a dash) by the pause before the singing starts.
        fun LyricsLine.isTitleLine(): Boolean {
            if (startMs >= 15_000 || text.length > HEADER_MAX_LENGTH) return false
            val next = lines.getOrNull(1)
            if (namesOnly(text, listOfNotNull(title, title?.let(::withoutBrackets), artist))) return true
            return " - " in text && next != null && next.startMs - startMs >= TITLE_PAUSE_MS
        }
        val firstCredit = (0..minOf(2, lines.lastIndex)).firstOrNull { lines[it].isEdgeCredit() }
        val headerEnd = when {
            firstCredit != null && lines[firstCredit].startMs < 20_000 && lines.take(firstCredit).all { it.text.length <= HEADER_MAX_LENGTH } -> firstCredit
            lines.firstOrNull()?.isTitleLine() == true -> 1
            else -> 0
        }
        val start = (headerEnd until lines.size).firstOrNull { !lines[it].isEdgeCredit() } ?: -1
        if (start < 0) return IntRange.EMPTY
        var end = lines.size
        while (end > start && lines[end - 1].isEdgeCredit()) end--
        return start until end
    }

    /**
     * Drops leading and trailing credit lines and the "who sings next" markers, for places that only show what's being
     * sung (desktop / status bar).
     */
    fun withoutCredits(): Lyrics {
        val range = sungRange()
        val sung = if (range.isEmpty()) emptyList() else lines.subList(range.first, range.last + 1)
        val kept = sung.filterNot { it.isSpeaker }
        return if (kept.size == lines.size) this else copy(lines = kept)
    }

    /**
     * How much of line [index] has been sung at [positionMs], as a share (0..1) of its characters, for a karaoke sweep.
     * Word timing gives it word by word; a line timed as a whole is swept over its time. When that time only runs to
     * where the next line starts it may hold an instrumental gap too, so then the sweep takes no longer than the line
     * is likely sung in, instead of crawling through the gap.
     */
    fun sungFraction(index: Int, positionMs: Long): Float {
        val line = lines.getOrNull(index) ?: return 0f
        val total = line.text.length
        if (total == 0) return 1f
        if (line.words.isNotEmpty()) {
            var done = total - line.words.sumOf { it.text.length }
            for (w in line.words) {
                val end = w.endMs ?: (w.startMs + 400)
                when {
                    positionMs >= end -> done += w.text.length
                    positionMs > w.startMs -> return (done + w.text.length * (positionMs - w.startMs).toFloat() / (end - w.startMs)) / total
                    else -> return done.toFloat() / total
                }
            }
            return done.toFloat() / total
        }
        val end = line.endMs
        val next = lines.getOrNull(index + 1)?.startMs
        val likely = likelySungMs(line.text)
        val span = when {
            end == null -> likely
            end == next -> minOf(end - line.startMs, likely)
            else -> end - line.startMs
        }
        return ((positionMs - line.startMs).toFloat() / span.coerceAtLeast(1)).coerceIn(0f, 1f)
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

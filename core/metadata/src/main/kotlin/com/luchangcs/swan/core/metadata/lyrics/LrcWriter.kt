package com.luchangcs.swan.core.metadata.lyrics

/** A line in the lyrics editor: [timeMs] is null until the line has been synced. */
data class EditableLine(val timeMs: Long?, val text: String)

object LrcWriter {
    fun timestamp(ms: Long): String {
        val t = ms.coerceAtLeast(0)
        return "%02d:%02d.%02d".format(t / 60_000, (t / 1000) % 60, (t % 1000) / 10)
    }

    /** Synced lines become `[mm:ss.xx]text`; translations share their line's timestamp (the common bilingual LRC form). */
    fun write(lines: List<EditableLine>, tags: Map<String, String> = emptyMap()): String = buildString {
        tags.forEach { (k, v) -> append('[').append(k).append(':').append(v).append("]\n") }
        lines.forEach { l ->
            if (l.timeMs != null) append('[').append(timestamp(l.timeMs)).append(']')
            append(l.text).append('\n')
        }
    }

    /** Turns parsed lyrics back into editable lines, keeping translations as separate lines with the same time. */
    fun toEditable(lyrics: Lyrics): List<EditableLine> = lyrics.lines.flatMap { l ->
        val time = if (lyrics.synced) l.startMs else null
        listOfNotNull(EditableLine(time, l.text), l.translation?.let { EditableLine(time, it) })
    }

    /** Lines from pasted text: existing timestamps are kept, plain lines start unsynced. */
    fun fromText(text: String): List<EditableLine> {
        val parsed = LyricsParser.parse(text)
        if (parsed.synced) return toEditable(parsed)
        return text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { EditableLine(null, it) }
    }
}

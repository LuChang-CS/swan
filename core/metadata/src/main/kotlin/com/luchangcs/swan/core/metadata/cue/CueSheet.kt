package com.luchangcs.swan.core.metadata.cue

data class CueTrack(
    val number: Int,
    val title: String?,
    val performer: String?,
    val songwriter: String?,
    /** INDEX 01 (or INDEX 00 when 01 is missing), in milliseconds from the start of the file. */
    val startMs: Long,
    val trackGainDb: Float? = null,
    val trackPeak: Float? = null,
)

data class CueFile(val name: String, val tracks: List<CueTrack>)

data class CueSheet(
    val title: String?,
    val performer: String?,
    val songwriter: String?,
    val date: String?,
    val genre: String?,
    val discNumber: Int?,
    val albumGainDb: Float?,
    val albumPeak: Float?,
    val files: List<CueFile>,
) {
    val trackCount: Int get() = files.sumOf { it.tracks.size }
}

/** Parses cue sheets (EAC / foobar2000 style). Unknown commands are ignored; only AUDIO tracks are kept. */
object CueParser {
    fun parse(text: String): CueSheet {
        var title: String? = null
        var performer: String? = null
        var songwriter: String? = null
        var date: String? = null
        var genre: String? = null
        var disc: Int? = null
        var albumGain: Float? = null
        var albumPeak: Float? = null
        val files = mutableListOf<CueFile>()

        var fileName: String? = null
        val fileTracks = mutableListOf<CueTrack>()
        var t: TrackBuilder? = null

        fun closeTrack() {
            t?.build()?.let(fileTracks::add)
            t = null
        }
        fun closeFile() {
            closeTrack()
            fileName?.let { files += CueFile(it, fileTracks.toList()) }
            fileTracks.clear()
        }

        for (raw in text.lineSequence()) {
            val line = raw.trim().trimStart('\uFEFF')
            if (line.isEmpty()) continue
            val (cmd, rest) = line.split(Regex("\\s+"), limit = 2).let { it[0].uppercase() to it.getOrElse(1) { "" } }
            val track = t
            when (cmd) {
                "FILE" -> {
                    closeFile()
                    fileName = fileArgument(rest)
                }
                "TRACK" -> {
                    closeTrack()
                    val parts = rest.split(Regex("\\s+"))
                    val number = parts.getOrNull(0)?.toIntOrNull()
                    if (number != null && parts.getOrNull(1)?.uppercase() == "AUDIO") t = TrackBuilder(number)
                }
                "INDEX" -> if (track != null) {
                    val parts = rest.split(Regex("\\s+"))
                    val ms = parts.getOrNull(1)?.let(::parseTime)
                    when (parts.getOrNull(0)?.toIntOrNull()) {
                        1 -> track.index1 = ms
                        0 -> track.index0 = ms
                    }
                }
                "TITLE" -> if (track != null) track.title = unquote(rest) else title = unquote(rest)
                "PERFORMER" -> if (track != null) track.performer = unquote(rest) else performer = unquote(rest)
                "SONGWRITER" -> if (track != null) track.songwriter = unquote(rest) else songwriter = unquote(rest)
                "REM" -> {
                    val (key, value) = rest.split(Regex("\\s+"), limit = 2).let { it[0].uppercase() to unquote(it.getOrElse(1) { "" }) }
                    when (key) {
                        "DATE" -> if (track == null) date = value
                        "GENRE" -> if (track == null) genre = value
                        "DISCNUMBER" -> if (track == null) disc = value.substringBefore('/').trim().toIntOrNull()
                        "REPLAYGAIN_ALBUM_GAIN" -> albumGain = number(value)
                        "REPLAYGAIN_ALBUM_PEAK" -> albumPeak = number(value)
                        "REPLAYGAIN_TRACK_GAIN" -> track?.gain = number(value)
                        "REPLAYGAIN_TRACK_PEAK" -> track?.peak = number(value)
                    }
                }
            }
        }
        closeFile()
        return CueSheet(title, performer, songwriter, date, genre, disc, albumGain, albumPeak, files.filter { it.tracks.isNotEmpty() })
    }

    /** `mm:ss:ff` where ff are CD frames (1/75 s); minutes may exceed 59. */
    fun parseTime(value: String): Long? {
        val p = value.trim().split(':')
        if (p.size != 3) return null
        val m = p[0].toLongOrNull() ?: return null
        val s = p[1].toLongOrNull() ?: return null
        val f = p[2].toLongOrNull() ?: return null
        return (m * 60 + s) * 1000 + f * 1000 / 75
    }

    private class TrackBuilder(val number: Int) {
        var title: String? = null
        var performer: String? = null
        var songwriter: String? = null
        var index0: Long? = null
        var index1: Long? = null
        var gain: Float? = null
        var peak: Float? = null

        fun build(): CueTrack? = (index1 ?: index0)?.let { CueTrack(number, title, performer, songwriter, it, gain, peak) }
    }

    /** `"name with spaces.wav" WAVE` or `name.flac WAVE`. */
    private fun fileArgument(rest: String): String {
        val r = rest.trim()
        if (r.startsWith('"')) {
            val end = r.indexOf('"', 1)
            if (end > 0) return r.substring(1, end)
        }
        val lastSpace = r.lastIndexOf(' ')
        return if (lastSpace > 0) r.substring(0, lastSpace).trim() else r
    }

    private fun unquote(s: String): String = s.trim().let { if (it.length >= 2 && it.startsWith('"') && it.endsWith('"')) it.substring(1, it.length - 1) else it }.trim()

    private fun number(s: String): Float? = Regex("[-+]?\\d+(\\.\\d+)?").find(s)?.value?.toFloatOrNull()
}

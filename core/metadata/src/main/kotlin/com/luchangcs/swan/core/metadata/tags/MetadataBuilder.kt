package com.luchangcs.swan.core.metadata.tags

/**
 * Collects fields from one or more tag blocks using normalized keys (Vorbis-comment style, upper case).
 * Earlier values win for single-valued fields, so callers add the most authoritative tag first.
 */
internal class MetadataBuilder {
    private val fields = LinkedHashMap<String, MutableList<String>>()
    val pictures = mutableListOf<EmbeddedPicture>()
    var hasPicture = false
    var audio: AudioProperties? = null

    fun add(key: String, value: String?) {
        val v = value?.trim()?.trimEnd('\u0000')?.trim() ?: return
        if (v.isEmpty()) return
        val list = fields.getOrPut(normalizeKey(key)) { mutableListOf() }
        if (v !in list) list += v
    }

    fun addAll(key: String, values: Iterable<String>) = values.forEach { add(key, it) }

    fun has(key: String) = fields.containsKey(normalizeKey(key))

    /**
     * Takes what this tag doesn't have from [other], a tag in the same file that counts for less. Values are not
     * combined: a file tagged twice by different programs would otherwise list each artist twice wherever the two
     * spell it slightly differently ("G.E.M.邓紫棋" / "G.E.M. 邓紫棋").
     */
    fun fillFrom(other: MetadataBuilder): MetadataBuilder {
        other.fields.forEach { (key, values) ->
            val taken = fields.containsKey(key) || SAME_FIELD[key]?.any { fields.containsKey(it) } == true
            if (!taken) fields[key] = values.toMutableList()
        }
        if (pictures.isEmpty()) pictures += other.pictures
        hasPicture = hasPicture || other.hasPicture
        if (audio == null) audio = other.audio
        return this
    }

    private fun first(vararg keys: String): String? = keys.firstNotNullOfOrNull { fields[it]?.firstOrNull() }

    private fun all(vararg keys: String): List<String> = keys.flatMap { fields[it].orEmpty() }.distinct()

    fun build(): AudioMetadata {
        val (track, trackTotal) = parsePair(first("TRACKNUMBER"))
        val (disc, discTotal) = parsePair(first("DISCNUMBER"))
        val artists = all("ARTIST").ifEmpty { all("ARTISTS") }
        val artistsMulti = all("ARTISTS")
        return AudioMetadata(
            title = first("TITLE"),
            // Prefer the explicit multi-value ARTISTS tag when ARTIST is a single joined string.
            artists = if (artists.size == 1 && artistsMulti.size > 1) artistsMulti else artists,
            albumArtists = all("ALBUMARTIST"),
            album = first("ALBUM"),
            genres = all("GENRE"),
            composers = all("COMPOSER"),
            lyricists = all("LYRICIST"),
            date = first("DATE", "ORIGINALDATE", "YEAR"),
            trackNumber = track,
            trackTotal = trackTotal ?: first("TRACKTOTAL")?.toIntOrNull(),
            discNumber = disc,
            discTotal = discTotal ?: first("DISCTOTAL")?.toIntOrNull(),
            titleSort = first("TITLESORT"),
            artistSort = first("ARTISTSORT"),
            albumSort = first("ALBUMSORT"),
            albumArtistSort = first("ALBUMARTISTSORT"),
            comment = first("COMMENT"),
            lyrics = first("LYRICS"),
            cueSheet = first("CUESHEET"),
            replayGain = replayGain(),
            compilation = first("COMPILATION")?.let { it == "1" || it.equals("true", true) } ?: false,
            bpm = first("BPM")?.toFloatOrNull()?.toInt(),
            pictures = pictures.toList(),
            hasPicture = hasPicture || pictures.isNotEmpty(),
            audio = audio,
        )
    }

    private fun replayGain(): ReplayGain? {
        fun num(key: String) = first(key)?.let { NUMBER.find(it)?.value?.toFloatOrNull() }
        val rg = ReplayGain(
            trackGainDb = num("REPLAYGAIN_TRACK_GAIN"),
            trackPeak = num("REPLAYGAIN_TRACK_PEAK"),
            albumGainDb = num("REPLAYGAIN_ALBUM_GAIN"),
            albumPeak = num("REPLAYGAIN_ALBUM_PEAK"),
        )
        return rg.takeIf { it.trackGainDb != null || it.albumGainDb != null }
    }

    companion object {
        private val NUMBER = Regex("[-+]?\\d+(\\.\\d+)?")

        /** Keys holding the same thing: a tag with one of them has that field. */
        private val SAME_FIELD = mapOf("ARTIST" to listOf("ARTISTS"), "ARTISTS" to listOf("ARTIST"))

        private val ALIASES = mapOf(
            "ALBUM ARTIST" to "ALBUMARTIST", "ALBUM_ARTIST" to "ALBUMARTIST", "ENSEMBLE" to "ALBUMARTIST",
            "TOTALTRACKS" to "TRACKTOTAL", "TOTALDISCS" to "DISCTOTAL", "TRACK" to "TRACKNUMBER",
            "DISC" to "DISCNUMBER", "DESCRIPTION" to "COMMENT", "UNSYNCEDLYRICS" to "LYRICS",
            "UNSYNCED LYRICS" to "LYRICS", "LYRICS-ENG" to "LYRICS", "WRITER" to "LYRICIST",
            "ALBUMARTISTSORTORDER" to "ALBUMARTISTSORT", "TEMPO" to "BPM",
        )

        fun normalizeKey(key: String): String = key.trim().uppercase().let {
            ALIASES[it] ?: if (it.startsWith("LYRICS-") || it.startsWith("LYRICS:")) "LYRICS" else it
        }

        /** Parses "3", "3/12" and "03 of 12". */
        fun parsePair(value: String?): Pair<Int?, Int?> {
            if (value == null) return null to null
            val nums = Regex("\\d+").findAll(value).map { it.value.toIntOrNull() }.toList()
            return nums.getOrNull(0) to nums.getOrNull(1)
        }
    }
}

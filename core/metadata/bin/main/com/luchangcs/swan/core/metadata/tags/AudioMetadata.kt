package com.luchangcs.swan.core.metadata.tags

enum class AudioFormat(val label: String) {
    FLAC("FLAC"), MP3("MP3"), AAC("AAC"), ALAC("ALAC"), MP4("M4A"), WAV("WAV"), AIFF("AIFF"),
    APE("APE"), VORBIS("OGG"), OPUS("OPUS"), WAVPACK("WV"), DSF("DSF"), UNKNOWN("?"),
}

/** Technical stream properties used for the "audio info" screen and statistics. */
data class AudioProperties(
    val format: AudioFormat,
    val durationMs: Long? = null,
    val sampleRate: Int? = null,
    val bitDepth: Int? = null,
    val channels: Int? = null,
    /** Average bitrate in kbps. */
    val bitrate: Int? = null,
    val lossless: Boolean = format in setOf(AudioFormat.FLAC, AudioFormat.ALAC, AudioFormat.WAV, AudioFormat.AIFF, AudioFormat.APE, AudioFormat.WAVPACK, AudioFormat.DSF),
)

data class ReplayGain(
    val trackGainDb: Float? = null,
    val trackPeak: Float? = null,
    val albumGainDb: Float? = null,
    val albumPeak: Float? = null,
)

class EmbeddedPicture(val mimeType: String, val pictureType: Int, val description: String, val data: ByteArray) {
    val isFrontCover: Boolean get() = pictureType == 3
}

/**
 * Tags read from a file. Multi-valued fields keep the values as stored in the file; splitting
 * "A / B" style single values is done later by the artist splitter.
 */
data class AudioMetadata(
    val title: String? = null,
    val artists: List<String> = emptyList(),
    val albumArtists: List<String> = emptyList(),
    val album: String? = null,
    val genres: List<String> = emptyList(),
    val composers: List<String> = emptyList(),
    val lyricists: List<String> = emptyList(),
    val date: String? = null,
    val trackNumber: Int? = null,
    val trackTotal: Int? = null,
    val discNumber: Int? = null,
    val discTotal: Int? = null,
    val titleSort: String? = null,
    val artistSort: String? = null,
    val albumSort: String? = null,
    val albumArtistSort: String? = null,
    val comment: String? = null,
    /** Embedded lyrics; synced lyrics are converted to LRC text. */
    val lyrics: String? = null,
    /** Cue sheet embedded as a tag (CUESHEET in Vorbis comments / APE). */
    val cueSheet: String? = null,
    val replayGain: ReplayGain? = null,
    val compilation: Boolean = false,
    val bpm: Int? = null,
    val pictures: List<EmbeddedPicture> = emptyList(),
    val hasPicture: Boolean = pictures.isNotEmpty(),
    val audio: AudioProperties? = null,
) {
    val year: Int? get() = date?.let { YEAR.find(it)?.value?.toIntOrNull() }

    val frontCover: EmbeddedPicture? get() = pictures.firstOrNull { it.isFrontCover } ?: pictures.firstOrNull()

    private companion object {
        val YEAR = Regex("(1[89]|2[0-9])\\d{2}")
    }
}

package com.luchangcs.swan.core.data.scan

import com.luchangcs.swan.core.metadata.cue.CueSheet
import com.luchangcs.swan.core.metadata.cue.CueTrack
import com.luchangcs.swan.core.metadata.tags.AudioMetadata
import com.luchangcs.swan.core.metadata.tags.ReplayGain

/** One CUE track: the slice [startMs, endMs) of an audio file (endMs null = to the end of the file). */
data class CueSlice(val sheet: CueSheet, val track: CueTrack, val trackTotal: Int, val startMs: Long, val endMs: Long?)

/** Pure (JVM-testable) mapping of cue sheets onto audio files and of cue tracks onto song metadata. */
object CueMatcher {
    /**
     * Maps an external sheet's FILE entries onto audio files in the sheet's folder.
     * The FILE name often doesn't match the real file (a `.wav` that was later compressed to `.flac` / `.ape`),
     * so same-name-other-extension and "the only audio file named like the .cue" are accepted too.
     * Only files with at least two tracks are split.
     */
    fun match(sheet: CueSheet, cueDir: String, cueBaseName: String, audioInDir: Collection<String>): Map<String, List<CueSlice>> {
        val byLower = audioInDir.associateBy { it.lowercase() }
        val byBase = audioInDir.groupBy { it.substringAfterLast('/').substringBeforeLast('.').lowercase() }
        val out = LinkedHashMap<String, List<CueSlice>>()
        for (file in sheet.files) {
            if (file.tracks.size < 2) continue
            val name = file.name.replace('\\', '/').substringAfterLast('/')
            val audio = byLower["$cueDir/$name".lowercase()]
                ?: byBase[name.substringBeforeLast('.').lowercase()]?.singleOrNull()
                ?: if (sheet.files.size == 1) byBase[cueBaseName.lowercase()]?.singleOrNull() else null
            if (audio != null && audio !in out) out[audio] = slices(sheet, file.tracks)
        }
        return out
    }

    /** Slices for a sheet embedded in the audio file itself (its FILE name is irrelevant). */
    fun embedded(sheet: CueSheet): List<CueSlice>? {
        val tracks = sheet.files.singleOrNull()?.tracks ?: return null
        return if (tracks.size < 2) null else slices(sheet, tracks)
    }

    private fun slices(sheet: CueSheet, tracks: List<CueTrack>): List<CueSlice> {
        // Two tracks at the same time (a broken sheet) would collide in the database; keep the first.
        val sorted = tracks.sortedBy { it.startMs }.distinctBy { it.startMs }
        return sorted.mapIndexed { i, t -> CueSlice(sheet, t, sorted.size, t.startMs, sorted.getOrNull(i + 1)?.startMs) }
    }

    /** The file's own tags, overridden by what the sheet says about this track. [fileDurationMs] ≤ 0 if unknown. */
    fun trackMetadata(file: AudioMetadata, slice: CueSlice, fileDurationMs: Long): AudioMetadata {
        val sheet = slice.sheet
        val t = slice.track
        val end = slice.endMs ?: fileDurationMs.takeIf { it > 0 }
        val duration = end?.let { (it - slice.startMs).coerceAtLeast(0) } ?: 0L
        val performer = t.performer ?: sheet.performer
        val rg = ReplayGain(
            trackGainDb = t.trackGainDb,
            trackPeak = t.trackPeak,
            albumGainDb = sheet.albumGainDb ?: file.replayGain?.albumGainDb,
            albumPeak = sheet.albumPeak ?: file.replayGain?.albumPeak,
        ).takeIf { it.trackGainDb != null || it.albumGainDb != null }
        return file.copy(
            title = t.title?.takeIf { it.isNotBlank() } ?: "Track %02d".format(t.number),
            artists = performer?.let { listOf(it) } ?: file.artists,
            albumArtists = sheet.performer?.let { listOf(it) } ?: file.albumArtists,
            album = sheet.title?.takeIf { it.isNotBlank() } ?: file.album,
            genres = sheet.genre?.let { listOf(it) } ?: file.genres,
            composers = (t.songwriter ?: sheet.songwriter)?.let { listOf(it) } ?: file.composers,
            date = sheet.date ?: file.date,
            trackNumber = t.number,
            trackTotal = slice.trackTotal,
            discNumber = sheet.discNumber ?: file.discNumber,
            titleSort = null,
            artistSort = null,
            // Embedded lyrics and the sheet belong to the whole file, not to this track.
            lyrics = null,
            cueSheet = null,
            replayGain = rg ?: file.replayGain?.let { ReplayGain(null, null, it.albumGainDb ?: it.trackGainDb, it.albumPeak ?: it.trackPeak) },
            audio = file.audio?.copy(durationMs = duration),
        )
    }
}

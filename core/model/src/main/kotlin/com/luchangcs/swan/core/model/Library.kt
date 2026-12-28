package com.luchangcs.swan.core.model

/** A song as shown in lists and queued for playback. */
data class Song(
    val id: Long,
    val path: String,
    /** content:// URI when known (MediaStore), otherwise a file:// URI. */
    val uri: String,
    val title: String,
    val artist: String,
    val album: String?,
    val albumId: Long?,
    val albumArtist: String?,
    val durationMs: Long,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    val genre: String?,
    val format: String,
    val sampleRate: Int?,
    val bitDepth: Int?,
    val bitrate: Int?,
    val lossless: Boolean,
    val hasArt: Boolean,
    val addedAt: Long,
    val folder: String,
    val sortBucket: String,
    /** CUE tracks share one audio file: the slice [startMs, endMs) of [path] (endMs null = to the end). */
    val startMs: Long = 0,
    val endMs: Long? = null,
) {
    val isCueTrack: Boolean get() = startMs > 0 || endMs != null
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int?,
    val songCount: Int,
    val durationMs: Long,
    /** Artwork of a song representing the album. */
    val cover: ArtworkRef?,
    val sortBucket: String,
)

data class Artist(
    val id: Long,
    val name: String,
    val songCount: Int,
    val albumCount: Int,
    val cover: ArtworkRef?,
    val sortBucket: String,
)

data class Genre(val id: Long, val name: String, val songCount: Int, val cover: ArtworkRef?, val sortBucket: String)

data class Folder(val path: String, val name: String, val songCount: Int, val cover: ArtworkRef?)

enum class ArtistRole { ARTIST, ALBUM_ARTIST, COMPOSER, LYRICIST }

enum class SortDirection { ASCENDING, DESCENDING }

enum class SongSortField { TITLE, ARTIST, ALBUM, YEAR, DURATION, DATE_ADDED, PLAY_COUNT, LAST_PLAYED, TRACK }
enum class AlbumSortField { TITLE, ARTIST, YEAR, SONG_COUNT, PLAY_COUNT, DATE_ADDED }
enum class ArtistSortField { NAME, SONG_COUNT, ALBUM_COUNT, PLAY_COUNT }

data class SongSort(val field: SongSortField = SongSortField.TITLE, val direction: SortDirection = SortDirection.ASCENDING)
data class AlbumSort(val field: AlbumSortField = AlbumSortField.TITLE, val direction: SortDirection = SortDirection.ASCENDING)
data class ArtistSort(val field: ArtistSortField = ArtistSortField.NAME, val direction: SortDirection = SortDirection.ASCENDING)

/** Progress of a library scan. */
sealed interface ScanState {
    data object Idle : ScanState
    data class Running(val processed: Int, val total: Int, val current: String?) : ScanState
    /**
     * @param held songs whose files disappeared in such numbers that they were kept until the user confirms
     *   (a folder unplugged, renamed outside Swan, or deleted on purpose).
     */
    /**
     * [firstScan]: the library was empty before (the first scan isn't "new songs"). [at]: when it ended, so two scans
     * that found nothing are still two results (a pull to refresh waits for a new one).
     */
    /** [rebuilt]: every song was read again (a forced rescan), not only the changed files. */
    data class Finished(val added: Int, val updated: Int, val removed: Int, val total: Int, val durationMs: Long, val held: Int = 0, val firstScan: Boolean = false, val rebuilt: Boolean = false, val at: Long = System.nanoTime()) : ScanState
    data class Failed(val message: String, val at: Long = System.nanoTime()) : ScanState
    /** The library wasn't touched: Swan can't read shared storage (the permission was revoked). */
    data object NoPermission : ScanState
}

/**
 * Reference to artwork loaded by the image loader: a song's embedded picture or folder image, or, when [isImage],
 * [path] is an image file itself (custom playlist covers).
 */
data class ArtworkRef(val songId: Long, val path: String, val uri: String, val isImage: Boolean = false)

val Song.artwork: ArtworkRef get() = ArtworkRef(id, path, uri)

data class Playlist(
    val id: Long,
    val name: String,
    val songCount: Int,
    val durationMs: Long,
    val cover: ArtworkRef?,
    val smart: Boolean,
    val updatedAt: Long,
)

/** A song inside a playlist; [entryId] identifies duplicates and is negative for smart playlists. */
data class PlaylistSong(val entryId: Long, val song: Song)

/** Listening history of one song, for the song info sheet. */
data class SongPlayStats(
    val playCount: Int,
    val skipCount: Int,
    val totalPlayedMs: Long,
    val firstPlayedAt: Long?,
    val lastPlayedAt: Long?,
    /** Counted plays per calendar month, oldest first; the last entry is the current month. */
    val monthlyPlays: List<Int>,
    /** Epoch millis of the first day of the first month in [monthlyPlays]. */
    val firstMonthStart: Long,
    /** Counted plays per hour of the day (0–23, local time). */
    val hourlyPlays: List<Int>,
    /** 1 = the user's most played song; null when never played. */
    val rank: Int?,
    /** Counted plays per weekday, Monday first. */
    val weekdayPlays: List<Int> = List(7) { 0 },
    /** How much of the song is heard on average, in percent; null without plays. */
    val completion: Int? = null,
    /** The latest plays and skips, newest first. */
    val recent: List<SongPlayEvent> = emptyList(),
) {
    companion object {
        val EMPTY = SongPlayStats(0, 0, 0, null, null, List(12) { 0 }, 0, List(24) { 0 }, null)
    }
}

data class SongPlayEvent(val startedAt: Long, val skipped: Boolean)

package com.luchangcs.swan.core.database.dao

import androidx.room.Embedded

internal const val SONG_COLUMNS = """
    SELECT s.id, s.path, s.mediaStoreId, s.folder, s.title, s.titleKey, s.titleBucket, s.artistText, s.artistKey,
           s.albumArtistText, s.album, s.albumKey, s.albumId, s.genreText, s.year, s.trackNumber, s.discNumber,
           s.durationMs, s.format, s.sampleRate, s.bitDepth, s.bitrate, s.lossless, s.hasArt, s.addedAt, s.searchText,
           s.startMs, s.endMs,
           st.playCount AS playCount, st.lastPlayedAt AS lastPlayedAt,
           (f.songId IS NOT NULL) AS favorite
"""

// Hidden songs are left out of every list built on this.
internal const val SONG_FROM = """
    FROM (SELECT * FROM songs WHERE hidden = 0) s
    LEFT JOIN song_stats st ON st.songId = s.id
    LEFT JOIN favorites f ON f.songId = s.id
"""

internal const val SONG_ROW = SONG_COLUMNS + SONG_FROM

/** Lightweight projections used by lists. */
data class SongRow(
    val id: Long,
    val path: String,
    val mediaStoreId: Long?,
    val folder: String,
    val title: String,
    val titleKey: String,
    val titleBucket: String,
    val artistText: String,
    val artistKey: String,
    val albumArtistText: String?,
    val album: String?,
    val albumKey: String?,
    val albumId: Long?,
    val genreText: String?,
    val year: Int?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val durationMs: Long,
    val format: String,
    val sampleRate: Int?,
    val bitDepth: Int?,
    val bitrate: Int?,
    val lossless: Boolean,
    val hasArt: Boolean,
    val addedAt: Long,
    val searchText: String,
    val startMs: Long = 0,
    val endMs: Long? = null,
    val playCount: Int?,
    val lastPlayedAt: Long?,
    val favorite: Boolean,
)

data class AlbumRow(
    val id: Long,
    val title: String,
    val artistText: String,
    val year: Int?,
    val bucket: String,
    val sortKey: String,
    val artistKey: String,
    val searchText: String,
    val songCount: Int,
    val durationMs: Long,
    val coverSongId: Long?,
    val addedAt: Long,
    val playCount: Int?,
    val coverPath: String?,
    val coverMediaStoreId: Long?,
)

data class ArtistRow(
    val id: Long,
    val name: String,
    val bucket: String,
    val sortKey: String,
    val searchText: String,
    val songCount: Int,
    val albumCount: Int,
    val coverSongId: Long?,
    val playCount: Int?,
    val coverPath: String?,
    val coverMediaStoreId: Long?,
)

data class GenreRow(val id: Long, val name: String, val bucket: String, val sortKey: String, val songCount: Int, val coverSongId: Long?, val coverPath: String?, val coverMediaStoreId: Long?)

data class FolderRow(val folder: String, val songCount: Int, val coverSongId: Long?, val coverPath: String?, val coverMediaStoreId: Long?)

data class ScanIndexRow(val id: Long, val path: String, val size: Long, val modifiedAt: Long, val durationMs: Long, val startMs: Long, val cue: String?, val mediaStoreId: Long? = null)

data class PlaylistRow(
    val id: Long,
    val name: String,
    val sortKey: String,
    val bucket: String,
    val createdAt: Long,
    val updatedAt: Long,
    val smartRules: String?,
    val coverFile: String?,
    val songCount: Int,
    val durationMs: Long,
    val coverSongId: Long?,
    val coverPath: String?,
    val coverMediaStoreId: Long?,
)

data class PlaylistSongRow(
    val entryId: Long,
    val position: Int,
    @Embedded val song: SongRow,
)

data class AlbumPlayedRow(val albumId: Long, val playedAt: Long)

data class StaleLyricsRow(val songId: Long, val modifiedAt: Long)

data class LyricsHitRow(val songId: Long, val text: String)

/** A hidden song, for the list in Settings. */
data class HiddenSongRow(val path: String, val title: String, val artistText: String)

/** A song's file and artists, for regrouping albums after a scan. */
data class AlbumSongPathRow(
    val id: Long,
    val albumId: Long,
    val path: String,
    val artistText: String,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
)

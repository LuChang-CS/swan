package com.luchangcs.swan.core.database.dao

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

data class ScanIndexRow(val id: Long, val path: String, val size: Long, val modifiedAt: Long)

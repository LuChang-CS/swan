package com.luchangcs.swan.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    indices = [Index(value = ["path", "startMs"], unique = true), Index("albumId"), Index("titleKey"), Index("folder"), Index("addedAt")],
)
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val mediaStoreId: Long?,
    val folder: String,
    val size: Long,
    /** File modification time (ms) used for incremental scans. */
    val modifiedAt: Long,
    val addedAt: Long,
    val title: String,
    val titleKey: String,
    val titleBucket: String,
    /** User-entered pronunciation / sort name (polyphone fix); null = automatic. */
    val titleSortOverride: String? = null,
    val titleSortTag: String?,
    val artistText: String,
    val artistKey: String,
    val artistSortTag: String?,
    val albumArtistText: String?,
    val album: String?,
    val albumKey: String?,
    val albumSortTag: String?,
    val albumId: Long?,
    val genreText: String?,
    val composerText: String?,
    val lyricistText: String?,
    val year: Int?,
    val date: String?,
    val trackNumber: Int?,
    val trackTotal: Int?,
    val discNumber: Int?,
    val discTotal: Int?,
    val durationMs: Long,
    val format: String,
    val sampleRate: Int?,
    val bitDepth: Int?,
    val channels: Int?,
    val bitrate: Int?,
    val lossless: Boolean,
    val trackGain: Float?,
    val trackPeak: Float?,
    val albumGain: Float?,
    val albumPeak: Float?,
    val hasArt: Boolean,
    val hasEmbeddedLyrics: Boolean,
    val comment: String?,
    /** Lower-case original text + compact pinyin + initials of title, artists and album. */
    val searchText: String,
    /** CUE tracks: where this song starts in [path] (0 for ordinary songs) … */
    @ColumnInfo(defaultValue = "0") val startMs: Long = 0,
    /** … and where it ends (null = end of file). */
    val endMs: Long? = null,
    /** Where the CUE track came from: the .cue path, [CUE_EMBEDDED], or null for ordinary songs. */
    val cue: String? = null,
    /** Hidden by the user: left out of every list but kept with its favorites, playlist entries and statistics. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
) {
    companion object {
        const val CUE_EMBEDDED = "embedded"
    }
}

@Entity(tableName = "artists", indices = [Index("nameKey", unique = true), Index("sortKey")])
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Case-folded name used to merge spellings like "BEYOND" / "Beyond". */
    val nameKey: String,
    val sortKey: String,
    val bucket: String,
    val searchText: String,
    val sortOverride: String? = null,
)

@Entity(
    tableName = "song_artists",
    primaryKeys = ["songId", "artistId", "role"],
    indices = [Index("artistId"), Index("songId")],
    foreignKeys = [
        ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ArtistEntity::class, parentColumns = ["id"], childColumns = ["artistId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SongArtistEntity(
    val songId: Long,
    val artistId: Long,
    /** [com.luchangcs.swan.core.model.ArtistRole] ordinal. */
    val role: Int,
    val position: Int,
)

@Entity(tableName = "albums", indices = [Index("groupKey", unique = true), Index("sortKey")])
data class AlbumEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artistText: String,
    /** Normalized "title \u0001 album artist" identity. */
    val groupKey: String,
    val sortKey: String,
    val bucket: String,
    val artistKey: String,
    val searchText: String,
    val year: Int?,
)

@Entity(
    tableName = "album_artists",
    primaryKeys = ["albumId", "artistId"],
    indices = [Index("artistId")],
    foreignKeys = [
        ForeignKey(entity = AlbumEntity::class, parentColumns = ["id"], childColumns = ["albumId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ArtistEntity::class, parentColumns = ["id"], childColumns = ["artistId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class AlbumArtistEntity(val albumId: Long, val artistId: Long, val position: Int)

@Entity(tableName = "genres", indices = [Index("nameKey", unique = true)])
data class GenreEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val nameKey: String,
    val sortKey: String,
    val bucket: String,
)

@Entity(
    tableName = "song_genres",
    primaryKeys = ["songId", "genreId"],
    indices = [Index("genreId")],
    foreignKeys = [
        ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = GenreEntity::class, parentColumns = ["id"], childColumns = ["genreId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class SongGenreEntity(val songId: Long, val genreId: Long)

@Entity(
    tableName = "favorites",
    foreignKeys = [ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE)],
)
data class FavoriteEntity(@PrimaryKey val songId: Long, val addedAt: Long)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sortKey: String,
    val bucket: String,
    val createdAt: Long,
    val updatedAt: Long,
    /** JSON rules for smart playlists; null for normal playlists. */
    val smartRules: String? = null,
    /** Song whose artwork the user picked as the cover. */
    val coverSongId: Long? = null,
    /** File name of a user-chosen cover image in `files/playlist_covers`; wins over [coverSongId]. */
    val coverFile: String? = null,
)

@Entity(
    tableName = "playlist_entries",
    indices = [Index("playlistId", "position"), Index("songId")],
    foreignKeys = [
        ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class PlaylistEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val songId: Long,
    val position: Int,
)

/**
 * One listening session of a song. Song details are copied so statistics survive file deletion.
 */
@Entity(
    tableName = "play_events",
    indices = [Index("songId"), Index("startedAt")],
    foreignKeys = [ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.SET_NULL)],
)
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: Long?,
    val title: String,
    val artistText: String,
    val album: String?,
    val startedAt: Long,
    val playedMs: Long,
    val durationMs: Long,
    /** Met the "counts as a play" rule (50% or 4 minutes). */
    val counted: Boolean,
    val skipped: Boolean,
    val source: String?,
)

@Entity(
    tableName = "song_stats",
    foreignKeys = [ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE)],
)
data class SongStatsEntity(
    @PrimaryKey val songId: Long,
    val playCount: Int,
    val skipCount: Int,
    val totalPlayedMs: Long,
    val firstPlayedAt: Long?,
    val lastPlayedAt: Long?,
)

@Entity(
    tableName = "lyrics_settings",
    foreignKeys = [ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE)],
)
data class LyricsSettingsEntity(
    @PrimaryKey val songId: Long,
    @ColumnInfo(defaultValue = "0") val offsetMs: Long = 0,
)

/** Plain text of each song's lyrics, for full-text search; [stamp] is the song's modifiedAt when indexed. */
@Entity(
    tableName = "lyrics_index",
    foreignKeys = [ForeignKey(entity = SongEntity::class, parentColumns = ["id"], childColumns = ["songId"], onDelete = ForeignKey.CASCADE)],
)
data class LyricsIndexEntity(
    @PrimaryKey val songId: Long,
    val text: String,
    val stamp: Long,
)

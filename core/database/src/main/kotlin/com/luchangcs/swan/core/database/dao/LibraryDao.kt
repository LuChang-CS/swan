package com.luchangcs.swan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.luchangcs.swan.core.database.entity.AlbumArtistEntity
import com.luchangcs.swan.core.database.entity.AlbumEntity
import com.luchangcs.swan.core.database.entity.ArtistEntity
import com.luchangcs.swan.core.database.entity.GenreEntity
import com.luchangcs.swan.core.database.entity.SongArtistEntity
import com.luchangcs.swan.core.database.entity.SongEntity
import com.luchangcs.swan.core.database.entity.SongGenreEntity
import kotlinx.coroutines.flow.Flow

private const val SONG_ROW = """
    SELECT s.id, s.path, s.mediaStoreId, s.folder, s.title, s.titleKey, s.titleBucket, s.artistText, s.artistKey,
           s.albumArtistText, s.album, s.albumKey, s.albumId, s.genreText, s.year, s.trackNumber, s.discNumber,
           s.durationMs, s.format, s.sampleRate, s.bitDepth, s.bitrate, s.lossless, s.hasArt, s.addedAt, s.searchText,
           st.playCount AS playCount, st.lastPlayedAt AS lastPlayedAt,
           (f.songId IS NOT NULL) AS favorite
    FROM songs s
    LEFT JOIN song_stats st ON st.songId = s.id
    LEFT JOIN favorites f ON f.songId = s.id
"""

@Dao
interface LibraryDao {
    // ---------- songs ----------
    @Query("$SONG_ROW ORDER BY s.titleKey")
    fun observeSongs(): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.albumId = :albumId ORDER BY s.discNumber, s.trackNumber, s.titleKey")
    fun observeAlbumSongs(albumId: Long): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.id IN (SELECT songId FROM song_artists WHERE artistId = :artistId AND role = :role) ORDER BY s.titleKey")
    fun observeArtistSongs(artistId: Long, role: Int): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.id IN (SELECT songId FROM song_genres WHERE genreId = :genreId) ORDER BY s.titleKey")
    fun observeGenreSongs(genreId: Long): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.folder = :folder ORDER BY s.titleKey")
    fun observeFolderSongs(folder: String): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE f.songId IS NOT NULL ORDER BY f.addedAt DESC")
    fun observeFavorites(): Flow<List<SongRow>>

    @Query("$SONG_ROW ORDER BY s.addedAt DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE st.playCount > 0 ORDER BY st.playCount DESC, st.lastPlayedAt DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE st.lastPlayedAt IS NOT NULL ORDER BY st.lastPlayedAt DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE st.playCount IS NULL OR st.playCount = 0 ORDER BY s.titleKey")
    fun observeNeverPlayed(): Flow<List<SongRow>>

    @Query("SELECT name FROM artists WHERE id = :id")
    suspend fun artistName(id: Long): String?

    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT a.id, a.title, a.artistText, a.year, a.bucket, a.sortKey, a.artistKey, a.searchText,
               COUNT(s.id) AS songCount, SUM(s.durationMs) AS durationMs,
               MIN(CASE WHEN s.hasArt THEN s.id END) AS coverSongId,
               MAX(s.addedAt) AS addedAt, SUM(st.playCount) AS playCount
        FROM albums a JOIN songs s ON s.albumId = a.id LEFT JOIN song_stats st ON st.songId = s.id
        WHERE a.id = :id GROUP BY a.id
        ) x LEFT JOIN songs c ON c.id = x.coverSongId
        """,
    )
    suspend fun albumRow(id: Long): AlbumRow?

    @Query("$SONG_ROW WHERE s.id IN (:ids)")
    suspend fun songsByIds(ids: List<Long>): List<SongRow>

    @Query("$SONG_ROW WHERE s.path = :path LIMIT 1")
    suspend fun songByPath(path: String): SongRow?

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun songEntity(id: Long): SongEntity?

    @Query("SELECT id, path, size, modifiedAt FROM songs")
    suspend fun scanIndex(): List<ScanIndexRow>

    @Query("SELECT COUNT(*) FROM songs")
    fun observeSongCount(): Flow<Int>

    @Insert
    suspend fun insertSong(song: SongEntity): Long

    @Update
    suspend fun updateSong(song: SongEntity)

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteSongs(ids: List<Long>)

    @Query("SELECT * FROM songs")
    suspend fun allSongEntities(): List<SongEntity>

    // ---------- artists ----------
    @Query("SELECT * FROM artists WHERE nameKey = :nameKey")
    suspend fun artistByKey(nameKey: String): ArtistEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtist(artist: ArtistEntity): Long

    @Update
    suspend fun updateArtist(artist: ArtistEntity)

    @Query("SELECT * FROM artists")
    suspend fun allArtists(): List<ArtistEntity>

    @Query("DELETE FROM song_artists WHERE songId = :songId")
    suspend fun clearSongArtists(songId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongArtists(rows: List<SongArtistEntity>)

    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT ar.id, ar.name, ar.bucket, ar.sortKey, ar.searchText,
               COUNT(DISTINCT sa.songId) AS songCount, COUNT(DISTINCT s.albumId) AS albumCount,
               MAX(CASE WHEN s.hasArt THEN s.id END) AS coverSongId,
               SUM(st.playCount) AS playCount
        FROM artists ar
        JOIN song_artists sa ON sa.artistId = ar.id AND sa.role = :role
        JOIN songs s ON s.id = sa.songId
        LEFT JOIN song_stats st ON st.songId = s.id
        GROUP BY ar.id
        ) x LEFT JOIN songs c ON c.id = x.coverSongId
        ORDER BY x.sortKey
        """,
    )
    fun observeArtists(role: Int): Flow<List<ArtistRow>>

    @Query("DELETE FROM artists WHERE id NOT IN (SELECT artistId FROM song_artists) AND id NOT IN (SELECT artistId FROM album_artists)")
    suspend fun deleteOrphanArtists()

    // ---------- albums ----------
    @Query("SELECT * FROM albums WHERE groupKey = :groupKey")
    suspend fun albumByKey(groupKey: String): AlbumEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbum(album: AlbumEntity): Long

    @Update
    suspend fun updateAlbum(album: AlbumEntity)

    @Query("SELECT * FROM albums")
    suspend fun allAlbums(): List<AlbumEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbumArtists(rows: List<AlbumArtistEntity>)

    @Query("DELETE FROM album_artists WHERE albumId = :albumId")
    suspend fun clearAlbumArtists(albumId: Long)

    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT a.id, a.title, a.artistText, a.year, a.bucket, a.sortKey, a.artistKey, a.searchText,
               COUNT(s.id) AS songCount, SUM(s.durationMs) AS durationMs,
               MIN(CASE WHEN s.hasArt THEN s.id END) AS coverSongId,
               MAX(s.addedAt) AS addedAt,
               SUM(st.playCount) AS playCount
        FROM albums a
        JOIN songs s ON s.albumId = a.id
        LEFT JOIN song_stats st ON st.songId = s.id
        GROUP BY a.id
        ) x LEFT JOIN songs c ON c.id = x.coverSongId
        ORDER BY x.sortKey
        """,
    )
    fun observeAlbums(): Flow<List<AlbumRow>>

    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT a.id, a.title, a.artistText, a.year, a.bucket, a.sortKey, a.artistKey, a.searchText,
               COUNT(s.id) AS songCount, SUM(s.durationMs) AS durationMs,
               MIN(CASE WHEN s.hasArt THEN s.id END) AS coverSongId,
               MAX(s.addedAt) AS addedAt, SUM(st.playCount) AS playCount
        FROM albums a
        JOIN songs s ON s.albumId = a.id
        LEFT JOIN song_stats st ON st.songId = s.id
        WHERE a.id IN (SELECT albumId FROM album_artists WHERE artistId = :artistId)
           OR a.id IN (SELECT s2.albumId FROM songs s2 JOIN song_artists sa ON sa.songId = s2.id WHERE sa.artistId = :artistId)
        GROUP BY a.id
        ) x LEFT JOIN songs c ON c.id = x.coverSongId
        ORDER BY x.year DESC, x.sortKey
        """,
    )
    fun observeArtistAlbums(artistId: Long): Flow<List<AlbumRow>>

    @Query("DELETE FROM albums WHERE id NOT IN (SELECT DISTINCT albumId FROM songs WHERE albumId IS NOT NULL)")
    suspend fun deleteOrphanAlbums()

    // ---------- genres ----------
    @Query("SELECT * FROM genres WHERE nameKey = :nameKey")
    suspend fun genreByKey(nameKey: String): GenreEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGenre(genre: GenreEntity): Long

    @Query("DELETE FROM song_genres WHERE songId = :songId")
    suspend fun clearSongGenres(songId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongGenres(rows: List<SongGenreEntity>)

    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT g.id, g.name, g.bucket, g.sortKey, COUNT(sg.songId) AS songCount,
               MAX(CASE WHEN s.hasArt THEN s.id END) AS coverSongId
        FROM genres g JOIN song_genres sg ON sg.genreId = g.id JOIN songs s ON s.id = sg.songId
        GROUP BY g.id
        ) x LEFT JOIN songs c ON c.id = x.coverSongId ORDER BY x.sortKey
        """,
    )
    fun observeGenres(): Flow<List<GenreRow>>

    @Query("DELETE FROM genres WHERE id NOT IN (SELECT genreId FROM song_genres)")
    suspend fun deleteOrphanGenres()

    // ---------- folders ----------
    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT folder, COUNT(*) AS songCount, MAX(CASE WHEN hasArt THEN id END) AS coverSongId FROM songs GROUP BY folder
        ) x LEFT JOIN songs c ON c.id = x.coverSongId ORDER BY x.folder
        """,
    )
    fun observeFolders(): Flow<List<FolderRow>>
}

package com.luchangcs.swan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.luchangcs.swan.core.database.entity.AlbumArtistEntity
import com.luchangcs.swan.core.database.entity.AlbumEntity
import com.luchangcs.swan.core.database.entity.ArtistEntity
import com.luchangcs.swan.core.database.entity.GenreEntity
import com.luchangcs.swan.core.database.entity.LyricsIndexEntity
import com.luchangcs.swan.core.database.entity.SongArtistEntity
import com.luchangcs.swan.core.database.entity.SongEntity
import com.luchangcs.swan.core.database.entity.SongGenreEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    // ---------- songs ----------
    @Query("$SONG_ROW ORDER BY s.titleKey")
    fun observeSongs(): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.albumId = :albumId ORDER BY s.discNumber, s.trackNumber, s.titleKey")
    fun observeAlbumSongs(albumId: Long): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.id IN (SELECT songId FROM song_artists WHERE artistId = :artistId AND role = :role) ORDER BY s.titleKey")
    fun observeArtistSongs(artistId: Long, role: Int): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.id IN (SELECT songId FROM song_artists WHERE artistId = :artistId) ORDER BY s.titleKey")
    fun observeArtistSongsAnyRole(artistId: Long): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE s.id IN (SELECT songId FROM song_genres WHERE genreId = :genreId) ORDER BY s.titleKey")
    fun observeGenreSongs(genreId: Long): Flow<List<SongRow>>

    /** Songs in [folder] and all folders below it ([subfolders] = "folder/%", LIKE-escaped), in file order. */
    @Query("$SONG_ROW WHERE s.folder = :folder OR s.folder LIKE :subfolders ESCAPE '\\' ORDER BY s.folder COLLATE NOCASE, s.path COLLATE NOCASE, s.startMs")
    fun observeFolderSongs(folder: String, subfolders: String): Flow<List<SongRow>>

    /** Songs directly in [folder], in file order. */
    @Query("$SONG_ROW WHERE s.folder = :folder ORDER BY s.path COLLATE NOCASE, s.startMs")
    fun observeFolderSongsDirect(folder: String): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE f.songId IS NOT NULL ORDER BY f.addedAt DESC")
    fun observeFavorites(): Flow<List<SongRow>>

    @Query("$SONG_ROW ORDER BY s.addedAt DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE st.playCount > 0 ORDER BY st.playCount DESC, st.lastPlayedAt DESC LIMIT :limit")
    fun observeMostPlayed(limit: Int): Flow<List<SongRow>>

    @Query("$SONG_ROW WHERE st.lastPlayedAt IS NOT NULL ORDER BY st.lastPlayedAt DESC LIMIT :limit")
    fun observeRecentlyPlayed(limit: Int): Flow<List<SongRow>>

    // ---------- lyrics search index ----------

    /** Songs whose index entry is missing or older than the file; [version] changes force a full re-index. */
    @Query("SELECT s.id AS songId, s.modifiedAt + :version AS modifiedAt FROM songs s LEFT JOIN lyrics_index l ON l.songId = s.id WHERE s.hidden = 0 AND (l.songId IS NULL OR l.stamp != s.modifiedAt + :version)")
    suspend fun staleLyrics(version: Long): List<StaleLyricsRow>

    /** Marks every indexed song stale, e.g. after lyrics files may have changed without the songs changing. */
    @Query("UPDATE lyrics_index SET stamp = -1")
    suspend fun invalidateLyricsIndex()

    @Upsert
    suspend fun upsertLyrics(entries: List<LyricsIndexEntity>)

    @Query("SELECT songId, text FROM lyrics_index WHERE text LIKE '%' || :escaped || '%' ESCAPE '\\' LIMIT :limit")
    suspend fun searchLyrics(escaped: String, limit: Int): List<LyricsHitRow>

    /** Albums with at least two played songs, by the most recent play. */
    @Query(
        "SELECT s.albumId AS albumId, MAX(st.lastPlayedAt) AS playedAt FROM songs s JOIN song_stats st ON st.songId = s.id " +
            "WHERE s.hidden = 0 AND s.albumId IS NOT NULL AND st.lastPlayedAt IS NOT NULL GROUP BY s.albumId HAVING COUNT(*) >= 2 ORDER BY playedAt DESC LIMIT :limit",
    )
    fun observeRecentAlbums(limit: Int): Flow<List<AlbumPlayedRow>>

    @Query("$SONG_ROW WHERE st.playCount IS NULL OR st.playCount = 0 ORDER BY s.titleKey")
    fun observeNeverPlayed(): Flow<List<SongRow>>

    @Query("SELECT name FROM artists WHERE id = :id")
    suspend fun artistName(id: Long): String?

    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT a.id, a.title, a.artistText, a.year, a.bucket, a.sortKey, a.artistKey, a.searchText,
               COUNT(s.id) AS songCount, SUM(s.durationMs) AS durationMs,
               COALESCE(MIN(CASE WHEN s.hasArt THEN s.id END), MIN(s.id)) AS coverSongId,
               MAX(s.addedAt) AS addedAt, SUM(st.playCount) AS playCount
        FROM albums a JOIN songs s ON s.albumId = a.id AND s.hidden = 0 LEFT JOIN song_stats st ON st.songId = s.id
        WHERE a.id = :id GROUP BY a.id
        ) x LEFT JOIN songs c ON c.id = x.coverSongId
        """,
    )
    suspend fun albumRow(id: Long): AlbumRow?

    @Query("$SONG_ROW WHERE s.id IN (:ids)")
    suspend fun songsByIds(ids: List<Long>): List<SongRow>

    @Query("$SONG_ROW WHERE s.path = :path ORDER BY s.startMs LIMIT 1")
    suspend fun songByPath(path: String): SongRow?

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun songEntity(id: Long): SongEntity?

    @Query("SELECT id, path, size, modifiedAt, durationMs, startMs, cue, mediaStoreId FROM songs")
    suspend fun scanIndex(): List<ScanIndexRow>

    @Query("SELECT COUNT(*) FROM songs WHERE hidden = 0")
    fun observeSongCount(): Flow<Int>

    @Insert
    suspend fun insertSong(song: SongEntity): Long

    @Update
    suspend fun updateSong(song: SongEntity)

    @Query("UPDATE songs SET hidden = :hidden WHERE path IN (:paths)")
    suspend fun setHidden(paths: List<String>, hidden: Boolean): Int

    @Query("UPDATE songs SET hidden = 0 WHERE hidden = 1")
    suspend fun clearHidden()

    @Query("SELECT path, title, artistText FROM songs WHERE hidden = 1 ORDER BY titleKey")
    fun observeHiddenSongs(): Flow<List<HiddenSongRow>>

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteSongs(ids: List<Long>)

    @Query("SELECT * FROM songs")
    suspend fun allSongEntities(): List<SongEntity>

    // ---------- artists ----------
    @Query("SELECT * FROM artists WHERE nameKey = :nameKey")
    suspend fun artistByKey(nameKey: String): ArtistEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtist(artist: ArtistEntity): Long

    @Query("UPDATE artists SET sortKey = :sortKey, bucket = :bucket, searchText = :searchText WHERE id = :id")
    suspend fun updateArtistSort(id: Long, sortKey: String, bucket: String, searchText: String)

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
               COALESCE(MAX(CASE WHEN s.hasArt THEN s.id END), MAX(s.id)) AS coverSongId,
               SUM(st.playCount) AS playCount
        FROM artists ar
        JOIN song_artists sa ON sa.artistId = ar.id AND sa.role = :role
        JOIN songs s ON s.id = sa.songId AND s.hidden = 0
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

    @Query("UPDATE albums SET sortKey = :sortKey, bucket = :bucket, artistKey = :artistKey, searchText = :searchText WHERE id = :id")
    suspend fun updateAlbumSort(id: Long, sortKey: String, bucket: String, artistKey: String, searchText: String)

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
               COALESCE(MIN(CASE WHEN s.hasArt THEN s.id END), MIN(s.id)) AS coverSongId,
               MAX(s.addedAt) AS addedAt,
               SUM(st.playCount) AS playCount
        FROM albums a
        JOIN songs s ON s.albumId = a.id AND s.hidden = 0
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
               COALESCE(MIN(CASE WHEN s.hasArt THEN s.id END), MIN(s.id)) AS coverSongId,
               MAX(s.addedAt) AS addedAt, SUM(st.playCount) AS playCount
        FROM albums a
        JOIN songs s ON s.albumId = a.id AND s.hidden = 0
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

    @Query("SELECT id, albumId, path, artistText, trackNumber, discNumber, year FROM songs WHERE albumId IN (:albumIds)")
    suspend fun albumSongPaths(albumIds: List<Long>): List<AlbumSongPathRow>

    @Query("UPDATE songs SET albumId = :to WHERE id IN (:songIds)")
    suspend fun moveSongsToAlbum(songIds: List<Long>, to: Long)

    @Query("UPDATE songs SET albumId = :to WHERE albumId = :from")
    suspend fun moveAlbumSongs(from: Long, to: Long)

    // ---------- genres ----------
    @Query("SELECT * FROM genres WHERE nameKey = :nameKey")
    suspend fun genreByKey(nameKey: String): GenreEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGenre(genre: GenreEntity): Long

    @Query("UPDATE genres SET sortKey = :sortKey, bucket = :bucket WHERE id = :id")
    suspend fun updateGenreSort(id: Long, sortKey: String, bucket: String)

    @Query("DELETE FROM song_genres WHERE songId = :songId")
    suspend fun clearSongGenres(songId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongGenres(rows: List<SongGenreEntity>)

    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
        SELECT g.id, g.name, g.bucket, g.sortKey, COUNT(sg.songId) AS songCount,
               COALESCE(MAX(CASE WHEN s.hasArt THEN s.id END), MAX(s.id)) AS coverSongId
        FROM genres g JOIN song_genres sg ON sg.genreId = g.id JOIN songs s ON s.id = sg.songId AND s.hidden = 0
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
        SELECT folder, COUNT(*) AS songCount, COALESCE(MAX(CASE WHEN hasArt THEN id END), MAX(id)) AS coverSongId FROM songs WHERE hidden = 0 GROUP BY folder
        ) x LEFT JOIN songs c ON c.id = x.coverSongId ORDER BY x.folder
        """,
    )
    fun observeFolders(): Flow<List<FolderRow>>
}

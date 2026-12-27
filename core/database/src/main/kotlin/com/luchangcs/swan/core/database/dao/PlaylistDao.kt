package com.luchangcs.swan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.luchangcs.swan.core.database.entity.PlaylistEntity
import com.luchangcs.swan.core.database.entity.PlaylistEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT x.*, c.path AS coverPath, c.mediaStoreId AS coverMediaStoreId FROM (
            SELECT p.id, p.name, p.sortKey, p.bucket, p.createdAt, p.updatedAt, p.smartRules, p.coverFile,
                   COUNT(s.id) AS songCount, COALESCE(SUM(s.durationMs), 0) AS durationMs,
                   COALESCE(
                       (SELECT s3.id FROM songs s3 WHERE s3.id = p.coverSongId),
                       (SELECT e2.songId FROM playlist_entries e2 JOIN songs s2 ON s2.id = e2.songId AND s2.hidden = 0
                        WHERE e2.playlistId = p.id ORDER BY s2.hasArt DESC, e2.position LIMIT 1)
                   ) AS coverSongId
            FROM playlists p
            LEFT JOIN playlist_entries e ON e.playlistId = p.id
            LEFT JOIN songs s ON s.id = e.songId AND s.hidden = 0
            GROUP BY p.id
        ) x LEFT JOIN songs c ON c.id = x.coverSongId
        ORDER BY x.sortKey
        """,
    )
    fun observePlaylists(): Flow<List<PlaylistRow>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observePlaylist(id: Long): Flow<PlaylistEntity?>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun playlist(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists ORDER BY sortKey")
    suspend fun allPlaylists(): List<PlaylistEntity>

    @Insert
    suspend fun insert(playlist: PlaylistEntity): Long

    @Update
    suspend fun update(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE playlists SET sortKey = :sortKey, bucket = :bucket WHERE id = :id")
    suspend fun setSort(id: Long, sortKey: String, bucket: String)

    @Query("UPDATE playlists SET coverSongId = :songId, coverFile = :file WHERE id = :id")
    suspend fun setCover(id: Long, songId: Long?, file: String?)

    @Query("UPDATE playlists SET updatedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("$SONG_COLUMNS, e.id AS entryId, e.position AS position $SONG_FROM JOIN playlist_entries e ON e.songId = s.id WHERE e.playlistId = :id ORDER BY e.position, e.id")
    fun observeEntries(id: Long): Flow<List<PlaylistSongRow>>

    @Query("$SONG_COLUMNS, e.id AS entryId, e.position AS position $SONG_FROM JOIN playlist_entries e ON e.songId = s.id WHERE e.playlistId = :id ORDER BY e.position, e.id")
    suspend fun entries(id: Long): List<PlaylistSongRow>

    @Query("SELECT id FROM playlist_entries WHERE playlistId = :id ORDER BY position, id")
    suspend fun entryIds(id: Long): List<Long>

    @Query("SELECT songId FROM playlist_entries WHERE playlistId = :id")
    suspend fun songIds(id: Long): List<Long>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_entries WHERE playlistId = :id")
    suspend fun maxPosition(id: Long): Int

    @Insert
    suspend fun insertEntries(entries: List<PlaylistEntryEntity>)

    @Query("SELECT * FROM playlist_entries WHERE id IN (:ids)")
    suspend fun entriesByIds(ids: List<Long>): List<PlaylistEntryEntity>

    @Query("SELECT id FROM songs WHERE id IN (:ids)")
    suspend fun existingSongIds(ids: List<Long>): List<Long>

    @Query("DELETE FROM playlist_entries WHERE id IN (:ids)")
    suspend fun deleteEntries(ids: List<Long>)

    @Query("UPDATE playlist_entries SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("SELECT * FROM playlist_entries ORDER BY playlistId, position")
    suspend fun allEntries(): List<PlaylistEntryEntity>

    @Query("DELETE FROM playlists")
    suspend fun clearAll()

    @Query("SELECT playlistId FROM playlist_entries WHERE songId = :songId")
    fun observePlaylistsContaining(songId: Long): Flow<List<Long>>
}

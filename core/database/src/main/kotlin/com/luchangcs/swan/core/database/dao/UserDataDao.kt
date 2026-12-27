package com.luchangcs.swan.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.luchangcs.swan.core.database.entity.FavoriteEntity
import com.luchangcs.swan.core.database.entity.LyricsSettingsEntity
import com.luchangcs.swan.core.database.entity.PlayEventEntity
import com.luchangcs.swan.core.database.entity.SongStatsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDataDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songId = :songId")
    suspend fun removeFavorite(songId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songId = :songId)")
    fun observeIsFavorite(songId: Long): Flow<Boolean>

    @Insert
    suspend fun insertPlayEvent(event: PlayEventEntity): Long

    @Query("SELECT * FROM song_stats WHERE songId = :songId")
    suspend fun stats(songId: Long): SongStatsEntity?

    @Upsert
    suspend fun upsertStats(stats: SongStatsEntity)

    @Query("SELECT * FROM song_stats WHERE songId = :songId")
    fun observeStats(songId: Long): Flow<SongStatsEntity?>

    @Query("SELECT * FROM play_events WHERE songId = :songId ORDER BY startedAt")
    fun observeSongEvents(songId: Long): Flow<List<PlayEventEntity>>

    /** 1-based position of a play count among all songs (ties share a rank). */
    @Query("SELECT COUNT(*) + 1 FROM song_stats WHERE playCount > :playCount")
    suspend fun rankFor(playCount: Int): Int

    @Query("SELECT * FROM play_events WHERE startedAt >= :from AND startedAt < :to ORDER BY startedAt")
    fun observeEvents(from: Long, to: Long): Flow<List<PlayEventEntity>>

    @Query("SELECT COUNT(*) FROM favorites")
    fun observeFavoriteCount(): Flow<Int>

    @Query("SELECT id FROM songs WHERE hidden = 0 AND lossless = 1 AND (sampleRate > 48000 OR bitDepth > 16)")
    fun observeHiResSongIds(): Flow<List<Long>>

    // ---------- backup ----------
    @Query("SELECT * FROM favorites") suspend fun allFavorites(): List<FavoriteEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertFavorites(list: List<FavoriteEntity>)
    @Query("DELETE FROM favorites") suspend fun clearFavorites()
    @Query("SELECT * FROM play_events ORDER BY startedAt") suspend fun allEvents(): List<PlayEventEntity>
    @Insert suspend fun insertEvents(list: List<PlayEventEntity>)
    @Query("DELETE FROM play_events") suspend fun clearEvents()
    @Query("SELECT * FROM play_events WHERE startedAt >= :from") suspend fun eventsSince(from: Long): List<PlayEventEntity>
    @Query("DELETE FROM play_events WHERE startedAt >= :from") suspend fun deleteEventsSince(from: Long)
    @Query("SELECT MIN(startedAt) FROM play_events WHERE songId = :songId") suspend fun firstPlay(songId: Long): Long?
    @Query("SELECT MAX(startedAt) FROM play_events WHERE songId = :songId AND counted = 1") suspend fun lastCountedPlay(songId: Long): Long?
    @Query("DELETE FROM song_stats WHERE songId = :songId") suspend fun deleteStats(songId: Long)
    @Query("SELECT * FROM song_stats") suspend fun allStats(): List<SongStatsEntity>
    @Upsert suspend fun upsertStatsList(list: List<SongStatsEntity>)
    @Query("DELETE FROM song_stats") suspend fun clearStats()
    @Query("SELECT * FROM lyrics_settings") suspend fun allLyricsSettings(): List<LyricsSettingsEntity>
    @Upsert suspend fun upsertLyricsSettingsList(list: List<LyricsSettingsEntity>)
    @Query("DELETE FROM lyrics_settings") suspend fun clearLyricsSettings()

    @Query("SELECT * FROM lyrics_settings WHERE songId = :songId")
    fun observeLyricsSettings(songId: Long): Flow<LyricsSettingsEntity?>

    @Upsert
    suspend fun upsertLyricsSettings(settings: LyricsSettingsEntity)
}

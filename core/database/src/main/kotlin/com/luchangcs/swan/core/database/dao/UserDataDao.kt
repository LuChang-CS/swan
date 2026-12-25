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

    @Query("SELECT * FROM play_events WHERE startedAt >= :from AND startedAt < :to ORDER BY startedAt")
    fun observeEvents(from: Long, to: Long): Flow<List<PlayEventEntity>>

    @Query("SELECT COUNT(*) FROM favorites")
    fun observeFavoriteCount(): Flow<Int>

    @Query("SELECT id FROM songs WHERE lossless = 1 AND (sampleRate > 48000 OR bitDepth > 16)")
    fun observeHiResSongIds(): Flow<List<Long>>

    @Query("SELECT * FROM lyrics_settings WHERE songId = :songId")
    fun observeLyricsSettings(songId: Long): Flow<LyricsSettingsEntity?>

    @Upsert
    suspend fun upsertLyricsSettings(settings: LyricsSettingsEntity)
}

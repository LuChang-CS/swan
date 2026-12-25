package com.luchangcs.swan.core.data.repository

import androidx.room.withTransaction
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.entity.PlayEventEntity
import com.luchangcs.swan.core.database.entity.SongStatsEntity
import com.luchangcs.swan.core.model.Song
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StatsRepository @Inject constructor(private val db: SwanDatabase) {
    private val dao = db.userDataDao()

    /**
     * Records one listening session. A play "counts" when at least half of the song or 4 minutes were heard
     * (Last.fm rule); a session shorter than [SKIP_THRESHOLD_MS] that did not reach the end is a skip.
     */
    suspend fun recordPlay(song: Song, startedAt: Long, playedMs: Long, reachedEnd: Boolean, source: String?) {
        if (playedMs < MIN_RECORD_MS) return
        val counted = countsAsPlay(playedMs, song.durationMs)
        val skipped = !counted && !reachedEnd && playedMs < SKIP_THRESHOLD_MS
        db.withTransaction {
            dao.insertPlayEvent(
                PlayEventEntity(
                    songId = song.id, title = song.title, artistText = song.artist, album = song.album,
                    startedAt = startedAt, playedMs = playedMs, durationMs = song.durationMs,
                    counted = counted, skipped = skipped, source = source,
                ),
            )
            val old = dao.stats(song.id)
            dao.upsertStats(
                SongStatsEntity(
                    songId = song.id,
                    playCount = (old?.playCount ?: 0) + if (counted) 1 else 0,
                    skipCount = (old?.skipCount ?: 0) + if (skipped) 1 else 0,
                    totalPlayedMs = (old?.totalPlayedMs ?: 0) + playedMs,
                    firstPlayedAt = old?.firstPlayedAt ?: startedAt,
                    lastPlayedAt = if (counted) startedAt else old?.lastPlayedAt,
                ),
            )
        }
    }

    companion object {
        const val MIN_RECORD_MS = 3_000L
        const val SKIP_THRESHOLD_MS = 30_000L
        private const val FOUR_MINUTES = 4 * 60_000L

        fun countsAsPlay(playedMs: Long, durationMs: Long): Boolean =
            playedMs >= FOUR_MINUTES || (durationMs > 0 && playedMs * 2 >= durationMs)
    }
}

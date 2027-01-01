package com.luchangcs.swan.core.data.repository

import androidx.room.withTransaction
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.entity.PlayEventEntity
import com.luchangcs.swan.core.database.entity.SongStatsEntity
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.SongPlayStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StatsRepository @Inject constructor(private val db: SwanDatabase) {
    private val dao = db.userDataDao()

    /** Forgets all listening history and per-song statistics (favorites and playlists are untouched). */
    suspend fun clearHistory() = db.withTransaction {
        dao.clearEvents()
        dao.clearStats()
    }

    /**
     * Forgets the listening history of [range] (this week, month, year or everything): its plays are deleted and taken
     * off the songs' play counts, listening time and first / last played dates.
     */
    suspend fun clearHistory(range: StatsRange, now: Long = System.currentTimeMillis()) {
        if (range == StatsRange.ALL) return clearHistory()
        val from = StatsCalculator.rangeStart(range, now)
        db.withTransaction {
            val removed = dao.eventsSince(from)
            dao.deleteEventsSince(from)
            removed.filter { it.songId != null }.groupBy { it.songId!! }.forEach { (songId, events) ->
                val old = dao.stats(songId) ?: return@forEach
                val plays = (old.playCount - events.count { it.counted }).coerceAtLeast(0)
                val first = dao.firstPlay(songId)
                if (first == null) {
                    dao.deleteStats(songId)
                } else {
                    dao.upsertStats(
                        old.copy(
                            playCount = plays,
                            skipCount = (old.skipCount - events.count { it.skipped }).coerceAtLeast(0),
                            totalPlayedMs = (old.totalPlayedMs - events.sumOf { it.playedMs }).coerceAtLeast(0),
                            firstPlayedAt = first,
                            lastPlayedAt = dao.lastCountedPlay(songId),
                        ),
                    )
                }
            }
        }
    }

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

    /** Listening history of one song for the song info sheet. */
    fun songStats(songId: Long): Flow<SongPlayStats> =
        combine(dao.observeStats(songId), dao.observeSongEvents(songId)) { stats, events -> stats to events }
            .map { (stats, events) ->
                SongStats.build(
                    plays = events.map { SongPlay(it.startedAt, it.counted, it.skipped, it.playedMs, it.durationMs) },
                    playCount = stats?.playCount ?: 0,
                    skipCount = stats?.skipCount ?: 0,
                    totalPlayedMs = stats?.totalPlayedMs ?: 0,
                    firstPlayedAt = stats?.firstPlayedAt,
                    lastPlayedAt = stats?.lastPlayedAt,
                    rank = stats?.playCount?.takeIf { it > 0 }?.let { dao.rankFor(it) },
                    now = System.currentTimeMillis(),
                    zone = ZoneId.systemDefault(),
                )
            }

    fun summary(range: StatsRange, now: Long = System.currentTimeMillis()): Flow<StatsSummary> {
        val start = StatsCalculator.rangeStart(range, now)
        val prevStart = when (range) {
            StatsRange.ALL -> 0L
            else -> start - (now - start)
        }
        return combine(
            dao.observeEvents(start, Long.MAX_VALUE),
            dao.observeEvents(prevStart, start),
            dao.observeEvents(0, Long.MAX_VALUE),
        ) { events, previous, all ->
            StatsCalculator.summarize(range, events, if (range == StatsRange.ALL) emptyList() else previous, all, now, ZoneId.systemDefault())
        }.flowOn(Dispatchers.Default)
    }

    /** Year or month in review; [offset] 0 is the current period, 1 the previous one… */
    fun wrapped(period: WrappedPeriod, offset: Int = 0, now: Long = System.currentTimeMillis()): Flow<Wrapped> {
        val zone = ZoneId.systemDefault()
        val (from, to, label) = WrappedCalculator.bounds(period, offset, now, zone)
        return combine(dao.observeEvents(from, to), dao.observeEvents(0, Long.MAX_VALUE)) { events, all ->
            WrappedCalculator.build(period, label, events, all, zone)
        }.flowOn(Dispatchers.Default)
    }

    fun wrappedPeriods(): Flow<WrappedPeriods> =
        dao.observeEvents(0, Long.MAX_VALUE).map { WrappedCalculator.periods(it, ZoneId.systemDefault()) }.distinctUntilChanged().flowOn(Dispatchers.Default)

    fun achievements(): Flow<List<Achievement>> = combine(
        dao.observeEvents(0, Long.MAX_VALUE), dao.observeFavoriteCount(), db.playlistDao().observePlaylists(), dao.observeHiResSongIds(),
    ) { events, favorites, playlists, hiRes ->
        AchievementCalculator.compute(events, favorites, playlists.count { it.smartRules == null }, hiRes.toHashSet(), ZoneId.systemDefault())
    }.flowOn(Dispatchers.Default)

    companion object {
        const val MIN_RECORD_MS = 3_000L
        const val SKIP_THRESHOLD_MS = 30_000L
        private const val FOUR_MINUTES = 4 * 60_000L

        fun countsAsPlay(playedMs: Long, durationMs: Long): Boolean =
            playedMs >= FOUR_MINUTES || (durationMs > 0 && playedMs * 2 >= durationMs)
    }
}

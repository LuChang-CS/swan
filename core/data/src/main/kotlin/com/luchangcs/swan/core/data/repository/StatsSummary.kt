package com.luchangcs.swan.core.data.repository

import com.luchangcs.swan.core.database.entity.PlayEventEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class StatsRange { WEEK, MONTH, YEAR, ALL }

data class RankedItem(val key: String, val title: String, val subtitle: String?, val songId: Long?, val plays: Int, val playedMs: Long)

data class StatsSummary(
    val range: StatsRange,
    val totalPlayedMs: Long = 0,
    val playCount: Int = 0,
    val distinctSongs: Int = 0,
    val distinctArtists: Int = 0,
    val currentStreakDays: Int = 0,
    val previousPeriodPlayedMs: Long = 0,
    /** Played time per day for the heatmap. */
    val daily: Map<LocalDate, Long> = emptyMap(),
    /** Played time per hour of day (0..23). */
    val hourly: LongArray = LongArray(24),
    val topSongs: List<RankedItem> = emptyList(),
    val topArtists: List<RankedItem> = emptyList(),
    val topAlbums: List<RankedItem> = emptyList(),
    val skipRate: Float = 0f,
) {
    val isEmpty: Boolean get() = playCount == 0 && totalPlayedMs == 0L
}

/** Pure aggregation over play events (unit-testable). */
object StatsCalculator {
    fun rangeStart(range: StatsRange, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = when (range) {
            StatsRange.WEEK -> today.minusDays(6)
            StatsRange.MONTH -> today.withDayOfMonth(1)
            StatsRange.YEAR -> today.withDayOfYear(1)
            StatsRange.ALL -> return 0L
        }
        return start.atStartOfDay(zone).toInstant().toEpochMilli()
    }

    fun summarize(
        range: StatsRange,
        events: List<PlayEventEntity>,
        previous: List<PlayEventEntity>,
        allDays: Set<LocalDate>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): StatsSummary {
        val counted = events.filter { it.counted }
        val daily = HashMap<LocalDate, Long>()
        val hourly = LongArray(24)
        events.forEach { e ->
            val t = Instant.ofEpochMilli(e.startedAt).atZone(zone)
            daily.merge(t.toLocalDate(), e.playedMs, Long::plus)
            hourly[t.hour] += e.playedMs
        }
        fun artistsOf(e: PlayEventEntity) = e.artistText.split(" / ").map { it.trim() }.filter { it.isNotEmpty() && it != "<unknown>" }

        val topSongs = counted.groupBy { it.songId?.toString() ?: "${it.title}\u0001${it.artistText}" }
            .map { (k, list) -> RankedItem(k, list.first().title, list.first().artistText, list.first().songId, list.size, list.sumOf { it.playedMs }) }
            .sortedWith(compareByDescending<RankedItem> { it.plays }.thenByDescending { it.playedMs }).take(10)
        val topArtists = counted.flatMap { e -> artistsOf(e).map { it to e } }.groupBy({ it.first }, { it.second })
            .map { (name, list) -> RankedItem(name, name, null, list.first().songId, list.size, list.sumOf { it.playedMs }) }
            .sortedWith(compareByDescending<RankedItem> { it.plays }.thenByDescending { it.playedMs }).take(10)
        val topAlbums = counted.filter { !it.album.isNullOrBlank() }.groupBy { it.album!! }
            .map { (album, list) -> RankedItem(album, album, list.first().artistText, list.first().songId, list.size, list.sumOf { it.playedMs }) }
            .sortedWith(compareByDescending<RankedItem> { it.plays }.thenByDescending { it.playedMs }).take(10)

        return StatsSummary(
            range = range,
            totalPlayedMs = events.sumOf { it.playedMs },
            playCount = counted.size,
            distinctSongs = counted.mapNotNull { it.songId ?: it.title.hashCode().toLong() }.distinct().size,
            distinctArtists = counted.flatMap(::artistsOf).distinct().size,
            currentStreakDays = streak(allDays, Instant.ofEpochMilli(now).atZone(zone).toLocalDate()),
            previousPeriodPlayedMs = previous.sumOf { it.playedMs },
            daily = daily,
            hourly = hourly,
            topSongs = topSongs,
            topArtists = topArtists,
            topAlbums = topAlbums,
            skipRate = if (events.isEmpty()) 0f else events.count { it.skipped }.toFloat() / events.size,
        )
    }

    /** Consecutive days with listening, ending today (or yesterday if nothing was played yet today). */
    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        var d = if (today in days) today else today.minusDays(1)
        var n = 0
        while (d in days) {
            n++
            d = d.minusDays(1)
        }
        return n
    }
}

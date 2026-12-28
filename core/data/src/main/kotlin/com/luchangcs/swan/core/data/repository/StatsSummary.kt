package com.luchangcs.swan.core.data.repository

import com.luchangcs.swan.core.database.entity.PlayEventEntity
import java.time.DayOfWeek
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
    /** Full rankings (the Stats cards show the first few, top lists the rest). */
    val topSongs: List<RankedItem> = emptyList(),
    val topArtists: List<RankedItem> = emptyList(),
    val topAlbums: List<RankedItem> = emptyList(),
    val skipRate: Float = 0f,
    val insights: Insights = Insights(),
) {
    val isEmpty: Boolean get() = playCount == 0 && totalPlayedMs == 0L
}

/** Listening habits for the selected range. */
data class Insights(
    /** Share of listening time between 22:00 and 04:59. */
    val nightShare: Float = 0f,
    /** Share of listening time between 05:00 and 08:59. */
    val morningShare: Float = 0f,
    val busiestWeekday: DayOfWeek? = null,
    val activeDays: Int = 0,
    val avgActiveDayMs: Long = 0,
    val longestStreak: Int = 0,
    /** Share of counted plays that were the first time ever hearing the song. */
    val newSongsShare: Float = 0f,
    val newArtists: Int = 0,
    /** Song played the most times within a single day, with that count and day. */
    val repeatSong: RankedItem? = null,
    val repeatDay: LocalDate? = null,
    val busiestDay: LocalDate? = null,
    val busiestDayMs: Long = 0,
    val completionRate: Float = 0f,
)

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
        all: List<PlayEventEntity>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): StatsSummary {
        val allDays = all.mapTo(HashSet()) { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
        val counted = events.filter { it.counted }
        val daily = HashMap<LocalDate, Long>()
        val hourly = LongArray(24)
        events.forEach { e ->
            val t = Instant.ofEpochMilli(e.startedAt).atZone(zone)
            daily.merge(t.toLocalDate(), e.playedMs, Long::plus)
            hourly[t.hour] += e.playedMs
        }
        val topSongs = counted.groupBy { it.songId?.toString() ?: "${it.title}\u0001${it.artistText}" }
            .map { (k, list) -> RankedItem(k, list.first().title, list.first().artistText, list.first().songId, list.size, list.sumOf { it.playedMs }) }
            .sortedWith(compareByDescending<RankedItem> { it.plays }.thenByDescending { it.playedMs })
        val topArtists = counted.flatMap { e -> artistsOf(e).map { it to e } }.groupBy({ it.first }, { it.second })
            .map { (name, list) -> RankedItem(name, name, null, list.first().songId, list.size, list.sumOf { it.playedMs }) }
            .sortedWith(compareByDescending<RankedItem> { it.plays }.thenByDescending { it.playedMs })
        val topAlbums = counted.filter { !it.album.isNullOrBlank() }.groupBy { it.album!! }
            .map { (album, list) -> RankedItem(album, album, list.first().artistText, list.first().songId, list.size, list.sumOf { it.playedMs }) }
            .sortedWith(compareByDescending<RankedItem> { it.plays }.thenByDescending { it.playedMs })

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
            insights = insights(events, all, allDays, zone),
        )
    }

    fun songKey(e: PlayEventEntity) = e.songId?.toString() ?: "${e.title}\u0001${e.artistText}"

    fun artistsOf(e: PlayEventEntity) = e.artistText.split(" / ").map { it.trim() }.filter { it.isNotEmpty() && it != "<unknown>" }

    fun insights(events: List<PlayEventEntity>, all: List<PlayEventEntity>, allDays: Set<LocalDate>, zone: ZoneId): Insights {
        if (events.isEmpty()) return Insights(longestStreak = longestStreak(allDays))
        val total = events.sumOf { it.playedMs }.coerceAtLeast(1)
        var night = 0L
        var morning = 0L
        val byWeekday = HashMap<DayOfWeek, Long>()
        val byDay = HashMap<LocalDate, Long>()
        events.forEach { e ->
            val t = Instant.ofEpochMilli(e.startedAt).atZone(zone)
            if (t.hour >= 22 || t.hour < 5) night += e.playedMs
            if (t.hour in 5..8) morning += e.playedMs
            byWeekday.merge(t.dayOfWeek, e.playedMs, Long::plus)
            byDay.merge(t.toLocalDate(), e.playedMs, Long::plus)
        }
        val counted = events.filter { it.counted }
        val rangeStart = events.minOf { it.startedAt }
        val rangeEnd = events.maxOf { it.startedAt }
        val firstSeen = HashMap<String, Long>()
        val firstArtist = HashMap<String, Long>()
        all.filter { it.counted }.forEach { e ->
            firstSeen.merge(songKey(e), e.startedAt, ::minOf)
            artistsOf(e).forEach { a -> firstArtist.merge(a, e.startedAt, ::minOf) }
        }
        val newPlays = counted.count { (firstSeen[songKey(it)] ?: Long.MAX_VALUE) >= rangeStart && firstSeen[songKey(it)] == it.startedAt }
        val repeat = counted.groupBy { songKey(it) to Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
            .maxByOrNull { it.value.size }
        val busiest = byDay.maxByOrNull { it.value }
        return Insights(
            nightShare = night.toFloat() / total,
            morningShare = morning.toFloat() / total,
            busiestWeekday = byWeekday.maxByOrNull { it.value }?.key,
            activeDays = byDay.size,
            avgActiveDayMs = total / byDay.size.coerceAtLeast(1),
            longestStreak = longestStreak(allDays),
            newSongsShare = if (counted.isEmpty()) 0f else newPlays.toFloat() / counted.size,
            // First heard within the period (a past year or month must not count artists found after it).
            newArtists = firstArtist.count { it.value in rangeStart..rangeEnd },
            repeatSong = repeat?.takeIf { it.value.size >= 2 }?.value?.let { l -> RankedItem(songKey(l.first()), l.first().title, l.first().artistText, l.first().songId, l.size, l.sumOf { it.playedMs }) },
            repeatDay = repeat?.takeIf { it.value.size >= 2 }?.key?.second,
            busiestDay = busiest?.key,
            busiestDayMs = busiest?.value ?: 0,
            completionRate = counted.size.toFloat() / events.size,
        )
    }

    fun longestStreak(days: Set<LocalDate>): Int {
        var best = 0
        for (d in days) {
            if (d.minusDays(1) in days) continue
            var n = 0
            var x = d
            while (x in days) { n++; x = x.plusDays(1) }
            best = maxOf(best, n)
        }
        return best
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

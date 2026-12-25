package com.luchangcs.swan.core.data.repository

import com.luchangcs.swan.core.database.entity.PlayEventEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class WrappedPeriod { MONTH, YEAR }

enum class ListenerType { NIGHT_OWL, EARLY_BIRD, DAYTIME, EVENING }

data class Wrapped(
    val period: WrappedPeriod,
    /** "2026" or "2026-12". */
    val label: String,
    val totalMs: Long = 0,
    val plays: Int = 0,
    val distinctSongs: Int = 0,
    val distinctArtists: Int = 0,
    val newArtists: Int = 0,
    val activeDays: Int = 0,
    val longestStreak: Int = 0,
    val topSongs: List<RankedItem> = emptyList(),
    val topArtists: List<RankedItem> = emptyList(),
    val topAlbums: List<RankedItem> = emptyList(),
    val peakHour: Int = 0,
    val listenerType: ListenerType = ListenerType.EVENING,
    val busiestDay: LocalDate? = null,
    val busiestDayMs: Long = 0,
    val firstSong: RankedItem? = null,
    /** Played time per month (year) or per day (month), for the summary chart. */
    val timeline: List<Long> = emptyList(),
) {
    val isEmpty: Boolean get() = plays == 0
}

object WrappedCalculator {
    fun bounds(period: WrappedPeriod, offset: Int, now: Long, zone: ZoneId): Triple<Long, Long, String> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (period) {
            WrappedPeriod.YEAR -> {
                val year = today.year - offset
                Triple(LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(), LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(), "$year")
            }
            WrappedPeriod.MONTH -> {
                val ym = YearMonth.from(today).minusMonths(offset.toLong())
                Triple(ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), "%d-%02d".format(ym.year, ym.monthValue))
            }
        }
    }

    fun build(period: WrappedPeriod, label: String, events: List<PlayEventEntity>, all: List<PlayEventEntity>, zone: ZoneId): Wrapped {
        if (events.isEmpty()) return Wrapped(period, label)
        val summary = StatsCalculator.summarize(StatsRange.ALL, events, emptyList(), all, events.maxOf { it.startedAt }, zone)
        val days = events.mapTo(HashSet()) { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
        val hourly = summary.hourly
        val total = hourly.sum().coerceAtLeast(1)
        fun share(hours: IntRange) = hours.sumOf { hourly[it % 24] }.toFloat() / total
        val type = when {
            share(22..28) >= 0.3f -> ListenerType.NIGHT_OWL
            share(5..8) >= 0.25f -> ListenerType.EARLY_BIRD
            share(9..17) >= 0.5f -> ListenerType.DAYTIME
            else -> ListenerType.EVENING
        }
        val timeline = when (period) {
            WrappedPeriod.YEAR -> LongArray(12).also { arr -> events.forEach { arr[Instant.ofEpochMilli(it.startedAt).atZone(zone).monthValue - 1] += it.playedMs } }.toList()
            WrappedPeriod.MONTH -> {
                val first = Instant.ofEpochMilli(events.minOf { it.startedAt }).atZone(zone).toLocalDate()
                LongArray(first.lengthOfMonth()).also { arr -> events.forEach { arr[Instant.ofEpochMilli(it.startedAt).atZone(zone).dayOfMonth - 1] += it.playedMs } }.toList()
            }
        }
        val first = events.filter { it.counted }.minByOrNull { it.startedAt }
        return Wrapped(
            period = period,
            label = label,
            totalMs = summary.totalPlayedMs,
            plays = summary.playCount,
            distinctSongs = summary.distinctSongs,
            distinctArtists = summary.distinctArtists,
            newArtists = summary.insights.newArtists,
            activeDays = days.size,
            longestStreak = StatsCalculator.longestStreak(days),
            topSongs = summary.topSongs.take(5),
            topArtists = summary.topArtists.take(5),
            topAlbums = summary.topAlbums.take(3),
            peakHour = hourly.indices.maxByOrNull { hourly[it] } ?: 0,
            listenerType = type,
            busiestDay = summary.insights.busiestDay,
            busiestDayMs = summary.insights.busiestDayMs,
            firstSong = first?.let { RankedItem(StatsCalculator.songKey(it), it.title, it.artistText, it.songId, 1, it.playedMs) },
            timeline = timeline,
        )
    }
}

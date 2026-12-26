package com.luchangcs.swan.core.data.repository

import com.luchangcs.swan.core.model.SongPlayEvent
import com.luchangcs.swan.core.model.SongPlayStats
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** A play event reduced to what the song info sheet needs. */
data class SongPlay(val startedAt: Long, val counted: Boolean, val skipped: Boolean = false, val playedMs: Long = 0, val durationMs: Long = 0)

object SongStats {
    private const val RECENT = 8

    /** Builds [SongPlayStats] from one song's events and its aggregate counters. */
    fun build(
        plays: List<SongPlay>,
        playCount: Int,
        skipCount: Int,
        totalPlayedMs: Long,
        firstPlayedAt: Long?,
        lastPlayedAt: Long?,
        rank: Int?,
        now: Long,
        zone: ZoneId,
        months: Int = 12,
    ): SongPlayStats {
        val current = YearMonth.from(Instant.ofEpochMilli(now).atZone(zone))
        val first = current.minusMonths((months - 1).toLong())
        val monthly = IntArray(months)
        val hourly = IntArray(24)
        val weekday = IntArray(7)
        plays.filter { it.counted }.forEach { p ->
            val t = Instant.ofEpochMilli(p.startedAt).atZone(zone)
            hourly[t.hour]++
            weekday[t.dayOfWeek.value - 1]++
            val index = (YearMonth.from(t).let { (it.year - first.year) * 12 + (it.monthValue - first.monthValue) })
            if (index in 0 until months) monthly[index]++
        }
        return SongPlayStats(
            playCount = playCount,
            skipCount = skipCount,
            totalPlayedMs = totalPlayedMs,
            firstPlayedAt = firstPlayedAt,
            lastPlayedAt = lastPlayedAt,
            monthlyPlays = monthly.toList(),
            firstMonthStart = first.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            hourlyPlays = hourly.toList(),
            rank = rank.takeIf { playCount > 0 },
            weekdayPlays = weekday.toList(),
            completion = plays.filter { it.durationMs > 0 }.takeIf { it.isNotEmpty() }
                ?.map { (it.playedMs.toDouble() / it.durationMs).coerceIn(0.0, 1.0) }?.average()?.let { (it * 100).toInt() },
            recent = plays.filter { it.counted || it.skipped }.sortedByDescending { it.startedAt }.take(RECENT).map { SongPlayEvent(it.startedAt, it.skipped && !it.counted) },
        )
    }
}

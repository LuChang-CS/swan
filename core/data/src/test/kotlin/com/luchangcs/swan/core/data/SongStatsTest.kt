package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.repository.SongPlay
import com.luchangcs.swan.core.data.repository.SongStats
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class SongStatsTest {
    private val zone = ZoneOffset.UTC
    private fun at(y: Int, m: Int, d: Int, h: Int) = LocalDateTime.of(y, m, d, h, 0).toInstant(zone).toEpochMilli()

    @Test
    fun `buckets counted plays by month across a year boundary and by hour`() {
        val now = at(2026, 2, 10, 12)
        val plays = listOf(
            SongPlay(at(2026, 2, 1, 23), counted = true),
            SongPlay(at(2026, 1, 15, 23), counted = true),
            SongPlay(at(2025, 12, 31, 8), counted = true),
            SongPlay(at(2025, 3, 1, 8), counted = true), // first month of the 12-month window
            SongPlay(at(2025, 2, 28, 8), counted = true), // just outside the window
            SongPlay(at(2026, 2, 2, 23), counted = false), // skips don't count
        )
        val s = SongStats.build(plays, 5, 1, 1_000, plays.last().startedAt, plays.first().startedAt, 3, now, zone)

        assertThat(s.monthlyPlays).hasSize(12)
        assertThat(s.monthlyPlays.last()).isEqualTo(1)
        assertThat(s.monthlyPlays[10]).isEqualTo(1) // January 2026
        assertThat(s.monthlyPlays[9]).isEqualTo(1) // December 2025
        assertThat(s.monthlyPlays[0]).isEqualTo(1) // March 2025
        assertThat(s.monthlyPlays.sum()).isEqualTo(4)
        assertThat(s.firstMonthStart).isEqualTo(at(2025, 3, 1, 0))
        assertThat(s.hourlyPlays[23]).isEqualTo(2)
        assertThat(s.hourlyPlays[8]).isEqualTo(3)
        assertThat(s.rank).isEqualTo(3)
    }

    @Test
    fun `never played songs have no rank`() {
        val s = SongStats.build(emptyList(), 0, 0, 0, null, null, 1, at(2026, 1, 1, 0), zone)
        assertThat(s.rank).isNull()
        assertThat(s.monthlyPlays.sum()).isEqualTo(0)
    }
}

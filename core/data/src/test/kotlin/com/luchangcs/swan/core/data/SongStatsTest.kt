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
    fun `weekdays, completion and recent plays`() {
        val now = at(2026, 2, 10, 12)
        val plays = listOf(
            SongPlay(at(2026, 2, 2, 9), counted = true, playedMs = 200_000, durationMs = 200_000), // Monday
            SongPlay(at(2026, 2, 3, 9), counted = false, skipped = true, playedMs = 20_000, durationMs = 200_000), // Tuesday, skipped
            SongPlay(at(2026, 2, 8, 9), counted = true, playedMs = 180_000, durationMs = 200_000), // Sunday
            SongPlay(at(2026, 2, 9, 9), counted = false, playedMs = 1_000, durationMs = 200_000), // neither: not in the history
        )
        val s = SongStats.build(plays, 2, 1, 401_000, plays.first().startedAt, plays[2].startedAt, 1, now, zone)

        assertThat(s.weekdayPlays).containsExactly(1, 0, 0, 0, 0, 0, 1).inOrder()
        assertThat(s.completion).isEqualTo((100 + 10 + 90 + 0) / 4)
        assertThat(s.recent.map { it.startedAt }).containsExactly(plays[2].startedAt, plays[1].startedAt, plays[0].startedAt).inOrder()
        assertThat(s.recent.map { it.skipped }).containsExactly(false, true, false).inOrder()
    }

    @Test
    fun `never played songs have no rank`() {
        val s = SongStats.build(emptyList(), 0, 0, 0, null, null, 1, at(2026, 1, 1, 0), zone)
        assertThat(s.rank).isNull()
        assertThat(s.monthlyPlays.sum()).isEqualTo(0)
    }
}

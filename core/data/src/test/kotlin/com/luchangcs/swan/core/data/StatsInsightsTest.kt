package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.repository.AchievementCalculator
import com.luchangcs.swan.core.data.repository.AchievementId
import com.luchangcs.swan.core.data.repository.ListenerType
import com.luchangcs.swan.core.data.repository.StatsCalculator
import com.luchangcs.swan.core.data.repository.WrappedCalculator
import com.luchangcs.swan.core.data.repository.WrappedPeriod
import com.luchangcs.swan.core.data.repository.WrappedPeriods
import com.luchangcs.swan.core.database.entity.PlayEventEntity
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset

class StatsInsightsTest {
    private val zone = ZoneOffset.UTC

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = LocalDateTime.of(y, m, d, h, min).toInstant(zone).toEpochMilli()

    private fun play(time: Long, song: Long, artist: String = "A$song", ms: Long = 200_000, counted: Boolean = true) =
        PlayEventEntity(songId = song, title = "S$song", artistText = artist, album = "Al", startedAt = time, playedMs = ms, durationMs = 200_000, counted = counted, skipped = !counted, source = null)

    @Test fun insightsDescribeHabits() {
        val events = listOf(
            play(at(2026, 12, 21, 23), 1), play(at(2026, 12, 21, 23, 10), 1), play(at(2026, 12, 21, 23, 20), 1),
            play(at(2026, 12, 22, 1), 2, "B / C"), play(at(2026, 12, 23, 7), 3, ms = 20_000, counted = false),
        )
        val earlier = listOf(play(at(2026, 11, 1, 12), 2, "B / C"))
        val i = StatsCalculator.insights(events, earlier + events, (earlier + events).map { LocalDate.ofInstant(Instant.ofEpochMilli(it.startedAt), zone) }.toSet(), zone)
        assertThat(i.nightShare).isGreaterThan(0.9f)
        assertThat(i.busiestWeekday).isEqualTo(DayOfWeek.MONDAY)
        assertThat(i.activeDays).isEqualTo(3)
        assertThat(i.longestStreak).isEqualTo(3)
        assertThat(i.repeatSong?.songId).isEqualTo(1L)
        assertThat(i.repeatSong?.plays).isEqualTo(3)
        // Song 1 is new in this range (its first play counts as a discovery), song 2 was heard before.
        assertThat(i.newSongsShare).isWithin(0.01f).of(0.25f)
        assertThat(i.newArtists).isEqualTo(1)
        assertThat(i.completionRate).isWithin(0.01f).of(0.8f)
    }

    @Test fun newArtistsOfAPastPeriodLeaveOutLaterDiscoveries() {
        val november = listOf(play(at(2026, 11, 2, 12), 1, "Old"), play(at(2026, 11, 3, 12), 2, "Found in November"))
        val later = listOf(play(at(2026, 12, 5, 12), 3, "Found in December"))
        val i = StatsCalculator.insights(november, november + later, emptySet(), zone)
        assertThat(i.newArtists).isEqualTo(2)
    }

    @Test fun wrappedForAYear() {
        val events = (1..12).map { m -> play(at(2026, m, 3, 23), m.toLong() % 3, ms = m * 60_000L) }
        val w = WrappedCalculator.build(WrappedPeriod.YEAR, "2026", events, events, zone)
        assertThat(w.plays).isEqualTo(12)
        assertThat(w.timeline).hasSize(12)
        assertThat(w.timeline[11]).isEqualTo(12 * 60_000L)
        assertThat(w.listenerType).isEqualTo(ListenerType.NIGHT_OWL)
        assertThat(w.peakHour).isEqualTo(23)
        assertThat(w.firstSong?.songId).isEqualTo(1L)
        val (from, to, label) = WrappedCalculator.bounds(WrappedPeriod.MONTH, 1, at(2026, 1, 15, 12), zone)
        assertThat(label).isEqualTo("2025-12")
        assertThat(to - from).isEqualTo(31 * 86_400_000L)
    }

    @Test fun pastYearsAndMonthsWithPlays() {
        val events = listOf(play(at(2025, 6, 1, 12), 1), play(at(2026, 12, 20, 12), 2), play(at(2027, 1, 1, 9), 3))
        val periods = WrappedCalculator.periods(events, zone)
        assertThat(periods.years).containsExactly(2027, 2026, 2025).inOrder()
        assertThat(periods.months).containsExactly(YearMonth.of(2025, 6), YearMonth.of(2026, 12), YearMonth.of(2027, 1))
    }

    @Test fun theYearJustOverIsOfferedWhileTheNewOneHasHardlyBegun() {
        val periods = WrappedPeriods(listOf(2027, 2026), setOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1)))
        assertThat(periods.featuredOffset(WrappedPeriod.YEAR, LocalDate.of(2027, 1, 20))).isEqualTo(1)
        assertThat(periods.featuredOffset(WrappedPeriod.YEAR, LocalDate.of(2027, 2, 1))).isEqualTo(0)
        assertThat(periods.featuredOffset(WrappedPeriod.MONTH, LocalDate.of(2027, 1, 7))).isEqualTo(1)
        assertThat(periods.featuredOffset(WrappedPeriod.MONTH, LocalDate.of(2027, 1, 8))).isEqualTo(0)
        // Nothing played last year: this year it is, even in January.
        assertThat(WrappedPeriods(listOf(2027)).featuredOffset(WrappedPeriod.YEAR, LocalDate.of(2027, 1, 2))).isEqualTo(0)
    }

    @Test fun achievementsTrackProgressAndUnlockTime() {
        val events = (0 until 7).map { d -> play(at(2026, 12, 1 + d, 2), 7) } + (0 until 14).map { play(at(2026, 12, 10, 12, it), 7) }
        val list = AchievementCalculator.compute(events, favorites = 3, playlists = 5, hiResSongIds = setOf(7L), zone = zone).associateBy { it.id }
        assertThat(list.getValue(AchievementId.FIRST_PLAY).unlockedAt).isEqualTo(at(2026, 12, 1, 2))
        assertThat(list.getValue(AchievementId.STREAK_7).unlocked).isTrue()
        assertThat(list.getValue(AchievementId.STREAK_7).unlockedAt).isEqualTo(at(2026, 12, 7, 2))
        assertThat(list.getValue(AchievementId.ON_REPEAT).unlocked).isTrue()
        assertThat(list.getValue(AchievementId.NIGHT_OWL).progress).isEqualTo(7)
        assertThat(list.getValue(AchievementId.PLAYS_100).progress).isEqualTo(21)
        assertThat(list.getValue(AchievementId.CURATOR).unlocked).isTrue()
        assertThat(list.getValue(AchievementId.COLLECTOR).fraction).isWithin(0.001f).of(0.06f)
        assertThat(list.getValue(AchievementId.HI_RES).progress).isEqualTo(1)
    }
}

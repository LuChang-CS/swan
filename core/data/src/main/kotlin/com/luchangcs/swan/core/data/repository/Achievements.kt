package com.luchangcs.swan.core.data.repository

import com.luchangcs.swan.core.database.entity.PlayEventEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class AchievementId(val target: Int) {
    FIRST_PLAY(1),
    PLAYS_100(100),
    PLAYS_1000(1000),
    STREAK_7(7),
    STREAK_30(30),
    NIGHT_OWL(50),
    EARLY_BIRD(50),
    ON_REPEAT(20),
    EXPLORER(100),
    ARTISTS_50(50),
    MARATHON(180),
    FULL_MONTH(1),
    HI_RES(10),
    COLLECTOR(50),
    CURATOR(5),
}

/** [progress] is capped at the target; [unlockedAt] is known for achievements earned through listening. */
data class Achievement(val id: AchievementId, val progress: Int, val unlockedAt: Long?) {
    val unlocked: Boolean get() = progress >= id.target
    val fraction: Float get() = (progress.toFloat() / id.target).coerceIn(0f, 1f)
}

object AchievementCalculator {
    fun compute(events: List<PlayEventEntity>, favorites: Int, playlists: Int, hiResSongIds: Set<Long>, zone: ZoneId): List<Achievement> {
        val sorted = events.sortedBy { it.startedAt }
        val unlocked = HashMap<AchievementId, Long>()
        val progress = HashMap<AchievementId, Int>()
        fun reach(id: AchievementId, value: Int, at: Long) {
            if (value > (progress[id] ?: 0)) progress[id] = value
            if (value >= id.target && id !in unlocked) unlocked[id] = at
        }
        var plays = 0
        var night = 0
        var morning = 0
        val perSong = HashMap<String, Int>()
        val songs = HashSet<String>()
        val artists = HashSet<String>()
        val hiRes = HashSet<Long>()
        val dayMs = HashMap<LocalDate, Long>()
        val days = HashSet<LocalDate>()
        var streak = 0
        var lastDay: LocalDate? = null
        for (e in sorted) {
            val t = Instant.ofEpochMilli(e.startedAt).atZone(zone)
            val day = t.toLocalDate()
            if (day != lastDay) {
                streak = if (lastDay != null && lastDay.plusDays(1) == day) streak + 1 else 1
                lastDay = day
                reach(AchievementId.STREAK_7, streak, e.startedAt)
                reach(AchievementId.STREAK_30, streak, e.startedAt)
            }
            days += day
            val minutes = (dayMs.merge(day, e.playedMs, Long::plus)!! / 60_000).toInt()
            reach(AchievementId.MARATHON, minutes, e.startedAt)
            val ym = YearMonth.from(day)
            if ((1..ym.lengthOfMonth()).all { ym.atDay(it) in days }) reach(AchievementId.FULL_MONTH, 1, e.startedAt)
            if (!e.counted) continue
            plays++
            reach(AchievementId.FIRST_PLAY, plays, e.startedAt)
            reach(AchievementId.PLAYS_100, plays, e.startedAt)
            reach(AchievementId.PLAYS_1000, plays, e.startedAt)
            if (t.hour < 5) reach(AchievementId.NIGHT_OWL, ++night, e.startedAt)
            if (t.hour in 5..7) reach(AchievementId.EARLY_BIRD, ++morning, e.startedAt)
            val key = StatsCalculator.songKey(e)
            reach(AchievementId.ON_REPEAT, perSong.merge(key, 1, Int::plus)!!, e.startedAt)
            songs += key
            reach(AchievementId.EXPLORER, songs.size, e.startedAt)
            artists += StatsCalculator.artistsOf(e)
            reach(AchievementId.ARTISTS_50, artists.size, e.startedAt)
            val id = e.songId
            if (id != null && id in hiResSongIds) {
                hiRes.add(id)
                reach(AchievementId.HI_RES, hiRes.size, e.startedAt)
            }
        }
        progress[AchievementId.COLLECTOR] = favorites
        progress[AchievementId.CURATOR] = playlists
        return AchievementId.entries.map { id ->
            val p = (progress[id] ?: 0).coerceAtMost(id.target)
            Achievement(id, p, unlocked[id].takeIf { p >= id.target })
        }
    }
}

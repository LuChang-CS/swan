package com.luchangcs.swan.core.data.playlist

import com.luchangcs.swan.core.database.dao.SongRow
import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Applies [SmartRules] to the library in memory; libraries of tens of thousands of songs evaluate in milliseconds. */
internal object SmartPlaylistEvaluator {
    private const val DAY_MS = 86_400_000L

    fun evaluate(rules: SmartRules, songs: List<SongRow>, now: Long = System.currentTimeMillis(), seed: Long = 0): List<SongRow> {
        val active = rules.conditions.filter { isComplete(it) }
        val matched = if (active.isEmpty()) songs else songs.filter { row ->
            if (rules.matchAll) active.all { matches(it, row, now) } else active.any { matches(it, row, now) }
        }
        val sorted = when (rules.sort) {
            SmartSort.RANDOM -> matched.shuffled(Random(LocalDate.now(ZoneId.systemDefault()).toEpochDay() * 31 + seed))
            else -> matched.sortedWith(comparator(rules.sort)).let { if (rules.descending) it.reversed() else it }
        }
        return rules.limit?.takeIf { it > 0 }?.let { sorted.take(it) } ?: sorted
    }

    private fun isComplete(c: SmartCondition): Boolean = when (c.field.kind) {
        SmartValueKind.BOOLEAN -> true
        SmartValueKind.TEXT -> c.value.isNotBlank()
        SmartValueKind.NUMBER, SmartValueKind.DAYS -> c.value.trim().toDoubleOrNull() != null
    }

    private fun comparator(sort: SmartSort): Comparator<SongRow> = when (sort) {
        SmartSort.TITLE, SmartSort.RANDOM -> compareBy { it.titleKey }
        SmartSort.ARTIST -> compareBy({ it.artistKey }, { it.titleKey })
        SmartSort.ALBUM -> compareBy({ it.albumKey ?: "\uFFFF" }, { it.discNumber }, { it.trackNumber })
        SmartSort.YEAR -> compareBy<SongRow, Int?>(nullsLast()) { it.year }.thenBy { it.titleKey }
        SmartSort.DATE_ADDED -> compareBy { it.addedAt }
        SmartSort.PLAY_COUNT -> compareBy<SongRow> { it.playCount ?: 0 }.thenBy { it.lastPlayedAt ?: 0 }
        SmartSort.LAST_PLAYED -> compareBy { it.lastPlayedAt ?: 0 }
        SmartSort.DURATION -> compareBy { it.durationMs }
    }

    fun matches(c: SmartCondition, row: SongRow, now: Long): Boolean = when (c.field.kind) {
        SmartValueKind.TEXT -> text(c, textValues(c.field, row))
        SmartValueKind.NUMBER -> number(c, numberValue(c.field, row))
        SmartValueKind.DAYS -> days(c, dateValue(c.field, row), now)
        SmartValueKind.BOOLEAN -> boolValue(c.field, row) == (c.op != SmartOp.IS_FALSE)
    }

    /** Multi-valued fields (artists, genres) yield one value per name so "is" matches any of them. */
    private fun textValues(field: SmartField, row: SongRow): Pair<String, List<String>> {
        val whole = when (field) {
            SmartField.TITLE -> row.title
            SmartField.ARTIST -> row.artistText
            SmartField.ALBUM -> row.album.orEmpty()
            SmartField.ALBUM_ARTIST -> row.albumArtistText.orEmpty()
            SmartField.GENRE -> row.genreText.orEmpty()
            SmartField.FOLDER -> row.folder
            SmartField.FORMAT -> row.format
            else -> ""
        }
        val parts = if (field == SmartField.ARTIST || field == SmartField.GENRE || field == SmartField.ALBUM_ARTIST) whole.split(" / ") else listOf(whole)
        return fold(whole) to parts.map(::fold)
    }

    private fun text(c: SmartCondition, values: Pair<String, List<String>>): Boolean {
        val v = fold(c.value)
        val (whole, parts) = values
        return when (c.op) {
            SmartOp.CONTAINS -> whole.contains(v)
            SmartOp.NOT_CONTAINS -> !whole.contains(v)
            SmartOp.IS -> parts.any { it == v }
            SmartOp.IS_NOT -> parts.none { it == v }
            SmartOp.STARTS_WITH -> parts.any { it.startsWith(v) }
            else -> false
        }
    }

    private fun numberValue(field: SmartField, row: SongRow): Double? = when (field) {
        SmartField.YEAR -> row.year?.toDouble()
        SmartField.PLAY_COUNT -> (row.playCount ?: 0).toDouble()
        SmartField.DURATION_MINUTES -> row.durationMs / 60_000.0
        else -> null
    }

    private fun number(c: SmartCondition, value: Double?): Boolean {
        val target = c.value.trim().toDoubleOrNull() ?: return false
        value ?: return false
        return when (c.op) {
            SmartOp.EQUALS -> value == target
            SmartOp.GREATER -> value > target
            SmartOp.LESS -> value < target
            else -> false
        }
    }

    private fun dateValue(field: SmartField, row: SongRow): Long? = when (field) {
        SmartField.ADDED -> row.addedAt
        SmartField.LAST_PLAYED -> row.lastPlayedAt
        else -> null
    }

    private fun days(c: SmartCondition, value: Long?, now: Long): Boolean {
        val n = c.value.trim().toDoubleOrNull() ?: return false
        val within = value != null && value >= now - (n * DAY_MS).toLong()
        return if (c.op == SmartOp.IN_LAST_DAYS) within else !within
    }

    private fun boolValue(field: SmartField, row: SongRow): Boolean = when (field) {
        SmartField.FAVORITE -> row.favorite
        SmartField.LOSSLESS -> row.lossless
        SmartField.HI_RES -> row.lossless && ((row.sampleRate ?: 0) > 48_000 || (row.bitDepth ?: 0) > 16)
        else -> false
    }

    private fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase().trim()
}

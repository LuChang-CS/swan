package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.playlist.PlaylistPathResolver
import com.luchangcs.swan.core.data.playlist.SmartCondition
import com.luchangcs.swan.core.data.playlist.SmartField
import com.luchangcs.swan.core.data.playlist.SmartOp
import com.luchangcs.swan.core.data.playlist.SmartPlaylistEvaluator
import com.luchangcs.swan.core.data.playlist.SmartRules
import com.luchangcs.swan.core.data.playlist.SmartSort
import com.luchangcs.swan.core.database.dao.SongRow
import com.luchangcs.swan.core.metadata.playlist.M3uEntry
import org.junit.Test

class PlaylistLogicTest {
    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun row(
        id: Long, title: String, artist: String, path: String = "/storage/emulated/0/Music/$title.flac",
        year: Int? = null, plays: Int? = null, lastPlayed: Long? = null, added: Long = now - 100 * day,
        favorite: Boolean = false, genre: String? = null, sampleRate: Int = 44_100, bitDepth: Int = 16, lossless: Boolean = true,
    ) = SongRow(
        id = id, path = path, mediaStoreId = null, folder = path.substringBeforeLast('/'), title = title, titleKey = title.lowercase(),
        titleBucket = "#", artistText = artist, artistKey = artist.lowercase(), albumArtistText = null, album = null, albumKey = null,
        albumId = null, genreText = genre, year = year, trackNumber = null, discNumber = null, durationMs = 200_000, format = "FLAC",
        sampleRate = sampleRate, bitDepth = bitDepth, bitrate = null, lossless = lossless, hasArt = true, addedAt = added,
        searchText = "", playCount = plays, lastPlayedAt = lastPlayed, favorite = favorite,
    )

    private val songs = listOf(
        row(1, "Five Hundred Miles", "Justin Timberlake / Carey Mulligan / Stark Sands", year = 2013, plays = 12, lastPlayed = now - 2 * day, genre = "Folk"),
        row(2, "痴情冢", "贾青 / 徐益", year = 2008, plays = 3, lastPlayed = now - 40 * day, favorite = true, genre = "Pop / 古风"),
        row(3, "伴君常开花一朵", "潘军", year = 1998, added = now - 3 * day, sampleRate = 96_000, bitDepth = 24),
        row(4, "Starman", "David Bowie", year = 1972, plays = 1, lastPlayed = now - 400 * day, lossless = false),
    )

    private fun ids(rules: SmartRules) = SmartPlaylistEvaluator.evaluate(rules, songs, now).map { it.id }

    @Test fun artistIsMatchesAnyOfSeveralArtists() {
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.ARTIST, SmartOp.IS, "carey mulligan"))))).containsExactly(1L)
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.GENRE, SmartOp.IS, "古风"))))).containsExactly(2L)
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.TITLE, SmartOp.CONTAINS, "STAR"))))).containsExactly(4L)
    }

    @Test fun numbersDatesAndFlags() {
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.YEAR, SmartOp.LESS, "2000"))))).containsExactly(3L, 4L)
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.PLAY_COUNT, SmartOp.EQUALS, "0"))))).containsExactly(3L)
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.LAST_PLAYED, SmartOp.IN_LAST_DAYS, "30"))))).containsExactly(1L)
        // Never played songs count as "not played in the last N days".
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.LAST_PLAYED, SmartOp.NOT_IN_LAST_DAYS, "30"))))).containsExactly(2L, 3L, 4L)
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.ADDED, SmartOp.IN_LAST_DAYS, "7"))))).containsExactly(3L)
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.HI_RES, SmartOp.IS_TRUE))))).containsExactly(3L)
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.FAVORITE, SmartOp.IS_FALSE))))).containsExactly(1L, 3L, 4L)
    }

    @Test fun matchAnySortAndLimit() {
        val rules = SmartRules(
            matchAll = false,
            conditions = listOf(SmartCondition(SmartField.FAVORITE, SmartOp.IS_TRUE), SmartCondition(SmartField.YEAR, SmartOp.GREATER, "2010")),
            sort = SmartSort.PLAY_COUNT, descending = true,
        )
        assertThat(ids(rules)).containsExactly(1L, 2L).inOrder()
        assertThat(ids(rules.copy(limit = 1))).containsExactly(1L)
    }

    @Test fun incompleteConditionsAreIgnored() {
        assertThat(ids(SmartRules(conditions = listOf(SmartCondition(SmartField.TITLE, SmartOp.CONTAINS, " "))))).hasSize(4)
    }

    @Test fun rulesSurviveJson() {
        val rules = SmartRules(false, listOf(SmartCondition(SmartField.ARTIST, SmartOp.IS, "潘军")), SmartSort.RANDOM, true, 25)
        assertThat(SmartRules.decode(rules.encode())).isEqualTo(rules)
        assertThat(SmartRules.decode("not json")).isNull()
    }

    @Test fun resolvesPlaylistsFromOtherDevices() {
        val resolver = PlaylistPathResolver(
            songs.map { PlaylistPathResolver.Candidate(it.id, it.path, it.title, it.artistText) } +
                PlaylistPathResolver.Candidate(9, "/storage/emulated/0/Other/Starman.flac", "Starman (Live)", "David Bowie"),
        )
        val base = "/storage/emulated/0/Music/Lists"
        assertThat(resolver.resolve(M3uEntry("/storage/emulated/0/Music/痴情冢.flac"), base)).isEqualTo(2L)
        assertThat(resolver.resolve(M3uEntry("../伴君常开花一朵.flac"), base)).isEqualTo(3L)
        assertThat(resolver.resolve(M3uEntry("D:/音乐/Music/Starman.flac"), base)).isEqualTo(4L)
        assertThat(resolver.resolve(M3uEntry("E:/Other/starman.FLAC"), base)).isEqualTo(9L)
        assertThat(resolver.resolve(M3uEntry("/gone/missing.mp3", 200, "潘军 - 伴君常开花一朵"), base)).isEqualTo(3L)
        assertThat(resolver.resolve(M3uEntry("/gone/missing.mp3", 200, "徐益 - 痴情冢"), base)).isEqualTo(2L)
        assertThat(resolver.resolve(M3uEntry("/gone/missing.mp3"), base)).isNull()
    }

    @Test fun cueTracksAndAmbiguousNames() {
        val resolver = PlaylistPathResolver(
            listOf(
                PlaylistPathResolver.Candidate(1, "/m/Album/CDImage.flac", "One", "Band"),
                PlaylistPathResolver.Candidate(2, "/m/Album/CDImage.flac", "Two", "Band"),
                PlaylistPathResolver.Candidate(3, "/m/A/01.mp3", "Intro", "X"),
                PlaylistPathResolver.Candidate(4, "/m/B/01.mp3", "Opening", "Y"),
            ),
        )
        assertThat(resolver.resolve(M3uEntry("/m/Album/CDImage.flac", 200, "Band - Two"), null)).isEqualTo(2L)
        assertThat(resolver.resolve(M3uEntry("/m/Album/CDImage.flac"), null)).isEqualTo(1L)
        // "01.mp3" alone could be either song; the parent folder decides.
        assertThat(resolver.resolve(M3uEntry("D:/Music/01.mp3"), null)).isNull()
        assertThat(resolver.resolve(M3uEntry("D:/Music/B/01.mp3"), null)).isEqualTo(4L)
    }
}

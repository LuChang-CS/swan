package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.scan.DiscoveredFile
import com.luchangcs.swan.core.data.scan.Relinker
import com.luchangcs.swan.core.database.dao.ScanIndexRow
import org.junit.Test

class RelinkerTest {
    private fun row(id: Long, path: String, size: Long, start: Long = 0, duration: Long = 200_000) = ScanIndexRow(id, path, size, 1L, duration, start, null)
    private fun file(path: String, size: Long, duration: Long? = null) = DiscoveredFile(path, null, size, 1L, 1L, duration)
    private fun match(removed: List<ScanIndexRow>, added: List<DiscoveredFile>) =
        Relinker.match(removed.groupBy { it.path }, added).mapValues { e -> e.value.map { it.id } }

    @Test
    fun `moved and renamed files inherit their rows`() {
        val removed = listOf(
            row(1, "/Music/A/one.flac", 1000),
            row(2, "/Music/A/two.flac", 2000),
            row(3, "/Music/A/cd.ape", 9000), row(4, "/Music/A/cd.ape", 9000, start = 180_000),
        )
        val added = listOf(
            file("/Music/B/one.flac", 1000), file("/Music/B/Two (remaster).flac", 2000, duration = 200_400),
            file("/Music/B/cd.ape", 9000), file("/Music/B/new.flac", 5000),
        )
        assertThat(match(removed, added))
            .containsExactly("/Music/B/one.flac", listOf(1L), "/Music/B/Two (remaster).flac", listOf(2L), "/Music/B/cd.ape", listOf(3L, 4L))
    }

    @Test
    fun `ambiguous sizes need a matching name`() {
        val removed = listOf(row(1, "/Music/x.flac", 1000), row(2, "/Music/y.flac", 1000))
        assertThat(match(removed, listOf(file("/New/y.flac", 1000), file("/New/z.flac", 1000, duration = 200_000))))
            .containsExactly("/New/y.flac", listOf(2L))
    }

    @Test
    fun `a different song of the same size keeps its own history`() {
        val removed = listOf(row(1, "/Music/old.wav", 4000))
        // Another song's length, another type, or no length to compare: a new song, not the old one renamed.
        assertThat(match(removed, listOf(file("/Music/new.wav", 4000, duration = 185_000)))).isEmpty()
        assertThat(match(removed, listOf(file("/Music/new.aiff", 4000, duration = 200_000)))).isEmpty()
        assertThat(match(removed, listOf(file("/Music/new.wav", 4000)))).isEmpty()
        // Two new files of that size: which one was renamed can't be told.
        assertThat(match(removed, listOf(file("/Music/a.wav", 4000, duration = 200_000), file("/Music/b.wav", 4000, duration = 200_000)))).isEmpty()
    }

    @Test
    fun `a renamed file does not take the row a moved file of the same name needs`() {
        val removed = listOf(row(1, "/Music/song.flac", 3000))
        val added = listOf(file("/Music/other.flac", 3000, duration = 200_000), file("/Music/B/song.flac", 3000))
        assertThat(match(removed, added)).containsExactly("/Music/B/song.flac", listOf(1L))
    }
}

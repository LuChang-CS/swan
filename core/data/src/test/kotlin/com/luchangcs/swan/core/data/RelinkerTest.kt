package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.scan.DiscoveredFile
import com.luchangcs.swan.core.data.scan.Relinker
import com.luchangcs.swan.core.database.dao.ScanIndexRow
import org.junit.Test

class RelinkerTest {
    private fun row(id: Long, path: String, size: Long, start: Long = 0) = ScanIndexRow(id, path, size, 1L, 200_000, start, null)
    private fun file(path: String, size: Long) = DiscoveredFile(path, null, size, 1L, 1L, null)

    @Test
    fun `moved and renamed files inherit their rows`() {
        val removed = mapOf(
            "/Music/A/one.flac" to listOf(row(1, "/Music/A/one.flac", 1000)),
            "/Music/A/two.flac" to listOf(row(2, "/Music/A/two.flac", 2000)),
            "/Music/A/cd.ape" to listOf(row(3, "/Music/A/cd.ape", 9000), row(4, "/Music/A/cd.ape", 9000, 180_000)),
        )
        val added = listOf(file("/Music/B/one.flac", 1000), file("/Music/B/Two (remaster).flac", 2000), file("/Music/B/cd.ape", 9000), file("/Music/B/new.flac", 5000))
        val map = Relinker.match(removed, added)
        assertThat(map.mapValues { e -> e.value.map { it.id } })
            .containsExactly("/Music/B/one.flac", listOf(1L), "/Music/B/Two (remaster).flac", listOf(2L), "/Music/B/cd.ape", listOf(3L, 4L))
    }

    @Test
    fun `ambiguous sizes need a matching name`() {
        val removed = mapOf(
            "/Music/x.flac" to listOf(row(1, "/Music/x.flac", 1000)),
            "/Music/y.flac" to listOf(row(2, "/Music/y.flac", 1000)),
        )
        val map = Relinker.match(removed, listOf(file("/New/y.flac", 1000), file("/New/z.flac", 1000)))
        assertThat(map.mapValues { e -> e.value.map { it.id } }).containsExactly("/New/y.flac", listOf(2L))
    }
}

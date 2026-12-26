package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.scan.CueMatcher
import com.luchangcs.swan.core.metadata.cue.CueParser
import com.luchangcs.swan.core.metadata.tags.AudioFormat
import com.luchangcs.swan.core.metadata.tags.AudioMetadata
import com.luchangcs.swan.core.metadata.tags.AudioProperties
import org.junit.Test

class CueMatcherTest {
    private val dir = "/sdcard/Music/Album"
    private val sheet = CueParser.parse(
        """
        PERFORMER "Band"
        TITLE "Album"
        REM DATE 1999
        FILE "Album.wav" WAVE
          TRACK 01 AUDIO
            TITLE "One"
            INDEX 01 00:00:00
          TRACK 02 AUDIO
            TITLE "Two"
            PERFORMER "Guest"
            INDEX 01 03:00:00
        """.trimIndent(),
    )

    @Test
    fun `FILE with the wrong extension matches the compressed file`() {
        val map = CueMatcher.match(sheet, dir, "anything", listOf("$dir/Album.flac", "$dir/Other.flac"))
        assertThat(map.keys).containsExactly("$dir/Album.flac")
        val slices = map.getValue("$dir/Album.flac")
        assertThat(slices.map { it.startMs to it.endMs }).containsExactly(0L to 180_000L, 180_000L to null).inOrder()
    }

    @Test
    fun `falls back to the audio file named like the cue sheet, single-track files are not split`() {
        val renamed = sheet.copy(files = listOf(sheet.files.single().copy(name = "CDImage.wav")))
        assertThat(CueMatcher.match(renamed, dir, "Album", listOf("$dir/Album.ape")).keys).containsExactly("$dir/Album.ape")
        val single = sheet.copy(files = listOf(sheet.files.single().copy(tracks = sheet.files.single().tracks.take(1))))
        assertThat(CueMatcher.match(single, dir, "Album", listOf("$dir/Album.flac"))).isEmpty()
    }

    @Test
    fun `track metadata overrides file tags and gets its own length`() {
        val file = AudioMetadata(title = "Whole file", artists = listOf("Ripper"), album = "Old", lyrics = "x", audio = AudioProperties(AudioFormat.FLAC, durationMs = 400_000))
        val slices = CueMatcher.match(sheet, dir, "Album", listOf("$dir/Album.flac")).values.single()
        val first = CueMatcher.trackMetadata(file, slices[0], 400_000)
        val last = CueMatcher.trackMetadata(file, slices[1], 400_000)
        assertThat(first.title).isEqualTo("One")
        assertThat(first.artists).containsExactly("Band")
        assertThat(last.artists).containsExactly("Guest")
        assertThat(first.album).isEqualTo("Album")
        assertThat(first.albumArtists).containsExactly("Band")
        assertThat(first.date).isEqualTo("1999")
        assertThat(first.trackNumber to first.trackTotal).isEqualTo(1 to 2)
        assertThat(first.lyrics).isNull()
        assertThat(first.audio?.durationMs).isEqualTo(180_000L)
        assertThat(last.audio?.durationMs).isEqualTo(220_000L)
    }

    @Test
    fun `tracks starting at the same time become one slice`() {
        val broken = CueParser.parse(
            """
            FILE "Album.wav" WAVE
              TRACK 01 AUDIO
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                INDEX 01 03:00:00
              TRACK 03 AUDIO
                INDEX 01 03:00:00
            """.trimIndent(),
        )
        val slices = CueMatcher.match(broken, dir, "Album", listOf("$dir/Album.flac")).values.single()
        assertThat(slices.map { it.startMs to it.endMs }).containsExactly(0L to 180_000L, 180_000L to null).inOrder()
    }

    @Test
    fun `volume roots of internal storage and memory cards`() {
        assertThat(com.luchangcs.swan.core.data.scan.LibraryScanner.volumeRoot("/storage/emulated/0/Music/a.flac")).isEqualTo("/storage/emulated/0")
        assertThat(com.luchangcs.swan.core.data.scan.LibraryScanner.volumeRoot("/storage/1A2B-3C4D/Music/a.flac")).isEqualTo("/storage/1A2B-3C4D")
        assertThat(com.luchangcs.swan.core.data.scan.LibraryScanner.volumeRoot("/data/media/a.flac")).isNull()
    }
}

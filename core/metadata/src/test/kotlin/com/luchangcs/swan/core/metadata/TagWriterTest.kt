package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.Fixtures.bytes
import com.luchangcs.swan.core.metadata.Fixtures.textFrame
import com.luchangcs.swan.core.metadata.tags.CoverEdit
import com.luchangcs.swan.core.metadata.tags.TagEdit
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.metadata.tags.TagWriter
import com.luchangcs.swan.core.metadata.tags.UnsupportedTagFormatException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TagWriterTest {
    @get:Rule val tmp = TemporaryFolder()

    private val edit = TagEdit(
        title = "伴君常开花一朵", artists = listOf("潘军", "Guest"), album = "西游记", albumArtists = listOf("群星"),
        date = "1998", trackNumber = 3, trackTotal = 12, discNumber = 1, discTotal = 2, genres = listOf("Soundtrack"),
        composers = listOf("许镜清"), lyricists = listOf("阎肃"), comment = "edited", lyrics = "[00:01.00]一\n[00:02.00]二",
    )

    private fun file(name: String, content: ByteArray) = tmp.newFile(name).apply { writeBytes(content) }

    private fun assertEdited(f: File) {
        val m = TagReader.read(f, readPictures = true)
        assertThat(m.title).isEqualTo("伴君常开花一朵")
        assertThat(m.artists).containsExactly("潘军", "Guest").inOrder()
        assertThat(m.album).isEqualTo("西游记")
        assertThat(m.albumArtists).containsExactly("群星")
        assertThat(m.year).isEqualTo(1998)
        assertThat(m.trackNumber).isEqualTo(3)
        assertThat(m.trackTotal).isEqualTo(12)
        assertThat(m.discNumber).isEqualTo(1)
        assertThat(m.discTotal).isEqualTo(2)
        assertThat(m.genres).containsExactly("Soundtrack")
        assertThat(m.composers).containsExactly("许镜清")
        assertThat(m.lyricists).containsExactly("阎肃")
        assertThat(m.comment).isEqualTo("edited")
        assertThat(m.lyrics).contains("[00:02.00]二")
    }

    @Test fun flacRewritesCommentsKeepsOtherTagsAndAudio() {
        val original = Fixtures.flac(listOf("TITLE=Old", "ARTIST=Someone", "REPLAYGAIN_TRACK_GAIN=-7.5 dB", "MUSICBRAINZ_TRACKID=abc"), picture = ByteArray(300) { 1 })
        val f = file("a.flac", original)
        TagWriter.write(f, edit, tmp.root)
        assertEdited(f)
        val m = TagReader.read(f, readPictures = true)
        assertThat(m.replayGain?.trackGainDb).isWithin(0.01f).of(-7.5f)
        assertThat(m.pictures).hasSize(1)
        // The 1000 bytes of "audio" at the end are untouched.
        assertThat(f.readBytes().takeLast(1000)).isEqualTo(original.takeLast(1000))
        // Shrinking afterwards reuses the padding in place: file size stays the same.
        val size = f.length()
        TagWriter.write(f, TagEdit(title = "Short"), tmp.root)
        assertThat(f.length()).isEqualTo(size)
        assertThat(TagReader.read(f).title).isEqualTo("Short")
        assertThat(TagReader.read(f).artists).isEmpty()
        assertThat(TagReader.read(f).replayGain?.trackGainDb).isWithin(0.01f).of(-7.5f)
    }

    @Test fun flacCoverReplaceAndRemove() {
        val f = file("b.flac", Fixtures.flac(listOf("TITLE=x"), picture = ByteArray(50) { 7 }))
        TagWriter.write(f, TagEdit(title = "x", cover = CoverEdit.Replace("image/png", ByteArray(2000) { 9 })), tmp.root)
        val pics = TagReader.read(f, readPictures = true).pictures
        assertThat(pics).hasSize(1)
        assertThat(pics.single().mimeType).isEqualTo("image/png")
        assertThat(pics.single().data.size).isEqualTo(2000)
        TagWriter.write(f, TagEdit(title = "x", cover = CoverEdit.Remove), tmp.root)
        assertThat(TagReader.read(f, readPictures = true).pictures).isEmpty()
    }

    @Test fun mp3UpgradesV23AndKeepsUnmanagedFrames() {
        val audio = Fixtures.mp3Frames(20)
        val tag = Fixtures.id3(
            3,
            textFrame(3, "TIT2", 0, "Old"),
            textFrame(3, "TYER", 0, "1990"),
            textFrame(3, "TXXX", 0, "REPLAYGAIN_TRACK_GAIN\u0000-3.20 dB"),
        )
        val f = file("c.mp3", bytes(tag, audio))
        TagWriter.write(f, edit.copy(cover = CoverEdit.Replace("image/jpeg", ByteArray(4000) { 3 })), tmp.root)
        assertEdited(f)
        val m = TagReader.read(f, readPictures = true)
        assertThat(m.replayGain?.trackGainDb).isWithin(0.01f).of(-3.2f)
        assertThat(m.pictures.single().data.size).isEqualTo(4000)
        assertThat(m.audio?.durationMs).isGreaterThan(0L)
        assertThat(f.readBytes().takeLast(audio.size)).isEqualTo(audio.toList())
    }

    @Test fun mp3WithoutTagGetsOne() {
        val audio = Fixtures.mp3Frames(10)
        val f = file("d.mp3", audio)
        TagWriter.write(f, edit, tmp.root)
        assertEdited(f)
        assertThat(f.readBytes().takeLast(audio.size)).isEqualTo(audio.toList())
    }

    @Test(expected = UnsupportedTagFormatException::class)
    fun otherFormatsAreRejected() {
        TagWriter.write(file("e.m4a", Fixtures.m4a("t", "a", 1, 2)), edit, tmp.root)
    }
}

/**
 * Edits copies of real files from a local library for external verification (e.g. with mutagen).
 * Opt-in: set SWAN_REAL_LIBRARY to the music folder.
 */
class TagWriterRealLibraryTest {
    @Test fun editCopiesOfRealFiles() {
        val library = System.getenv("SWAN_REAL_LIBRARY")?.let(::File)
        org.junit.Assume.assumeTrue(library?.isDirectory == true)
        library!!
        val out = File("/tmp/swan-tagwriter-real").apply { deleteRecursively(); mkdirs() }
        val files = (library.listFiles { f -> f.extension.lowercase() in setOf("flac", "mp3") }?.sortedBy { it.name } ?: emptyList())
            .let { list -> list.filter { it.extension == "mp3" } + list.filter { it.extension == "flac" }.take(6) }
        files.forEach { src ->
            val copy = File(out, src.name).also { src.copyTo(it) }
            val before = TagReader.read(copy)
            TagWriter.write(copy, TagEdit.from(before).copy(title = (before.title ?: "") + " (Swan)", comment = "Swan tag test"), out)
            val after = TagReader.read(copy, readPictures = true)
            assertThat(after.title).isEqualTo((before.title ?: "") + " (Swan)")
            assertThat(after.artists).isEqualTo(before.artists)
            assertThat(after.audio?.durationMs).isEqualTo(before.audio?.durationMs)
            assertThat(after.lyrics).isEqualTo(before.lyrics)
        }
    }
}

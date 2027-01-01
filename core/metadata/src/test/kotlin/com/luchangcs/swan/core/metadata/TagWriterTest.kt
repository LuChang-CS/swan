package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.Fixtures.bytes
import com.luchangcs.swan.core.metadata.Fixtures.textFrame
import com.luchangcs.swan.core.metadata.tags.CoverEdit
import com.luchangcs.swan.core.metadata.tags.TagEdit
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.metadata.tags.TagWriter
import com.luchangcs.swan.core.metadata.tags.UnsupportedTagFormatException
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.ReadableByteChannel
import java.nio.channels.WritableByteChannel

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

    @Test fun mp3UpgradeRenamesV23FramesThatHaveAV24Name() {
        val tag = Fixtures.id3(3, textFrame(3, "TORY", 0, "1985"), textFrame(3, "IPLS", 0, "producer\u0000Someone"))
        val f = file("e.mp3", bytes(tag, Fixtures.mp3Frames(10)))
        TagWriter.write(f, edit, tmp.root)
        val written = String(f.readBytes(), Charsets.ISO_8859_1)
        assertThat(written).contains("TDOR")
        assertThat(written).contains("1985")
        assertThat(written).contains("TIPL")
        assertThat(written).contains("producer\u0000Someone")
        assertThat(written).doesNotContain("TORY")
    }

    @Test fun v24TagWideUnsynchronisationSurvivesAnEdit() {
        // A UTF-16 TXXX frame, unsynchronised only through the tag header's flag: FF FE becomes FF 00 FE.
        fun utf16(s: String) = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + s.toByteArray(Charsets.UTF_16LE)
        val plain = bytes(byteArrayOf(1), utf16("REPLAYGAIN_TRACK_GAIN"), byteArrayOf(0, 0), utf16("-3.20 dB"))
        val unsynced = ByteArrayOutputStream().apply {
            plain.forEachIndexed { i, b ->
                write(b.toInt())
                val next = plain.getOrNull(i + 1)?.toInt()?.and(0xFF)
                if (b == 0xFF.toByte() && (next == null || next == 0 || next >= 0xE0)) write(0)
            }
        }.toByteArray()
        val frames = bytes(Fixtures.id3Frame(4, "TXXX", unsynced), ByteArray(64))
        val tag = bytes("ID3".toByteArray(), byteArrayOf(4, 0, 0x80.toByte()), Fixtures.synchsafe(frames.size), frames)
        val f = file("f.mp3", bytes(tag, Fixtures.mp3Frames(10)))
        assertThat(TagReader.read(f).replayGain?.trackGainDb).isWithin(0.01f).of(-3.2f)
        TagWriter.write(f, edit, tmp.root)
        assertEdited(f)
        assertThat(TagReader.read(f).replayGain?.trackGainDb).isWithin(0.01f).of(-3.2f)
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

    /** A channel that fails after [budget] written bytes, like a storage device that fills up. */
    private class FailingChannel(
        private val d: FileChannel,
        private var budget: Long,
        private val failure: () -> Throwable = { IOException("No space left on device") },
    ) : FileChannel() {
        private fun spend(n: Int) { budget -= n; if (budget < 0) throw failure() }
        override fun write(src: ByteBuffer, position: Long): Int {
            val n = minOf(src.remaining().toLong(), maxOf(budget, 1)).toInt()
            val slice = src.duplicate().apply { limit(position() + n) }
            spend(n)
            return d.write(slice, position).also { src.position(src.position() + it) }
        }
        override fun read(dst: ByteBuffer) = d.read(dst)
        override fun read(dsts: Array<out ByteBuffer>, offset: Int, length: Int) = d.read(dsts, offset, length)
        override fun write(src: ByteBuffer) = d.write(src)
        override fun write(srcs: Array<out ByteBuffer>, offset: Int, length: Int) = d.write(srcs, offset, length)
        override fun position() = d.position()
        override fun position(newPosition: Long): FileChannel = apply { d.position(newPosition) }
        override fun size() = d.size()
        override fun truncate(size: Long): FileChannel = apply { d.truncate(size) }
        override fun force(metaData: Boolean) = d.force(metaData)
        override fun transferTo(position: Long, count: Long, target: WritableByteChannel) = d.transferTo(position, count, target)
        override fun transferFrom(src: ReadableByteChannel, position: Long, count: Long) = d.transferFrom(src, position, count)
        override fun read(dst: ByteBuffer, position: Long) = d.read(dst, position)
        override fun map(mode: MapMode, position: Long, size: Long) = d.map(mode, position, size)
        override fun lock(position: Long, size: Long, shared: Boolean) = d.lock(position, size, shared)
        override fun tryLock(position: Long, size: Long, shared: Boolean) = d.tryLock(position, size, shared)
        override fun implCloseChannel() = d.close()
    }

    @Test fun interruptedWriteKeepsACompleteCopyThatFinishesTheEdit() {
        val original = Fixtures.flac(listOf("TITLE=Old"), picture = null)
        val expected = file("expected.flac", original).also { TagWriter.write(it, edit, tmp.newFolder()) }.readBytes()
        val f = file("c.flac", original)
        val temp = tmp.newFolder("tagwriter")
        val error = RandomAccessFile(f, "rw").use { raf ->
            val io = TagWriter.Io(raf.channel, FailingChannel(raf.channel, budget = 100))
            runCatching { TagWriter.write(io, edit, temp) }.exceptionOrNull()
        }
        assertThat(error).isInstanceOf(TagWriter.InterruptedWriteException::class.java)
        val e = error as TagWriter.InterruptedWriteException
        assertThat(e.tail.isFile).isTrue()
        assertThat(f.readBytes()).isNotEqualTo(expected)
        RandomAccessFile(f, "rw").use { raf -> TagWriter.complete(TagWriter.Io(raf.channel, raf.channel), e.tail, e.offset) }
        assertThat(f.readBytes()).isEqualTo(expected)
        assertEdited(f)
    }

    /** Stands in for the process being killed: nothing after it runs, not even catch blocks for exceptions. */
    private class Killed : Throwable()

    @Test fun aWriteKilledWhileCopyingBackLeavesTheHandedOverTail() {
        val original = Fixtures.flac(listOf("TITLE=Old"), picture = null)
        val expected = file("expected.flac", original).also { TagWriter.write(it, edit, tmp.newFolder()) }.readBytes()
        val f = file("d.flac", original)
        var handedOver: Pair<File, Long>? = null
        val error = RandomAccessFile(f, "rw").use { raf ->
            val io = TagWriter.Io(raf.channel, FailingChannel(raf.channel, budget = 100, failure = ::Killed))
            runCatching {
                TagWriter.write(io, edit, tmp.newFolder("tagwriter")) { tail, offset ->
                    assertThat(f.readBytes()).isEqualTo(original)
                    handedOver = tail to offset
                }
            }.exceptionOrNull()
        }
        assertThat(error).isInstanceOf(Killed::class.java)
        assertThat(f.readBytes()).isNotEqualTo(expected)
        val (tail, offset) = handedOver!!
        assertThat(tail.isFile).isTrue()
        RandomAccessFile(f, "rw").use { raf -> TagWriter.complete(TagWriter.Io(raf.channel, raf.channel), tail, offset) }
        assertThat(f.readBytes()).isEqualTo(expected)
        assertEdited(f)
    }
}

/**
 * Edits copies of real files from a local library for external verification (e.g. with mutagen).
 * Opt-in: set SWAN_REAL_LIBRARY to the music folder.
 */
class TagWriterRealLibraryTest {
    @Test fun editCopiesOfRealFiles() {
        val library = System.getenv("SWAN_REAL_LIBRARY")?.let(::File)
        Assume.assumeTrue(library?.isDirectory == true)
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

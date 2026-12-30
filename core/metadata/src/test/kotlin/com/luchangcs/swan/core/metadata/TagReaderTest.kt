package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.Fixtures.bytes
import com.luchangcs.swan.core.metadata.Fixtures.id3
import com.luchangcs.swan.core.metadata.Fixtures.rawTextFrame
import com.luchangcs.swan.core.metadata.Fixtures.textFrame
import com.luchangcs.swan.core.metadata.io.ByteArraySource
import com.luchangcs.swan.core.metadata.tags.AudioFormat
import com.luchangcs.swan.core.metadata.tags.TagReader
import org.junit.Test

class TagReaderTest {
    private fun read(bytes: ByteArray, pictures: Boolean = false) = TagReader.read(ByteArraySource(bytes), pictures)

    @Test
    fun `flac vorbis comments with multi value artists and stream info`() {
        val m = read(
            Fixtures.flac(
                listOf(
                    "TITLE=Die With A Smile", "ARTIST=Bruno Mars", "ARTIST=Lady Gaga", "ALBUMARTIST=Lady Gaga; Bruno Mars",
                    "ALBUM=Die With A Smile", "DATE=2024-08-16", "GENRE=Pop", "GENRE=Soul Ballad", "TRACKNUMBER=1/1",
                    "LYRICS=[00:01.00]hello", "REPLAYGAIN_TRACK_GAIN=-7.5 dB", "TITLESORT=Die with a smile",
                ),
                sampleRate = 96000, bits = 24, seconds = 251,
            ),
        )
        assertThat(m.title).isEqualTo("Die With A Smile")
        assertThat(m.artists).containsExactly("Bruno Mars", "Lady Gaga").inOrder()
        assertThat(m.albumArtists).containsExactly("Lady Gaga; Bruno Mars")
        assertThat(m.genres).containsExactly("Pop", "Soul Ballad")
        assertThat(m.year).isEqualTo(2024)
        assertThat(m.trackNumber).isEqualTo(1)
        assertThat(m.trackTotal).isEqualTo(1)
        assertThat(m.lyrics).isEqualTo("[00:01.00]hello")
        assertThat(m.replayGain?.trackGainDb).isEqualTo(-7.5f)
        assertThat(m.titleSort).isEqualTo("Die with a smile")
        val a = m.audio!!
        assertThat(a.format).isEqualTo(AudioFormat.FLAC)
        assertThat(a.sampleRate).isEqualTo(96000)
        assertThat(a.bitDepth).isEqualTo(24)
        assertThat(a.channels).isEqualTo(2)
        assertThat(a.durationMs).isEqualTo(251_000)
        assertThat(a.lossless).isTrue()
    }

    @Test
    fun `flac pictures are only loaded on request`() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
        val bytes = Fixtures.flac(listOf("TITLE=x"), picture = jpeg)
        assertThat(read(bytes).hasPicture).isTrue()
        assertThat(read(bytes).pictures).isEmpty()
        val withPic = read(bytes, pictures = true)
        assertThat(withPic.frontCover!!.data).isEqualTo(jpeg)
        assertThat(withPic.frontCover!!.mimeType).isEqualTo("image/jpeg")
    }

    @Test
    fun `id3v24 multi value utf8 frames, txxx and uslt`() {
        val uslt = Fixtures.id3Frame(4, "USLT", bytes(byteArrayOf(3), Fixtures.ascii("chi"), byteArrayOf(0), "[00:02.00]歌词".toByteArray()))
        val tag = id3(
            4,
            textFrame(4, "TIT2", 3, "晴天"),
            textFrame(4, "TPE1", 3, "周杰伦", "费玉清"),
            textFrame(4, "TALB", 3, "叶惠美"),
            textFrame(4, "TCON", 3, "(13)"),
            textFrame(4, "TRCK", 3, "3/11"),
            textFrame(4, "TDRC", 3, "2003-07-31"),
            textFrame(4, "TXXX", 3, "REPLAYGAIN_TRACK_GAIN", "-3.20 dB"),
            textFrame(4, "TSOP", 3, "Jay Chou"),
            uslt,
        )
        val m = read(bytes(tag, Fixtures.mp3Frames(frames = 1000)))
        assertThat(m.title).isEqualTo("晴天")
        assertThat(m.artists).containsExactly("周杰伦", "费玉清").inOrder()
        assertThat(m.genres).containsExactly("Pop")
        assertThat(m.trackNumber).isEqualTo(3)
        assertThat(m.year).isEqualTo(2003)
        assertThat(m.replayGain?.trackGainDb).isEqualTo(-3.2f)
        assertThat(m.artistSort).isEqualTo("Jay Chou")
        assertThat(m.lyrics).isEqualTo("[00:02.00]歌词")
        val a = m.audio!!
        assertThat(a.format).isEqualTo(AudioFormat.MP3)
        assertThat(a.sampleRate).isEqualTo(44100)
        // 1000 frames × 1152 samples / 44100 Hz
        assertThat(a.durationMs).isEqualTo(26_122)
    }

    @Test
    fun `id3v23 latin1 frames holding GBK are decoded as Chinese`() {
        val gbk = "后来".toByteArray(charset("GB18030"))
        val tag = id3(3, rawTextFrame(3, "TIT2", 0, gbk), textFrame(3, "TPE1", 1, "刘若英"))
        val m = read(bytes(tag, Fixtures.mp3Frames(frames = 0, withXing = false), Fixtures.mp3Frames(20, withXing = false)))
        assertThat(m.title).isEqualTo("后来")
        assertThat(m.artists).containsExactly("刘若英")
        assertThat(m.audio!!.bitrate).isEqualTo(128)
    }

    @Test
    fun `id3v1 fallback`() {
        val v1 = ByteArray(128)
        Fixtures.ascii("TAG").copyInto(v1)
        "Old Song".toByteArray().copyInto(v1, 3)
        "Someone".toByteArray().copyInto(v1, 33)
        v1[127] = 17
        val m = read(bytes(Fixtures.mp3Frames(10, withXing = false), v1))
        assertThat(m.title).isEqualTo("Old Song")
        assertThat(m.artists).containsExactly("Someone")
        assertThat(m.genres).containsExactly("Rock")
    }

    @Test
    fun `mp4 ilst items and alac properties`() {
        val m = read(Fixtures.m4a("Song", "Artist", track = 2, total = 9))
        assertThat(m.title).isEqualTo("Song")
        assertThat(m.artists).containsExactly("Artist")
        assertThat(m.trackNumber).isEqualTo(2)
        assertThat(m.trackTotal).isEqualTo(9)
        val a = m.audio!!
        assertThat(a.format).isEqualTo(AudioFormat.ALAC)
        assertThat(a.durationMs).isEqualTo(200_000)
        assertThat(a.sampleRate).isEqualTo(48000)
        assertThat(a.bitDepth).isEqualTo(24)
    }

    @Test
    fun `wav riff info in GBK and pcm properties`() {
        val m = read(Fixtures.wav("月亮代表我的心", seconds = 2))
        assertThat(m.title).isEqualTo("月亮代表我的心")
        val a = m.audio!!
        assertThat(a.format).isEqualTo(AudioFormat.WAV)
        assertThat(a.durationMs).isEqualTo(2000)
        assertThat(a.sampleRate).isEqualTo(44100)
        assertThat(a.bitDepth).isEqualTo(16)
        assertThat(a.bitrate).isEqualTo(1411)
    }

    /** An APEv2 tag (items + footer, no header) with UTF-8 text items. */
    private fun apeTag(vararg items: Pair<String, String>): ByteArray {
        val body = bytes(*items.map { (k, v) -> v.toByteArray().let { bytes(Fixtures.le32(it.size.toLong()), Fixtures.le32(0), Fixtures.ascii(k), byteArrayOf(0), it) } }.toTypedArray())
        return bytes(body, Fixtures.ascii("APETAGEX"), Fixtures.le32(2000), Fixtures.le32(body.size + 32L), Fixtures.le32(items.size.toLong()), Fixtures.le32(0), ByteArray(8))
    }

    @Test
    fun `an mp3 tagged twice takes its tags from the id3v2 tag, not both`() {
        // Seen in the wild: one artist, spelled with and without a space by the two taggers.
        val m = read(
            bytes(
                id3(3, textFrame(3, "TIT2", 1, "多远都要在一起"), textFrame(3, "TPE1", 1, "G.E.M.邓紫棋")),
                Fixtures.mp3Frames(10, withXing = false),
                apeTag("Artist" to "G.E.M. 邓紫棋", "Title" to "多远都要在一起", "Album" to "新的心跳"),
            ),
        )
        assertThat(m.artists).containsExactly("G.E.M.邓紫棋")
        assertThat(m.title).isEqualTo("多远都要在一起")
        // What the main tag lacks still comes from the other one.
        assertThat(m.album).isEqualTo("新的心跳")
    }

    @Test
    fun `a flac file with an id3v2 tag in front takes its tags from the vorbis comments`() {
        val m = read(
            bytes(
                id3(3, textFrame(3, "TPE1", 1, "G.E.M. 邓紫棋"), textFrame(3, "TALB", 1, "新的心跳")),
                Fixtures.flac(listOf("TITLE=多远都要在一起", "ARTIST=G.E.M.邓紫棋")),
            ),
        )
        assertThat(m.artists).containsExactly("G.E.M.邓紫棋")
        assertThat(m.album).isEqualTo("新的心跳")
        assertThat(m.audio!!.format).isEqualTo(AudioFormat.FLAC)
    }

    @Test
    fun `an id3v1 tag only fills what the ape tag lacks`() {
        val v1 = ByteArray(128)
        Fixtures.ascii("TAG").copyInto(v1)
        "Old Song".toByteArray().copyInto(v1, 3)
        "Someone Els".toByteArray().copyInto(v1, 33)
        "Old Album".toByteArray().copyInto(v1, 63)
        val m = read(bytes(Fixtures.mp3Frames(10, withXing = false), apeTag("Artist" to "Someone Else", "Title" to "New Song"), v1))
        assertThat(m.artists).containsExactly("Someone Else")
        assertThat(m.title).isEqualTo("New Song")
        assertThat(m.album).isEqualTo("Old Album")
    }

    @Test
    fun `garbage does not crash`() {
        val m = read(ByteArray(5000) { (it * 31).toByte() })
        assertThat(m.title).isNull()
    }
}

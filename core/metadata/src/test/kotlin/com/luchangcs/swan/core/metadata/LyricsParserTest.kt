package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.lyrics.LyricsParser
import com.luchangcs.swan.core.metadata.text.TextDecoding
import org.junit.Test

class LyricsParserTest {
    @Test
    fun `basic lrc with tags, multiple time tags and gaps`() {
        val l = LyricsParser.parse(
            """
            [ti:海阔天空]
            [ar:BEYOND]
            [00:19.34]今天我
            [00:21.88]
            [00:22.99]寒夜里看雪飘过
            [01:00.00][00:30.5]重复
            """.trimIndent(),
        )
        assertThat(l.synced).isTrue()
        assertThat(l.tags["ti"]).isEqualTo("海阔天空")
        assertThat(l.lines.map { it.text }).containsExactly("今天我", "寒夜里看雪飘过", "重复", "重复").inOrder()
        assertThat(l.lines[0].startMs).isEqualTo(19_340)
        // The empty line ends the first line.
        assertThat(l.lines[0].endMs).isEqualTo(21_880)
        assertThat(l.lines[2].startMs).isEqualTo(30_500)
        assertThat(l.indexAt(23_000)).isEqualTo(1)
        assertThat(l.indexAt(1_000)).isEqualTo(-1)
    }

    @Test
    fun `same timestamp lines become translations`() {
        val l = LyricsParser.parse("[00:10.00]Hello\n[00:10.00]你好\n[00:12.00]World\n[00:12.00]世界")
        assertThat(l.lines).hasSize(2)
        assertThat(l.lines[0].translation).isEqualTo("你好")
        assertThat(l.hasTranslation).isTrue()
    }

    @Test
    fun `offset tag shifts lines earlier`() {
        val l = LyricsParser.parse("[offset:500]\n[00:10.00]a")
        assertThat(l.lines[0].startMs).isEqualTo(9_500)
    }

    @Test
    fun `enhanced lrc word timing`() {
        val l = LyricsParser.parse("[00:01.00]<00:01.00>我<00:01.40>爱<00:01.80>你<00:02.50>\n[00:03.00]next")
        val line = l.lines[0]
        assertThat(line.text).isEqualTo("我爱你")
        assertThat(line.words.map { it.text }).containsExactly("我", "爱", "你").inOrder()
        assertThat(line.words[0].endMs).isEqualTo(1_400)
        assertThat(line.words[2].endMs).isEqualTo(2_500)
    }

    @Test
    fun `ttml with spans and translation`() {
        val xml = """<?xml version="1.0"?><tt xmlns="http://www.w3.org/ns/ttml"><body><div>
            <p begin="00:01.000" end="00:03.000"><span begin="00:01.000" end="00:01.500">Hel</span><span begin="00:01.500" end="00:02.000">lo</span><span ttm:role="x-translation">你好</span></p>
            <p begin="4.5s" end="6s">World &amp; you</p></div></body></tt>"""
        val l = LyricsParser.parse(xml)
        assertThat(l.lines).hasSize(2)
        assertThat(l.lines[0].text).isEqualTo("Hello")
        assertThat(l.lines[0].translation).isEqualTo("你好")
        assertThat(l.lines[0].words).hasSize(2)
        assertThat(l.lines[1].startMs).isEqualTo(4_500)
        assertThat(l.lines[1].text).isEqualTo("World & you")
    }

    @Test
    fun `plain text lyrics are unsynced`() {
        val l = LyricsParser.parse("line one\nline two\n")
        assertThat(l.synced).isFalse()
        assertThat(l.lines.map { it.text }).containsExactly("line one", "line two")
    }

    @Test
    fun `lyric file encodings`() {
        val text = "[00:01.00]月亮代表我的心"
        assertThat(TextDecoding.decodeFile(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray())).isEqualTo(text)
        assertThat(TextDecoding.decodeFile(text.toByteArray(charset("GB18030")))).isEqualTo(text)
        assertThat(TextDecoding.decodeFile(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE))).isEqualTo(text)
        assertThat(TextDecoding.decodeFile(text.toByteArray(charset("Big5")))).isEqualTo(text.replace("月亮代表我的心", "月亮代表我的心"))
    }
}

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
    fun `word timing with square bracket tags inside the line`() {
        val l = LyricsParser.parse(
            "[00:14.453][02:03.269]Music...\n" +
                "[00:39.631]曾[00:39.895]经[00:40.208]天 真[00:40.672]的\n" +
                "[00:51.604]我[00:51.894]转[00:55.122]\n[01:00.000]end",
        )
        val line = l.lines.first { it.startMs == 39_631L }
        assertThat(line.text).isEqualTo("曾经天 真的")
        assertThat(line.words.map { it.text }).containsExactly("曾", "经", "天 真", "的").inOrder()
        assertThat(line.words.map { it.startMs }).containsExactly(39_631L, 39_895L, 40_208L, 40_672L).inOrder()
        assertThat(line.words[1].endMs).isEqualTo(40_208)
        val last = l.lines.first { it.startMs == 51_604L }
        assertThat(last.text).isEqualTo("我转")
        assertThat(last.words[1].endMs).isEqualTo(55_122)
        // Repeated leading tags are still one line at each time.
        assertThat(l.lines.filter { it.text == "Music..." }.map { it.startMs }).containsExactly(14_453L, 123_269L)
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
    fun `ttml word spans keep the spaces between words`() {
        val xml = """<tt><body><div><p begin="1s" end="3s"><span begin="1s" end="1.5s">Hello</span> <span begin="1.5s" end="2s">big</span>
            <span begin="2s" end="3s">world</span></p></div></body></tt>"""
        val line = LyricsParser.parse(xml).lines.single()
        assertThat(line.text).isEqualTo("Hello big world")
        assertThat(line.words.joinToString("") { it.text }).isEqualTo(line.text)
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

    @Test
    fun `credit lines are dropped for live lyrics but duet markers stay`() {
        val l = LyricsParser.parse(
            """
            [00:00.00]作词 : 林夕
            [00:00.50]作曲：陈小霞
            [00:01.00]Producer: Someone
            [00:01.50]Lyrics by：Ryan Tedder
            [00:12.00]合：啊 拥起落落
            [00:15.00]女：这次是我真的决定离开
            [03:00.00]混音 : 某人
            """.trimIndent(),
        )
        assertThat(l.lines.map { it.isCredit }).containsExactly(true, true, true, true, false, false, true).inOrder()
        val live = l.withoutCredits()
        assertThat(live.lines.map { it.text }).containsExactly("合：啊 拥起落落", "女：这次是我真的决定离开").inOrder()
        assertThat(live.indexAt(5_000)).isEqualTo(-1)
    }

    @Test
    fun `a speaker marker with the same timestamp is not a translation`() {
        val l = LyricsParser.parse("[01:18.73]等待也是种信念\n[01:19.71]女：\n[01:19.71]海的爱太深 时间太浅\n[01:25.12]爱你的心 怎能搁浅")
        assertThat(l.lines.map { it.text }).containsExactly("等待也是种信念", "女：", "海的爱太深 时间太浅", "爱你的心 怎能搁浅").inOrder()
        assertThat(l.lines.none { it.translation != null }).isTrue()
        assertThat(l.lines[1].isSpeaker).isTrue()
        // At 1:20 the sung line is current, not the marker.
        assertThat(l.lines[l.indexAt(80_000)].text).isEqualTo("海的爱太深 时间太浅")
        assertThat(l.withoutCredits().lines.map { it.text }).doesNotContain("女：")
    }

    @Test
    fun `credits with any short label are recognised around the lyrics`() {
        val l = LyricsParser.parse(
            """
            [00:00.00]世界上的另一个我 - 阿肆/郭采洁
            [00:01.09]词：阿肆
            [00:02.41]MIDI程序：韦伟
            [00:03.27]口哨：王佩君
            [00:03.47]录音：昊子/ARNY Wu（台湾）
            [00:04.26]混音棚：大陆桥声音工作室
            [00:09.57]郭：
            [00:17.57]上一秒我在台北看烟火
            """.trimIndent(),
            )
        assertThat(l.sungRange().first).isEqualTo(6)
        assertThat(l.withoutCredits().lines.map { it.text }).containsExactly("上一秒我在台北看烟火")
    }

    @Test
    fun `singer names before each line are not credits`() {
        val l = LyricsParser.parse(
            """
            [00:01.00]词：某人
            [00:10.00]周杰伦：窗外的麻雀
            [00:15.00]费玉清：在电线杆上多嘴
            [00:20.00]周杰伦：你说这一句
            [00:25.00]费玉清：很有夏天的感觉
            """.trimIndent(),
        )
        assertThat(l.sungRange()).isEqualTo(1..4)
    }

    @Test
    fun `leading title line is dropped for live lyrics`() {
        val l = LyricsParser.parse(
            """
            [ti:一剪梅]
            [ar:费玉清]
            [00:00.00]一剪梅 (Single Version) - 费玉清
            [00:08.42]词：娃娃
            [00:18.35]曲：陈信义（陈怡）
            [00:30.00]真情像草原广阔
            """.trimIndent(),
        )
        assertThat(l.withoutCredits().lines.map { it.text }).containsExactly("真情像草原广阔")
    }

    @Test
    fun `title line without tags is dropped when credits follow it`() {
        val l = LyricsParser.parse(
            """
            [00:02.00]万里长城永不倒 (大侠霍元甲) - 叶振棠 (Johnny Ip)
            [00:03.00]原曲：大侠霍元甲 - 叶振棠
            [00:04.00]词：卢国沾
            [00:05.00]音乐总监：某人
            [00:06.00]母带处理：某人
            [00:07.00]OP：某公司
            [00:08.00]古筝编写：某人
            [00:20.00]男女：昏睡百年
            [00:25.00]女：
            """.trimIndent(),
        )
        // The trailing "女：" marker stays in the sung range (it isn't a credit) but live lyrics skip markers.
        assertThat(l.sungRange().last).isEqualTo(l.lines.lastIndex)
        assertThat(l.withoutCredits().lines.map { it.text }).containsExactly("男女：昏睡百年")
    }

    @Test
    fun `credits from real sources are recognised however they are written`() {
        // A bare title, then credits; a role with a slash; harmony vocals ("合声", not a duet marker); English roles.
        fun sung(text: String) = LyricsParser.parse(text.trimIndent()).withoutCredits().lines.map { it.text }
        assertThat(
            sung(
                """
                [00:00.00]小幸运
                [00:05.00]词：田馥甄
                [00:10.00]曲：田馥甄
                [00:20.00]我听见雨滴落在青青草地
                """,
            ),
        ).containsExactly("我听见雨滴落在青青草地")
        assertThat(
            sung(
                """
                [00:00.00]慢慢喜欢你 - 莫文蔚
                [00:00.10]制作人：荒井十一
                [00:00.20]鼓/打击乐：荒井十一
                [00:00.30]合声 : 周杰伦
                [00:00.40]Engineered by：Charles Moniz
                [00:00.50]母带Master tape：全相彦
                [00:20.00]书里总爱写到喜出望外的傍晚
                """,
            ),
        ).containsExactly("书里总爱写到喜出望外的傍晚")
        // The film it's from and the title, before the credits.
        assertThat(
            sung(
                """
                [00:02.00]王子变青蛙电视原声带
                [00:04.00]迷魂计 Enticing Trick
                [00:07.00]演唱:183Club
                [00:20.00]你的三言两语 让我奉为圣经
                """,
            ),
        ).containsExactly("你的三言两语 让我奉为圣经")
        // A sung line with a colon and punctuation stays.
        assertThat(
            sung(
                """
                [00:10.00]他说：别哭，我还在
                [00:15.00]第二句
                """,
            ),
        ).hasSize(2)
    }

    @Test
    fun `a sung first line that contains the title is kept`() {
        val l = LyricsParser.parse(
            """
            [ti:Yesterday]
            [ar:The Beatles]
            [00:01.00]Yesterday, all my troubles seemed so far away
            [00:06.00]Now it looks as though they're here to stay
            """.trimIndent(),
        )
        assertThat(l.sungRange()).isEqualTo(0..1)
    }

    @Test
    fun `a title line made of the tags is dropped however it is joined`() {
        fun sung(header: String) = LyricsParser.parse(
            """
            [ti:琴师]
            [ar:音频怪物]
            [00:00.00]$header
            [00:01.50]君若无意
            """.trimIndent(),
        ).withoutCredits().lines.map { it.text }
        assertThat(sung("琴师-音频怪物")).containsExactly("君若无意")
        assertThat(sung("音频怪物 — 琴师")).containsExactly("君若无意")
        assertThat(sung("琴师 (Live) - 音频怪物")).containsExactly("君若无意")
        assertThat(sung("琴师")).containsExactly("君若无意")
        assertThat(sung("琴师弹起一首歌")).containsExactly("琴师弹起一首歌", "君若无意")
    }

    @Test
    fun `a sung line with a dash at the start is kept`() {
        val l = LyricsParser.parse(
            """
            [00:00.50]Here we go - again
            [00:05.00]Second line
            """.trimIndent(),
        )
        assertThat(l.withoutCredits().lines).hasSize(2)
    }

    @Test
    fun `a line timed as a whole is swept over its time, but not through a long gap after it`() {
        val l = LyricsParser.parse(
            """
            [00:10.00]一二三四五六七八
            [00:14.00]Slow line
            [00:16.00]
            [00:40.00]After the break
            """.trimIndent(),
        )
        // Up to the next line: spread over those 4 s.
        assertThat(l.sungFraction(0, 12_000)).isWithin(0.01f).of(0.5f)
        // An empty line marks where it ends: 2 s, whatever follows.
        assertThat(l.sungFraction(1, 15_000)).isWithin(0.01f).of(0.5f)
        // Nothing marks the end of the last line: done in the time such a short line takes, not at the song's end.
        assertThat(l.sungFraction(2, 43_000)).isEqualTo(1f)
    }

    @Test
    fun `a long gap before the next line doesn't stretch the sweep`() {
        val l = LyricsParser.parse("[00:00.00]四个汉字\n[00:30.00]Next")
        // Four syllables take a few seconds at most: lit well before the next line 30 s later.
        assertThat(l.sungFraction(0, 5_000)).isEqualTo(1f)
        assertThat(l.sungFraction(0, 1_000)).isGreaterThan(0f)
    }

    @Test
    fun `word timing sweeps word by word`() {
        val l = LyricsParser.parse("[00:01.00]<00:01.00>ab<00:02.00>cd<00:03.00>")
        assertThat(l.sungFraction(0, 1_500)).isWithin(0.01f).of(0.25f)
        assertThat(l.sungFraction(0, 2_000)).isWithin(0.01f).of(0.5f)
        assertThat(l.sungFraction(0, 3_000)).isEqualTo(1f)
    }
}

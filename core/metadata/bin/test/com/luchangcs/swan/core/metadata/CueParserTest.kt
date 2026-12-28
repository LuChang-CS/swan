package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.cue.CueParser
import com.luchangcs.swan.core.metadata.text.TextDecoding
import org.junit.Test

class CueParserTest {
    private val eac = """
        REM GENRE "Pop"
        REM DATE 1994
        REM DISCID 8A0B2C0D
        REM COMMENT "ExactAudioCopy v1.0"
        REM REPLAYGAIN_ALBUM_GAIN -7.50 dB
        PERFORMER "张信哲"
        TITLE "等待"
        FILE "张信哲 - 等待.wav" WAVE
          TRACK 01 AUDIO
            TITLE "等待"
            PERFORMER "张信哲"
            REM REPLAYGAIN_TRACK_GAIN -6.20 dB
            INDEX 01 00:00:00
          TRACK 02 AUDIO
            TITLE "过火"
            INDEX 00 04:10:50
            INDEX 01 04:12:00
          TRACK 03 AUDIO
            TITLE "Data"
          TRACK 04 DATA
            INDEX 01 60:00:00
          TRACK 05 AUDIO
            TITLE "宽容"
            INDEX 01 61:02:74
    """.trimIndent()

    @Test
    fun `album and track fields, index times, gains`() {
        val cue = CueParser.parse(eac)
        assertThat(cue.title).isEqualTo("等待")
        assertThat(cue.performer).isEqualTo("张信哲")
        assertThat(cue.genre).isEqualTo("Pop")
        assertThat(cue.date).isEqualTo("1994")
        assertThat(cue.albumGainDb).isEqualTo(-7.5f)
        val file = cue.files.single()
        assertThat(file.name).isEqualTo("张信哲 - 等待.wav")
        // Track 03 has no INDEX and track 04 is DATA: both are dropped.
        assertThat(file.tracks.map { it.number }).containsExactly(1, 2, 5).inOrder()
        assertThat(file.tracks.map { it.startMs }).containsExactly(0L, 252_000L, 3_662_986L).inOrder()
        assertThat(file.tracks[0].trackGainDb).isEqualTo(-6.2f)
        assertThat(file.tracks[1].performer).isNull()
    }

    @Test
    fun `one file per track, unquoted names and GBK files`() {
        val text = """
            TITLE "Live"
            FILE 01.flac WAVE
              TRACK 01 AUDIO
                INDEX 01 00:00:00
            FILE "02 Two.flac" WAVE
              TRACK 02 AUDIO
                INDEX 00 00:00:00
        """.trimIndent()
        val cue = CueParser.parse(TextDecoding.decodeFile(text.toByteArray(charset("GB18030"))))
        assertThat(cue.files.map { it.name }).containsExactly("01.flac", "02 Two.flac").inOrder()
        assertThat(cue.files[1].tracks.single().startMs).isEqualTo(0L)
        assertThat(CueParser.parse(TextDecoding.decodeFile("TITLE \"月亮代表我的心\"".toByteArray(charset("GB18030")))).title).isEqualTo("月亮代表我的心")
    }
}

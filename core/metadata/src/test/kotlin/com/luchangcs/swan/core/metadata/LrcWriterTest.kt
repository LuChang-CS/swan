package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.lyrics.EditableLine
import com.luchangcs.swan.core.metadata.lyrics.LrcWriter
import com.luchangcs.swan.core.metadata.lyrics.LyricsParser
import org.junit.Test

class LrcWriterTest {
    @Test fun writesTimestampsAndRoundTrips() {
        val lines = listOf(EditableLine(1_230, "第一句"), EditableLine(65_005, "Second"), EditableLine(65_005, "第二句"))
        val text = LrcWriter.write(lines, mapOf("ti" to "Song"))
        assertThat(text).isEqualTo("[ti:Song]\n[00:01.23]第一句\n[01:05.00]Second\n[01:05.00]第二句\n")
        val parsed = LyricsParser.parse(text)
        assertThat(parsed.synced).isTrue()
        assertThat(parsed.lines.map { it.startMs }).containsExactly(1_230L, 65_000L).inOrder()
        assertThat(LrcWriter.toEditable(parsed)).containsExactly(EditableLine(1_230, "第一句"), EditableLine(65_000, "Second"), EditableLine(65_000, "第二句")).inOrder()
    }

    @Test fun plainTextStartsUnsynced() {
        assertThat(LrcWriter.fromText("  a \n\n b ")).containsExactly(EditableLine(null, "a"), EditableLine(null, "b")).inOrder()
        assertThat(LrcWriter.write(listOf(EditableLine(null, "a"), EditableLine(2_000, "b")))).isEqualTo("a\n[00:02.00]b\n")
    }

    @Test fun wordTimingSurvivesEditingAndRestamping() {
        val parsed = LyricsParser.parse("[00:01.00]<00:01.00>Hel<00:01.50>lo<00:02.00>\n[00:05.00]next")
        val line = LrcWriter.toEditable(parsed).first()
        assertThat(line.words).hasSize(2)
        // Stamped half a second later: the words move with the line.
        val text = LrcWriter.write(listOf(line.at(1_500)))
        assertThat(text).isEqualTo("[00:01.50]<00:01.50>Hel<00:02.00>lo<00:02.50>\n")
        assertThat(LrcWriter.fromText(text).single().words.map { it.startMs }).containsExactly(1_500L, 2_000L).inOrder()
        assertThat(LyricsParser.parse(text).lines.single().words.map { it.text }).containsExactly("Hel", "lo").inOrder()
    }

    @Test fun pastedOffsetTagShiftsLinesLikePlayback() {
        val text = "[offset:500]\n[00:10.00]a\n[00:12.00]<00:12.00>b<00:12.40>c"
        assertThat(LrcWriter.fromText(text).map { it.timeMs }).isEqualTo(LyricsParser.parse(text).lines.map { it.startMs })
        assertThat(LrcWriter.fromText(text)[1].words.map { it.startMs }).containsExactly(11_500L, 11_900L).inOrder()
    }

    @Test fun breakMarkersSurviveTheEditor() {
        val text = "[00:10.00]a\n[00:20.00]\n[00:50.00]b"
        val editable = LrcWriter.toEditable(LyricsParser.parse(text))
        assertThat(editable).containsExactly(EditableLine(10_000, "a"), EditableLine(20_000, ""), EditableLine(50_000, "b")).inOrder()
        assertThat(LrcWriter.write(editable)).isEqualTo("$text\n")
        assertThat(LrcWriter.fromText(text)).isEqualTo(editable)
    }

    @Test fun halfTimedTextKeepsUntimedLinesInPlace() {
        val text = "[ti:Song]\n[00:01.00]one\ntwo\n[00:03.50][00:10.00]three\n<00:04.00>fo<00:04.50>ur"
        assertThat(LrcWriter.fromText(text)).containsExactly(
            EditableLine(1_000, "one"), EditableLine(null, "two"), EditableLine(3_500, "three"), EditableLine(10_000, "three"), EditableLine(null, "four"),
        ).inOrder()
    }
}

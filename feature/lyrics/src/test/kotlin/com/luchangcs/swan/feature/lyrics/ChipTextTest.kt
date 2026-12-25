package com.luchangcs.swan.feature.lyrics

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChipTextTest {
    @Test fun shortLineIsOnePiece() {
        assertThat(ChipText.chunks("彩裙荡")).containsExactly("彩裙荡")
        assertThat(ChipText.chunks("  Hello  ")).containsExactly("Hello")
    }

    @Test fun cjkSplitsIntoBalancedPieces() {
        assertThat(ChipText.chunks("伴君常开花一朵")).containsExactly("伴君常", "开花一朵").inOrder()
        assertThat(ChipText.chunks("难分又难舍")).containsExactly("难分", "又难舍").inOrder()
    }

    @Test fun punctuationIsABreakAndIsDropped() {
        assertThat(ChipText.chunks("此歌曲为没有填词的纯音乐，请您欣赏"))
            .containsExactly("此歌曲为", "没有填词", "的纯音乐", "请您欣赏").inOrder()
        assertThat(ChipText.chunks("啊，啊")).containsExactly("啊 啊")
    }

    @Test fun latinKeepsWordsTogether() {
        assertThat(ChipText.chunks("Let it be my love")).containsExactly("Let it", "be my", "love").inOrder()
    }

    @Test fun longWordIsHardSplit() {
        assertThat(ChipText.chunks("Supercalifragilistic")).containsExactly("Supercal", "ifragili", "stic").inOrder()
    }

    @Test fun mixedScripts() {
        assertThat(ChipText.chunks("我爱你 baby")).containsExactly("我爱你", "baby").inOrder()
    }

    @Test fun everyPieceFits() {
        listOf("当我们在一起的时候总是那么快乐无比", "Never gonna give you up, never gonna let you down", "東京の空は今日も青い")
            .forEach { line -> ChipText.chunks(line).forEach { assertThat(ChipText.width(it)).isAtMost(ChipText.DEFAULT_BUDGET) } }
    }

    @Test fun pieceAdvancesThroughTheLine() {
        assertThat(ChipText.indexAt(3, 1000, 4000, 900)).isEqualTo(0)
        assertThat(ChipText.indexAt(3, 1000, 4000, 2100)).isEqualTo(1)
        assertThat(ChipText.indexAt(3, 1000, 4000, 3999)).isEqualTo(2)
        assertThat(ChipText.indexAt(1, 0, null, 5)).isEqualTo(0)
    }

    @Test fun longOrOpenEndedLinesLoop() {
        assertThat(ChipText.indexAt(4, 0, null, 2_600)).isEqualTo(1)
        assertThat(ChipText.indexAt(4, 0, null, 10_100)).isEqualTo(0)
        assertThat(ChipText.indexAt(2, 0, 180_000, 5_100)).isEqualTo(0)
    }
}

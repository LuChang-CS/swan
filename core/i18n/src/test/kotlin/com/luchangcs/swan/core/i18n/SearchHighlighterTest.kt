package com.luchangcs.swan.core.i18n

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SearchHighlighterTest {
    private val highlighter = SearchHighlighter(Icu4jTransliteration::pinyinOf)

    private fun marked(text: String, query: String): String {
        val ranges = highlighter.ranges(text, SearchMatcher.prepare(query))
        return buildString {
            text.forEachIndexed { i, c ->
                val inside = ranges.any { i in it }
                if (inside && ranges.none { i - 1 in it }) append('[')
                append(c)
                if (inside && ranges.none { i + 1 in it }) append(']')
            }
        }
    }

    @Test
    fun `typed text is highlighted wherever it appears, ignoring case`() {
        assertThat(marked("Five Hundred Miles", "hun")).isEqualTo("Five [Hun]dred Miles")
        assertThat(marked("爱情转移 爱", "爱")).isEqualTo("[爱]情转移 [爱]")
    }

    @Test
    fun `full pinyin lights up the characters it spells, the last one possibly begun`() {
        assertThat(marked("周杰伦", "zhoujie")).isEqualTo("[周杰]伦")
        assertThat(marked("周杰伦", "zhou jie l")).isEqualTo("[周杰伦]")
        assertThat(marked("七里香", "lixiang")).isEqualTo("七[里香]")
    }

    @Test
    fun `initials light up characters and the first letters of words`() {
        assertThat(marked("周杰伦", "zjl")).isEqualTo("[周杰伦]")
        assertThat(marked("Five Hundred Miles", "fhm")).isEqualTo("[F]ive [H]undred [M]iles")
    }

    @Test
    fun `accents and spaces do not stop a match`() {
        assertThat(marked("Beyoncé", "beyonce")).isEqualTo("[Beyoncé]")
        assertThat(marked("Five Hundred Miles", "fivehun")).isEqualTo("[Five Hun]dred Miles")
    }

    @Test
    fun `nothing is highlighted when this text did not match`() {
        assertThat(marked("七里香", "zjl")).isEqualTo("七里香")
        assertThat(marked("Yellow", "")).isEqualTo("Yellow")
    }
}

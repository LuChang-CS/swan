package com.luchangcs.swan.core.i18n

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class SortKeyGeneratorTest {
    private val generator = SortKeyGenerator(Icu4jTransliteration)

    private fun sorted(vararg titles: String, kind: TextKind = TextKind.TITLE) =
        titles.sortedBy { generator.generate(it, kind).key }

    @Test
    fun `chinese is romanized to toneless pinyin`() {
        val info = generator.generate("周杰伦", TextKind.NAME)
        assertThat(info.romanized).isEqualTo("zhou jie lun")
        assertThat(info.initials).isEqualTo("zjl")
        assertThat(info.bucket).isEqualTo("Z")
    }

    @Test
    fun `chinese and latin interleave alphabetically`() {
        assertThat(sorted("Apologize", "爱情转移", "Billie", "阿杜", "白月光", "Adele"))
            .containsExactly("阿杜", "Adele", "爱情转移", "Apologize", "白月光", "Billie")
            .inOrder()
    }

    @Test
    fun `same syllable sorts by tone like a dictionary`() {
        assertThat(sorted("凤凰于飞", "风继续吹", "讽刺", "逢")).containsExactly("风继续吹", "逢", "讽刺", "凤凰于飞").inOrder()
    }

    @Test
    fun `kana and hangul at the start go to the hash bucket, kanji are read as chinese`() {
        assertThat(generator.generate("さくら").bucket).isEqualTo(SortInfo.OTHER_BUCKET)
        assertThat(generator.generate("사랑").bucket).isEqualTo(SortInfo.OTHER_BUCKET)
        assertThat(generator.generate("風の住む街").bucket).isEqualTo("F")
        assertThat(sorted("さくら", "Zebra", "1979").first()).isEqualTo("Zebra")
    }

    @Test
    fun `digits and symbols go to the hash bucket after Z`() {
        val info = generator.generate("1979")
        assertThat(info.bucket).isEqualTo(SortInfo.OTHER_BUCKET)
        assertThat(sorted("1979", "最后一页", "!!!", "Zebra")).containsExactly("Zebra", "最后一页", "!!!", "1979").inOrder()
    }

    @Test
    fun `numbers sort naturally`() {
        assertThat(sorted("Track 10", "Track 2", "Track 1")).containsExactly("Track 1", "Track 2", "Track 10").inOrder()
        assertThat(sorted("夜的钢琴曲 12", "夜的钢琴曲 5")).containsExactly("夜的钢琴曲 5", "夜的钢琴曲 12").inOrder()
    }

    @Test
    fun `leading articles are ignored only when enabled`() {
        assertThat(generator.generate("The Beatles", TextKind.NAME).bucket).isEqualTo("B")
        assertThat(generator.generate("A", TextKind.TITLE).bucket).isEqualTo("A")
        val keepArticles = SortKeyGenerator(Icu4jTransliteration, options = SortOptions(ignoredArticles = emptySet()))
        assertThat(keepArticles.generate("The Beatles").bucket).isEqualTo("T")
    }

    @Test
    fun `surname readings apply to names but not titles`() {
        assertThat(generator.generate("曾轶可", TextKind.NAME).romanized).isEqualTo("zeng yi ke")
        assertThat(generator.generate("单依纯", TextKind.NAME).romanized).startsWith("shan ")
        assertThat(generator.generate("曾经的你", TextKind.TITLE).romanized).isEqualTo("ceng jing de ni")
    }

    @Test
    fun `phrase dictionary fixes polyphones`() {
        assertThat(generator.generate("重庆森林").romanized).isEqualTo("chong qing sen lin")
        assertThat(generator.generate("长大以后").romanized).startsWith("zhang da")
        assertThat(generator.generate("乐与怒").bucket).isEqualTo("Y")
        assertThat(generator.generate("万里长城永不倒").romanized).isEqualTo("wan li chang cheng yong bu dao")
        assertThat(generator.generate("天高地厚").romanized).isEqualTo("tian gao di hou")
        assertThat(generator.generate("轻轻地告诉你").romanized).isEqualTo("qing qing de gao su ni")
        assertThat(generator.generate("甄嬛传").romanized).isEqualTo("zhen huan zhuan")
        assertThat(generator.generate("朴树", TextKind.NAME).romanized).isEqualTo("pu shu")
    }

    @Test
    fun `titles starting with the same character stay together`() {
        assertThat(sorted("爱是你我", "哀と悲", "哀と愁", "爱相随", "爱情"))
            .containsExactly("哀と悲", "哀と愁", "爱情", "爱是你我", "爱相随").inOrder()
        assertThat(sorted("可乐", "渴望", "可爱", "Kelly"))
            .containsExactly("可爱", "可乐", "渴望", "Kelly").inOrder()
    }

    @Test
    fun `u umlaut is written as v so it sorts after u`() {
        assertThat(generator.generate("绿光").romanized).isEqualTo("lv guang")
        assertThat(sorted("绿光", "路过")).containsExactly("路过", "绿光").inOrder()
    }

    @Test
    fun `accents fullwidth and brackets are normalized`() {
        assertThat(generator.generate("Señorita").romanized).isEqualTo("senorita")
        assertThat(generator.generate("Ａｂｃ").romanized).isEqualTo("abc")
        assertThat(generator.generate("《万里长城永不倒》").bucket).isEqualTo("W")
        assertThat(generator.generate("G.E.M.邓紫棋", TextKind.NAME).romanized).isEqualTo("g e m deng zi qi")
    }

    @Test
    fun `other scripts are transliterated`() {
        assertThat(generator.generate("いつも何度でも").romanized).startsWith("itsu")
        assertThat(generator.generate("風の住む街").bucket).isEqualTo("F")
        assertThat(generator.generate("Катюша").bucket).isEqualTo("K")
    }

    @Test
    fun `a kana reading in the sort tag of a Chinese title is ignored`() {
        val info = generator.generate("桃花诺", sortTag = "モモカ诺 (《ジョウコジョウカ》电视剧ヘンオマガリ)")
        assertThat(info.bucket).isEqualTo("T")
        assertThat(info.key).isEqualTo(generator.generate("桃花诺").key)
        // A Japanese title keeps its own kana reading.
        assertThat(generator.generate("さくら", sortTag = "サクラ").bucket).isEqualTo(SortInfo.OTHER_BUCKET)
    }

    @Test
    fun `sort tag wins over the displayed text`() {
        val info = generator.generate("周杰伦", TextKind.NAME, sortTag = "Jay Chou")
        assertThat(info.bucket).isEqualTo("J")
    }

    @Test
    fun `homophones get a stable tiebreak`() {
        val a = generator.generate("晴天")
        val b = generator.generate("情天")
        assertThat(a.romanized).isEqualTo(b.romanized)
        assertThat(a.key).isNotEqualTo(b.key)
    }

    @Test
    fun `search matches pinyin initials and original`() {
        val text = generator.generate("周杰伦", TextKind.NAME).searchText("周杰伦")
        listOf("zjl", "zhoujielun", "zhou jie", "周杰", "ZJL").forEach {
            assertThat(SearchMatcher.matches(text, SearchMatcher.prepare(it))).isTrue()
        }
        assertThat(SearchMatcher.matches(text, SearchMatcher.prepare("jay"))).isFalse()
        val english = generator.generate("Die With A Smile").searchText("Die With A Smile")
        assertThat(SearchMatcher.matches(english, SearchMatcher.prepare("with a smile"))).isTrue()
        assertThat(SearchMatcher.matches(english, SearchMatcher.prepare("dwas"))).isTrue()
    }

    @Test
    fun `pinyin matches from the start of a syllable, not from inside one`() {
        val text = generator.generate("致青春").searchText("致青春")
        listOf("qingchun", "chun", "zhiqing", "qc").forEach {
            assertThat(SearchMatcher.matches(text, SearchMatcher.prepare(it))).isTrue()
        }
        listOf("hun", "ingchun").forEach {
            assertThat(SearchMatcher.matches(text, SearchMatcher.prepare(it))).isFalse()
        }
    }

    /** Local helper: `SWAN_TITLES_FILE=/path ./gradlew :core:i18n:test` prints the romanization of each line. */
    @Test
    fun printReportForLocalLibrary() {
        val file = System.getenv("SWAN_TITLES_FILE")?.let { File(it) }?.takeIf { it.exists() } ?: return
        val out = File(System.getenv("SWAN_REPORT_FILE") ?: "build/romanization-report.txt")
        out.writeText(
            file.readLines().filter { it.isNotBlank() }.joinToString("\n") { line ->
                val (kind, text) = line.split('\t', limit = 2).let { if (it.size == 2) it[0] to it[1] else "T" to it[0] }
                val info = generator.generate(text, if (kind == "N") TextKind.NAME else TextKind.TITLE)
                "${info.bucket}\t$text\t${info.romanized}"
            },
        )
    }
}

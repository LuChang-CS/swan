package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.ibm.icu.text.Transliterator
import com.luchangcs.swan.core.data.scan.DiscoveredFile
import com.luchangcs.swan.core.data.scan.SongIndexer
import com.luchangcs.swan.core.data.settings.LibrarySettings
import com.luchangcs.swan.core.i18n.SortKeyGenerator
import com.luchangcs.swan.core.i18n.Transliteration
import com.luchangcs.swan.core.metadata.tags.AudioMetadata
import org.junit.Test
import java.text.Normalizer

class SongIndexerTest {
    private object Icu : Transliteration {
        private val han = Transliterator.getInstance("Han-Latin")
        private val any = Transliterator.getInstance("Any-Latin; Latin-ASCII; Lower")
        override fun pinyinOf(codePoint: Int): String? = Normalizer.normalize(
            synchronized(han) { han.transliterate(String(Character.toChars(codePoint))) }.lowercase().replace(Regex("[üǖǘǚǜ]"), "v"),
            Normalizer.Form.NFD,
        ).replace(Regex("\\p{Mn}+"), "").takeIf { it.all { c -> c in 'a'..'z' } && it.isNotEmpty() }
        override fun toLatin(text: String): String = synchronized(any) { any.transliterate(text) }
    }

    private val indexer = SongIndexer(SortKeyGenerator(Icu), LibrarySettings())
    private val file = DiscoveredFile("/sdcard/Music/Die With A Smile.flac", 1, 100, 1, 1, 250_000)

    @Test
    fun `multi value artists, featured artists and album artist`() {
        val s = indexer.index(
            file,
            AudioMetadata(
                title = "Die With A Smile (feat. Someone)",
                artists = listOf("Bruno Mars", "Lady Gaga"),
                albumArtists = listOf("Lady Gaga; Bruno Mars"),
                album = "Die With A Smile",
                genres = listOf("Pop", "Soul Ballad;Pop"),
            ),
        )
        assertThat(s.artists.map { it.name }).containsExactly("Bruno Mars", "Lady Gaga", "Someone").inOrder()
        assertThat(s.albumArtists.map { it.name }).containsExactly("Lady Gaga", "Bruno Mars").inOrder()
        assertThat(s.albumArtistText).isEqualTo("Lady Gaga / Bruno Mars")
        assertThat(s.albumGroupKey).isEqualTo("die with a smile\u0001lady gaga / bruno mars")
        assertThat(s.genres.map { it.name }).containsExactly("Pop", "Soul Ballad").inOrder()
        assertThat(s.folder).isEqualTo("/sdcard/Music")
    }

    @Test
    fun `fallbacks for missing tags`() {
        val s = indexer.index(file.copy(path = "/a/晴天.mp3"), AudioMetadata())
        assertThat(s.title).isEqualTo("晴天")
        assertThat(s.titleSort.bucket).isEqualTo("Q")
        assertThat(s.artists.single().name).isEqualTo(SongIndexer.UNKNOWN_ARTIST)
        assertThat(s.album).isNull()
        assertThat(s.albumGroupKey).isNull()
    }

    @Test
    fun `album artist falls back to first artist, or Various Artists for compilations`() {
        val single = indexer.index(file, AudioMetadata(title = "a", artists = listOf("周杰伦/费玉清"), album = "叶惠美"))
        assertThat(single.artists.map { it.name }).containsExactly("周杰伦", "费玉清").inOrder()
        assertThat(single.albumArtistText).isEqualTo("周杰伦")
        val comp = indexer.index(file, AudioMetadata(title = "a", artists = listOf("X"), album = "Hits", compilation = true))
        assertThat(comp.albumArtistText).isEqualTo(SongIndexer.VARIOUS_ARTISTS)
        // Placeholder album artists ("Various", "原声带") count as Various Artists, so they group and display alike.
        for (tag in listOf("Various", "VA", "原声带", "Original Soundtrack")) {
            val s = indexer.index(file, AudioMetadata(title = "a", artists = listOf("赵薇"), albumArtists = listOf(tag), album = "情深深雨濛濛"))
            assertThat(s.albumArtistText).isEqualTo(SongIndexer.VARIOUS_ARTISTS)
        }
    }

    @Test
    fun `without an album artist tag, an album is grouped by folder, disc folders included`() {
        fun song(path: String, artist: String, albumArtist: String? = null) = indexer.index(
            file.copy(path = path),
            AudioMetadata(title = path, artists = listOf(artist), albumArtists = listOfNotNull(albumArtist), album = "西游记"),
        )
        val a = song("/m/西游记/CD1/01.flac", "吴静")
        val b = song("/m/西游记/CD2/02.flac", "李玲玉")
        assertThat(a.albumGroupKey).isEqualTo(b.albumGroupKey)
        assertThat(song("/m/其他/03.flac", "吴静").albumGroupKey).isNotEqualTo(a.albumGroupKey)
        // Tagged album artists still tell same-titled albums apart, even in one folder.
        assertThat(song("/m/x/1.flac", "徐怀钰", "徐怀钰").albumGroupKey).isNotEqualTo(song("/m/x/2.flac", "林忆莲", "林忆莲").albumGroupKey)
    }

    @Test
    fun `artist names merge case-insensitively and search covers pinyin`() {
        assertThat(SongIndexer.nameKey(" BEYOND ")).isEqualTo(SongIndexer.nameKey("Beyond"))
        val s = indexer.index(file, AudioMetadata(title = "海阔天空", artists = listOf("Beyond"), album = "乐与怒"))
        assertThat(s.searchText).contains("hkt")
        assertThat(s.searchText.split('\u0002').any { com.luchangcs.swan.core.i18n.SearchMatcher.matches(it, com.luchangcs.swan.core.i18n.SearchMatcher.prepare("yueyunu")) }).isTrue()
    }
}

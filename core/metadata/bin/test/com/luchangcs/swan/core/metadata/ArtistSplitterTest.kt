package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.artists.ArtistSplitter
import org.junit.Test

class ArtistSplitterTest {
    private val splitter = ArtistSplitter()

    @Test
    fun `splits common separators`() {
        assertThat(splitter.split("周杰伦/费玉清")).containsExactly("周杰伦", "费玉清").inOrder()
        assertThat(splitter.split("Lady Gaga; Bruno Mars")).containsExactly("Lady Gaga", "Bruno Mars").inOrder()
        assertThat(splitter.split("王菲、那英")).containsExactly("王菲", "那英").inOrder()
        assertThat(splitter.split("A & B")).containsExactly("A", "B").inOrder()
        assertThat(splitter.split("A // B \\\\ C \\ D")).containsExactly("A", "B", "C", "D").inOrder()
    }

    @Test
    fun `splits feat words only as whole words`() {
        assertThat(splitter.split("Taylor Swift feat. Ed Sheeran")).containsExactly("Taylor Swift", "Ed Sheeran").inOrder()
        assertThat(splitter.split("A ft B")).containsExactly("A", "B").inOrder()
        assertThat(splitter.split("A (feat. B)")).containsExactly("A", "B").inOrder()
        assertThat(splitter.split("Daft Punk")).containsExactly("Daft Punk")
        assertThat(splitter.split("Feather")).containsExactly("Feather")
    }

    @Test
    fun `brackets that belong to a name are kept`() {
        assertThat(splitter.split("Inside Llewyn Davis (Original Soundtrack)")).containsExactly("Inside Llewyn Davis (Original Soundtrack)")
        assertThat(splitter.split("仙剑奇侠传 (电视原声带) / 胡歌")).containsExactly("仙剑奇侠传 (电视原声带)", "胡歌").inOrder()
        assertThat(splitter.split("A [feat. B]")).containsExactly("A", "B").inOrder()
    }

    @Test
    fun `exceptions are kept intact`() {
        assertThat(splitter.split("AC/DC")).containsExactly("AC/DC")
        assertThat(splitter.split("Simon & Garfunkel")).containsExactly("Simon & Garfunkel")
        assertThat(splitter.split("Earth, Wind & Fire & Someone")).containsExactly("Earth, Wind & Fire", "Someone").inOrder()
    }

    @Test
    fun `multi value lists are split and deduplicated`() {
        assertThat(splitter.split(listOf("Bruno Mars", "Lady Gaga", "bruno mars"))).containsExactly("Bruno Mars", "Lady Gaga").inOrder()
    }

    @Test
    fun `featured artists in titles`() {
        assertThat(splitter.featuredInTitle("Señorita (feat. Camila Cabello & X)")).containsExactly("Camila Cabello", "X").inOrder()
        assertThat(splitter.featuredInTitle("晴天")).isEmpty()
    }

    @Test
    fun `custom separators`() {
        val s = ArtistSplitter(separators = listOf(",", "x"), exceptions = emptyList())
        assertThat(s.split("A, B x C")).containsExactly("A", "B", "C").inOrder()
        assertThat(s.split("Xx")).containsExactly("Xx")
    }
}

package com.luchangcs.swan.core.playback

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BrowseTreeTest {
    @Test
    fun `a song in a list keeps the list it was tapped in`() {
        assertThat(BrowseTree.songId("album:12/345")).isEqualTo(345L)
        assertThat(BrowseTree.parentOf("album:12/345")).isEqualTo("album:12")
        assertThat(BrowseTree.parentOf("search:jay chou/7")).isEqualTo("search:jay chou")
    }

    @Test
    fun `a plain song id has no list`() {
        assertThat(BrowseTree.songId("345")).isEqualTo(345L)
        assertThat(BrowseTree.parentOf("345")).isEmpty()
    }

    @Test
    fun `lists play as a whole, songs inside them and browse-only folders don't`() {
        assertThat(BrowseTree.isPlayableFolder("album:12")).isTrue()
        assertThat(BrowseTree.isPlayableFolder("playlist:3")).isTrue()
        assertThat(BrowseTree.isPlayableFolder("favorites")).isTrue()
        assertThat(BrowseTree.isPlayableFolder("album:12/345")).isFalse()
        assertThat(BrowseTree.isPlayableFolder("albums")).isFalse()
        assertThat(BrowseTree.isPlayableFolder("root")).isFalse()
    }
}

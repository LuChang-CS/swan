package com.luchangcs.swan.feature.library

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.model.Folder
import org.junit.Test

class FolderTreeTest {
    private fun f(path: String, n: Int) = Folder(path, path.substringAfterLast('/'), n, null)

    private val tree = FolderTree(
        listOf(
            f("/storage/emulated/0/Music/Pop/Adele", 10),
            f("/storage/emulated/0/Music/Pop/Taylor", 5),
            f("/storage/emulated/0/Music/Rock", 3),
            f("/storage/emulated/0/Music", 2),
            f("/storage/emulated/0/Download", 1),
        ),
    )

    @Test fun startsAtTheCommonFolderAndCountsEverythingBelow() {
        assertThat(tree.root).isEqualTo("/storage/emulated/0")
        val top = tree.children(tree.root)
        assertThat(top.map { it.name }).containsExactly("Download", "Music").inOrder()
        val music = top.single { it.name == "Music" }
        assertThat(music.songCount).isEqualTo(20)
        assertThat(music.folderCount).isEqualTo(4)
        assertThat(tree.folder("/storage/emulated/0/Music")?.songCount).isEqualTo(2)
    }

    @Test fun foldersThatOnlyLeadOnAreSkipped() {
        val deep = FolderTree(listOf(f("/storage/emulated/0/a/b/c/Album1", 4), f("/storage/emulated/0/a/b/c/Album2", 6)))
        assertThat(deep.root).isEqualTo("/storage/emulated/0/a/b/c")
        assertThat(deep.children(deep.root).map { it.name }).containsExactly("Album1", "Album2")
        assertThat(deep.trail("/storage/emulated/0/a/b/c/Album1")).containsExactly("/storage/emulated/0/a/b/c", "/storage/emulated/0/a/b/c/Album1").inOrder()
        assertThat(deep.parent("/storage/emulated/0/a/b/c/Album1")).isEqualTo(deep.root)
    }

    @Test fun phoneAndMemoryCard() {
        val two = FolderTree(listOf(f("/storage/emulated/0/Music", 3), f("/storage/1A2B-3C4D/Music", 2)))
        assertThat(two.root).isEqualTo("/storage")
        // Each storage volume stays an entry of its own, named.
        val volumes = two.children("/storage")
        assertThat(volumes.map { it.path }).containsExactly("/storage/emulated/0", "/storage/1A2B-3C4D").inOrder()
        assertThat(volumes.map { it.name }).containsExactly(FolderTree.INTERNAL, "1A2B-3C4D").inOrder()
        assertThat(two.children("/storage/1A2B-3C4D").map { it.path }).containsExactly("/storage/1A2B-3C4D/Music")
    }

    @Test fun aSingleFolderIsShownAsAnEntry() {
        val one = FolderTree(listOf(f("/storage/emulated/0/Music", 12)))
        assertThat(one.root).isEqualTo("/storage/emulated/0")
        assertThat(one.children(one.root).map { it.path }).containsExactly("/storage/emulated/0/Music")
    }
}

package com.luchangcs.swan.core.data

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.data.backup.StagedFolder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StagedFolderTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun lyricsDir() = tmp.newFolder("lyrics").apply {
        File(this, "1.lrc").writeText("old one")
        File(this, "2.lrc").writeText("old two")
    }

    @Test
    fun `restored files replace all the old ones at once`() {
        val dir = lyricsDir()
        // Left behind by a restore that was interrupted: must not end up among the restored files.
        File(tmp.root, "lyrics.restoring").apply { mkdirs(); File(this, "9.lrc").writeText("stale") }
        StagedFolder(dir).apply {
            begin()
            write("2.lrc", "new two")
            write("3.lrc", "new three")
            commit()
        }
        assertThat(dir.list()!!.sorted()).containsExactly("2.lrc", "3.lrc").inOrder()
        assertThat(File(dir, "2.lrc").readText()).isEqualTo("new two")
        assertThat(tmp.root.list()!!.toList()).containsExactly("lyrics")
    }

    @Test
    fun `a restore that fails while writing keeps the old files`() {
        val dir = lyricsDir()
        val staged = StagedFolder(dir).apply { begin(); write("1.lrc", "new one") }
        // The rest of the restore failed: nothing written so far takes effect.
        staged.discard()
        assertThat(dir.list()!!.sorted()).containsExactly("1.lrc", "2.lrc").inOrder()
        assertThat(File(dir, "1.lrc").readText()).isEqualTo("old one")
        assertThat(tmp.root.list()!!.toList()).containsExactly("lyrics")
    }
}

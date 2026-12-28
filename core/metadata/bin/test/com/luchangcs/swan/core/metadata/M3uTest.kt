package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.playlist.M3u
import com.luchangcs.swan.core.metadata.playlist.M3uEntry
import com.luchangcs.swan.core.metadata.playlist.M3uPlaylist
import org.junit.Test

class M3uTest {
    @Test fun parsesExtendedM3u() {
        val p = M3u.parse(
            """
            ﻿#EXTM3U
            #PLAYLIST:夜晚
            #EXTINF:215,潘军 - 伴君常开花一朵
            /storage/emulated/0/Music/伴君常开花一朵.flac

            #EXTINF:-1,
            ../Other/a.mp3
            # comment
            plain.flac
            """.trimIndent(),
        )
        assertThat(p.name).isEqualTo("夜晚")
        assertThat(p.entries).containsExactly(
            M3uEntry("/storage/emulated/0/Music/伴君常开花一朵.flac", 215, "潘军 - 伴君常开花一朵"),
            M3uEntry("../Other/a.mp3", null, null),
            M3uEntry("plain.flac"),
        ).inOrder()
    }

    @Test fun normalizesWindowsPathsAndFileUrls() {
        assertThat(M3u.normalizeLocation("D:\\Music\\周杰伦\\晴天.flac")).isEqualTo("D:/Music/周杰伦/晴天.flac")
        assertThat(M3u.normalizeLocation("file:///storage/emulated/0/Music/A%20B.flac")).isEqualTo("/storage/emulated/0/Music/A B.flac")
        assertThat(M3u.normalizeLocation("file:///C:/Users/me/x+y.mp3")).isEqualTo("C:/Users/me/x+y.mp3")
    }

    @Test fun decodesGbkFiles() {
        val bytes = "#EXTM3U\nD:\\音乐\\晴天.mp3\n".toByteArray(charset("GB18030"))
        assertThat(M3u.parse(bytes).entries.single().location).isEqualTo("D:/音乐/晴天.mp3")
    }

    @Test fun writeThenParseRoundTrips() {
        val p = M3uPlaylist("My list", listOf(M3uEntry("/a/b.flac", 200, "X - Y"), M3uEntry("/c.mp3", 5, null)))
        val text = M3u.write(p)
        assertThat(text).startsWith("#EXTM3U\n#PLAYLIST:My list\n#EXTINF:200,X - Y\n/a/b.flac\n")
        assertThat(M3u.parse(text)).isEqualTo(p)
    }
}

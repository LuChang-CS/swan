package com.luchangcs.swan.core.metadata

import com.google.common.truth.Truth.assertThat
import com.luchangcs.swan.core.metadata.lyrics.LyricsParser
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.metadata.text.TextDecoding
import org.junit.Test
import java.io.File

/** Runs only when SWAN_MUSIC_DIR points at a real library: `SWAN_MUSIC_DIR=~/Music ./gradlew :core:metadata:test`. */
class LocalLibrarySmokeTest {
    @Test
    fun readsEveryFile() {
        val dir = System.getenv("SWAN_MUSIC_DIR")?.let(::File)?.takeIf { it.isDirectory } ?: return
        val audio = dir.walkTopDown().filter { it.isFile && it.extension.lowercase() in setOf("flac", "mp3", "m4a", "wav", "ape", "ogg", "opus", "aiff") }.toList()
        val started = System.nanoTime()
        val results = audio.map { it to runCatching { TagReader.read(it) } }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        val failures = results.filter { it.second.isFailure }
        val missingTitle = results.count { it.second.getOrNull()?.title == null }
        val missingDuration = results.count { it.second.getOrNull()?.audio?.durationMs == null }
        val multi = results.count { (it.second.getOrNull()?.artists?.size ?: 0) > 1 }
        val lrc = dir.walkTopDown().filter { it.extension == "lrc" }.toList()
        val lrcLines = lrc.sumOf { LyricsParser.parse(TextDecoding.decodeFile(it.readBytes())).lines.size }
        val report = buildString {
            appendLine("files=${audio.size} elapsed=${elapsedMs}ms failures=${failures.size} missingTitle=$missingTitle missingDuration=$missingDuration multiArtist=$multi")
            appendLine("lrc=${lrc.size} lrcLines=$lrcLines")
            failures.take(20).forEach { appendLine("FAIL ${it.first.name}: ${it.second.exceptionOrNull()}") }
            results.take(5).forEach { (f, r) -> appendLine("${f.name}: ${r.getOrNull()?.let { m -> "${m.title} | ${m.artists} | ${m.album} | ${m.audio}" }}") }
        }
        File(System.getenv("SWAN_REPORT_FILE") ?: "build/library-smoke.txt").writeText(report)
        assertThat(failures).isEmpty()
    }
}

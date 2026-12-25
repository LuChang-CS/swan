package com.luchangcs.swan.core.data.repository

import android.content.Context
import android.net.Uri
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.entity.LyricsSettingsEntity
import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.lyrics.Lyrics
import com.luchangcs.swan.core.metadata.lyrics.LyricsParser
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.metadata.text.TextDecoding
import com.luchangcs.swan.core.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class LyricsSource { FILE, EMBEDDED }

data class LoadedLyrics(val lyrics: Lyrics, val source: LyricsSource, val file: File?)

@Singleton
class LyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    db: SwanDatabase,
) {
    private val dao = db.userDataDao()

    /**
     * Synced lyrics win over unsynced ones; among equals, a lyrics file next to the song (or in [extraFolders])
     * wins over embedded lyrics because it is easier for users to fix.
     */
    suspend fun load(song: Song, extraFolders: List<String> = emptyList()): LoadedLyrics? = withContext(Dispatchers.IO) {
        val fromFile = lyricsFile(song.path, extraFolders)?.let { f ->
            runCatching { LyricsParser.parse(TextDecoding.decodeFile(f.readBytes())) }.getOrNull()
                ?.takeIf { it.lines.isNotEmpty() }?.let { LoadedLyrics(it, LyricsSource.FILE, f) }
        }
        if (fromFile?.lyrics?.synced == true) return@withContext fromFile
        val embedded = embeddedText(song)?.let { LyricsParser.parse(it) }?.takeIf { it.lines.isNotEmpty() }
            ?.let { LoadedLyrics(it, LyricsSource.EMBEDDED, null) }
        when {
            embedded?.lyrics?.synced == true -> embedded
            fromFile != null -> fromFile
            else -> embedded
        }
    }

    fun offset(songId: Long): Flow<Long> = dao.observeLyricsSettings(songId).map { it?.offsetMs ?: 0L }

    suspend fun setOffset(songId: Long, offsetMs: Long) = dao.upsertLyricsSettings(LyricsSettingsEntity(songId, offsetMs))

    private fun lyricsFile(path: String, extraFolders: List<String>): File? {
        val file = File(path)
        val base = file.nameWithoutExtension
        val dirs = listOfNotNull(file.parentFile) + extraFolders.map(::File)
        for (dir in dirs) {
            for (ext in EXTENSIONS) {
                val candidate = File(dir, "$base.$ext")
                if (candidate.canRead()) return candidate
            }
        }
        return null
    }

    private fun embeddedText(song: Song): String? = runCatching {
        val f = File(song.path)
        val meta = if (f.canRead()) {
            TagReader.read(f)
        } else {
            context.contentResolver.openFileDescriptor(Uri.parse(song.uri), "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { TagReader.read(FileChannelSource(it.channel) {}) }
            }
        }
        meta?.lyrics
    }.getOrNull()

    private companion object {
        val EXTENSIONS = listOf("lrc", "LRC", "ttml", "txt")
    }
}

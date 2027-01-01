package com.luchangcs.swan.core.data.repository

import android.content.Context
import android.net.Uri
import com.luchangcs.swan.core.data.settings.LyricsPreference
import com.luchangcs.swan.core.data.settings.SettingsRepository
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class LyricsSource { USER, FILE, EMBEDDED }

data class LoadedLyrics(val lyrics: Lyrics, val source: LyricsSource, val file: File?)

@Singleton
class LyricsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    db: SwanDatabase,
    private val settings: SettingsRepository,
) {
    private val dao = db.userDataDao()
    private val _version = MutableStateFlow(0)

    /** Bumped when lyrics are edited so open screens reload them. */
    val version: StateFlow<Int> = _version

    private val _edited = MutableSharedFlow<Long>(extraBufferCapacity = 16)
    /** Song ids whose lyrics were edited or reset in Swan. */
    val edited: SharedFlow<Long> = _edited

    /** Reloads whenever the song's lyrics are edited. */
    fun observe(song: Song): Flow<LoadedLyrics?> = combine(_version, settings.lyricsFolders, settings.lyricsPreference) { _, folders, pref -> folders to pref }
        .mapLatestCompat { (folders, pref) -> load(song, folders, pref) }

    private fun <T, R> Flow<T>.mapLatestCompat(transform: suspend (T) -> R): Flow<R> =
        @OptIn(ExperimentalCoroutinesApi::class) this.mapLatest(transform)

    /**
     * Lyrics edited in Swan always win. Otherwise, with both a lyrics file (next to the song or in [extraFolders]) and
     * embedded lyrics: [LyricsPreference.AUTO] takes the richer one (timed over plain, then word timing, then a
     * translation) and the file on a tie, because it is easier for users to fix; the other choices take that source
     * whenever it has lyrics.
     */
    suspend fun load(
        song: Song,
        extraFolders: List<String>? = null,
        preference: LyricsPreference? = null,
    ): LoadedLyrics? = withContext(Dispatchers.IO) {
        userFile(song.id).takeIf { it.canRead() }?.let { f ->
            runCatching { LyricsParser.parse(f.readText()) }.getOrNull()?.takeIf { it.lines.isNotEmpty() }?.let { return@withContext LoadedLyrics(it, LyricsSource.USER, f) }
        }
        val folders = extraFolders ?: settings.lyricsFolders.first()
        // A huge file named like the song is not lyrics (and would not fit in the search index).
        val fromFile = lyricsFile(song, folders)?.takeIf { it.length() <= MAX_LYRICS_BYTES }?.let { f ->
            runCatching { LyricsParser.parse(TextDecoding.decodeFile(f.readBytes())) }.getOrNull()
                ?.takeIf { it.lines.isNotEmpty() }?.let { LoadedLyrics(it, LyricsSource.FILE, f) }
        }
        val pref = preference ?: settings.lyricsPreference.first()
        if (pref == LyricsPreference.FILE && fromFile != null) return@withContext fromFile
        val embedded = embeddedText(song)?.let { LyricsParser.parse(it) }?.takeIf { it.lines.isNotEmpty() }
            ?.let { LoadedLyrics(it, LyricsSource.EMBEDDED, null) }
        when {
            pref == LyricsPreference.EMBEDDED && embedded != null -> embedded
            fromFile == null -> embedded
            embedded == null -> fromFile
            richness(embedded.lyrics) > richness(fromFile.lyrics) -> embedded
            else -> fromFile
        }
    }

    /** Timed beats plain; then word timing; then a translation. */
    private fun richness(l: Lyrics): Int =
        (if (l.synced) 4 else 0) + (if (l.hasWordTiming) 2 else 0) + (if (l.lines.any { it.translation != null }) 1 else 0)

    /** Saves lyrics edited in Swan (kept in app storage, so no file permission is needed). */
    suspend fun saveUserLyrics(songId: Long, text: String) = withContext(Dispatchers.IO) {
        userFile(songId).apply { parentFile?.mkdirs() }.writeText(text)
        _version.value++
        _edited.tryEmit(songId)
    }

    /** Edited lyrics were replaced wholesale (a restore): open screens load them again. */
    fun reloadAll() {
        _version.value++
    }

    /** The song's own lyrics (embedded, or its file) changed outside the lyrics editor, e.g. in the tag editor. */
    fun sourceChanged(songId: Long) {
        _version.value++
        _edited.tryEmit(songId)
    }

    suspend fun deleteUserLyrics(songId: Long) = withContext(Dispatchers.IO) {
        userFile(songId).delete()
        _version.value++
        _edited.tryEmit(songId)
    }

    fun hasUserLyrics(songId: Long): Boolean = userFile(songId).exists()

    private fun userFile(songId: Long) = File(File(context.filesDir, "lyrics"), "$songId.lrc")

    fun offset(songId: Long): Flow<Long> = dao.observeLyricsSettings(songId).map { it?.offsetMs ?: 0L }

    suspend fun setOffset(songId: Long, offsetMs: Long) = dao.upsertLyricsSettings(LyricsSettingsEntity(songId, offsetMs))

    /** `<file name>.lrc` next to the song; in extra folders also `<artist> - <title>`, `<title> - <artist>` and `<title>`. */
    private fun lyricsFile(song: Song, extraFolders: List<String>): File? {
        val file = File(song.path)
        val artist = song.artist.substringBefore(" / ").trim()
        if (song.isCueTrack) {
            // The file holds a whole album; look for per-track lyrics instead ("01 - Title.lrc", "Title.lrc", …).
            val n = song.trackNumber?.let { "%02d".format(it) }
            val local = listOfNotNull(
                n?.let { "$it - ${song.title}" }, n?.let { "$it. ${song.title}" }, n?.let { "$it ${song.title}" },
                "$artist - ${song.title}".takeIf { artist.isNotEmpty() }, song.title,
            ).map { it.replace(Regex("[\\\\/:*?\"<>|]"), "_") }
            file.parentFile?.let { dir -> for (name in local) EXTENSIONS.map { File(dir, "$name.$it") }.firstOrNull { it.canRead() }?.let { return it } }
        }
        val base = file.nameWithoutExtension.takeUnless { song.isCueTrack }
        if (base != null) file.parentFile?.let { dir -> EXTENSIONS.map { File(dir, "$base.$it") }.firstOrNull { it.canRead() }?.let { return it } }
        val names = listOfNotNull(base, "$artist - ${song.title}".takeIf { artist.isNotEmpty() }, "${song.title} - $artist".takeIf { artist.isNotEmpty() }, song.title)
            .map { it.replace(Regex("[\\\\/:*?\"<>|]"), "_") }
        for (dir in extraFolders.map(::File)) {
            for (name in names) {
                EXTENSIONS.map { File(dir, "$name.$it") }.firstOrNull { it.canRead() }?.let { return it }
            }
        }
        return null
    }

    private fun embeddedText(song: Song): String? = if (song.isCueTrack) null else runCatching {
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
        const val MAX_LYRICS_BYTES = 512 * 1024L
    }
}

package com.luchangcs.swan.core.data.repository

import android.util.Log
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.entity.LyricsIndexEntity
import com.luchangcs.swan.core.model.ScanState
import com.luchangcs.swan.core.model.Song
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** A song whose lyrics contain the query, with the first matching line. */
data class LyricsMatch(val song: Song, val line: String)

/**
 * Full-text lyrics search. The plain text of every song's lyrics (Swan-edited, .lrc / .ttml files, embedded) is kept in
 * `lyrics_index`, refreshed in the background after scans and when lyrics are edited in Swan.
 */
@Singleton
class LyricsSearch @Inject constructor(
    db: SwanDatabase,
    private val lyrics: LyricsRepository,
    private val library: LibraryRepository,
    private val scanner: LibraryScanner,
    private val settings: SettingsRepository,
) {
    private val dao = db.libraryDao()
    // Indexing is best effort: a song deleted by a concurrent scan (foreign key) must not crash the app.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Log.w(TAG, "indexing failed: $e") })
    private val lock = Mutex()
    private var started = false

    /** Starts keeping the index fresh (idempotent); the first refresh runs when the next scan finishes. */
    fun start() {
        if (started) return
        started = true
        // The index is stamped with the song files only: lyrics files added or changed next to unchanged songs are
        // picked up by a rebuild of the library, and everything is read again when the lyrics sources change.
        scope.launch {
            scanner.state.filter { it is ScanState.Finished }.collect {
                if ((it as ScanState.Finished).rebuilt) dao.invalidateLyricsIndex()
                refresh()
            }
        }
        scope.launch {
            combine(settings.lyricsFolders, settings.lyricsPreference) { a, b -> a to b }.drop(1).collect {
                dao.invalidateLyricsIndex()
                refresh()
            }
        }
        scope.launch {
            lyrics.edited.collect { id ->
                val song = library.songsByIds(listOf(id)).firstOrNull() ?: return@collect
                lock.withLock { index(listOf(song), mapOf(id to (dao.songEntity(id)?.modifiedAt ?: 0L) + INDEX_VERSION)) }
            }
        }
    }

    private suspend fun refresh() = lock.withLock {
        val stale = dao.staleLyrics(INDEX_VERSION)
        if (stale.isEmpty()) return@withLock
        val started = System.currentTimeMillis()
        val stamps = stale.associate { it.songId to it.modifiedAt }
        stale.chunked(BATCH).forEach { batch -> index(library.songsByIds(batch.map { it.songId }), stamps) }
        Log.i(TAG, "indexed lyrics of ${stale.size} songs in ${System.currentTimeMillis() - started}ms")
    }

    private suspend fun index(songs: List<Song>, stamps: Map<Long, Long>) {
        val entries = songs.map { song ->
            // Credit lines ("作词：…"), a leading "Title - Artist" line and "instrumental" placeholders are left out so they
            // don't match searches for names.
            val text = runCatching {
                lyrics.load(song)?.lyrics?.withoutCredits()?.lines
                    ?.filterNot { it.isCredit || INSTRUMENTAL.containsMatchIn(it.text) }
                    ?.joinToString("\n") { l -> listOfNotNull(l.text, l.translation).joinToString("\n") }
            }.getOrNull().orEmpty()
            LyricsIndexEntity(song.id, text.take(MAX_INDEXED_CHARS), stamps[song.id] ?: 0L)
        }
        // One by one is cheap here and lets a song removed meanwhile fail alone.
        entries.forEach { e -> runCatching { dao.upsertLyrics(listOf(e)) } }
    }

    suspend fun search(query: String, limit: Int = 30): List<LyricsMatch> = withContext(Dispatchers.IO) {
        val q = query.trim()
        // One Latin letter matches nearly everything; one Chinese character (爱, 你) is already a word.
        val wide = q.codePoints().allMatch { Character.UnicodeScript.of(it) in WIDE_SCRIPTS }
        if (q.isEmpty() || (q.length < 2 && !wide)) return@withContext emptyList()
        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val hits = dao.searchLyrics(escaped, limit)
        val songs = library.songsByIds(hits.map { it.songId }).associateBy { it.id }
        hits.mapNotNull { h ->
            val song = songs[h.songId] ?: return@mapNotNull null
            val line = h.text.lineSequence().firstOrNull { it.contains(q, ignoreCase = true) } ?: return@mapNotNull null
            LyricsMatch(song, line.trim())
        }
    }

    private companion object {
        val WIDE_SCRIPTS = setOf(Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL)
        const val TAG = "LyricsSearch"
        const val BATCH = 40
        /** Bump when what gets indexed changes, to rebuild the index. */
        const val INDEX_VERSION = 4L
        const val MAX_INDEXED_CHARS = 50_000
        /** "此歌曲为没有填词的纯音乐，请您欣赏" and similar lines that lyrics sources put in for instrumentals. */
        val INSTRUMENTAL = Regex("纯音乐.{0,3}请.{0,2}欣赏")
    }
}

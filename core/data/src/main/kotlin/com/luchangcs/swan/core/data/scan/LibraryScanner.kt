package com.luchangcs.swan.core.data.scan

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import androidx.room.withTransaction
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.text.SortKeys
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.entity.AlbumArtistEntity
import com.luchangcs.swan.core.database.entity.AlbumEntity
import com.luchangcs.swan.core.database.entity.ArtistEntity
import com.luchangcs.swan.core.database.entity.GenreEntity
import com.luchangcs.swan.core.database.entity.SongArtistEntity
import com.luchangcs.swan.core.database.entity.SongEntity
import com.luchangcs.swan.core.database.entity.SongGenreEntity
import com.luchangcs.swan.core.metadata.cue.CueParser
import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.text.TextDecoding
import com.luchangcs.swan.core.metadata.tags.AudioMetadata
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.ScanState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Incremental library scanner: discovers files, re-reads tags only for new / changed files (size or mtime),
 * and keeps songs, artists, albums and genres in sync.
 */
@Singleton
class LibraryScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SwanDatabase,
    private val settings: SettingsRepository,
    private val sortKeys: SortKeys,
    private val probers: Set<@JvmSuppressWildcards AudioProber>,
) {
    private val dao = db.libraryDao()
    private val mutex = Mutex()
    private val _state = MutableStateFlow<ScanState>(ScanState.Idle)
    val state: StateFlow<ScanState> = _state.asStateFlow()

    /** @param force re-read every file (used after changing separators / sort options). */
    suspend fun scan(force: Boolean = false): ScanState = mutex.withLock {
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            runCatching { doScan(force, started) }
                .onFailure { Log.e(TAG, "scan failed", it) }
                .getOrElse { ScanState.Failed(it.message ?: it.javaClass.simpleName) }
                .also { _state.value = it }
        }
    }

    private suspend fun doScan(force: Boolean, started: Long): ScanState {
        val libSettings = settings.currentLibrary()
        _state.value = ScanState.Running(0, 0, null)
        val discovered = MediaDiscovery(context).discover(libSettings)
        // External .cue sheets need file access to the folders (non-media files aren't visible otherwise).
        val cues = if (StorageAccess.hasAllFiles()) findCueSheets(discovered) else emptyMap()
        val index = dao.scanIndex().groupBy { it.path }
        val changed = discovered.filter { f ->
            val rows = index[f.path] ?: return@filter true
            val old = rows.first()
            val cue = cues[f.path]
            val expectedMtime = maxOf(f.modifiedAt, cue?.modifiedAt ?: 0L)
            val oldExternal = old.cue?.takeIf { it != SongEntity.CUE_EMBEDDED }
            force || old.size != f.size || old.modifiedAt != expectedMtime || oldExternal != cue?.path ||
                // Unknown length: retry, a prober (decoder pack) may have been installed since.
                (old.durationMs <= 0 && probers.isNotEmpty())
        }
        val discoveredPaths = discovered.mapTo(HashSet()) { it.path }
        // Files that moved or were renamed: reuse their rows so favorites, playlists and statistics follow them.
        val relinked = Relinker.match(
            removed = index.filterKeys { it !in discoveredPaths },
            added = discovered.filter { it.path !in index },
        )
        val relinkedIds = relinked.values.flatten().mapTo(HashSet()) { it.id }
        val removedIds = index.values.flatten().filter { it.path !in discoveredPaths && it.id !in relinkedIds }.map { it.id }

        val indexer = SongIndexer(sortKeys.generator(libSettings), libSettings)
        val writer = Writer()
        writer.preload()
        var added = 0
        var updated = 0
        var processed = 0
        changed.chunked(BATCH).forEach { batch ->
            val parsed = coroutineScope {
                batch.map { f -> async(Dispatchers.IO.limitedParallelism(4)) { f to readTags(f) } }.awaitAll()
            }
            db.withTransaction {
                parsed.forEach { (file, meta) ->
                    val rows = relinked[file.path] ?: index[file.path].orEmpty()
                    val tags = meta ?: AudioMetadata()
                    val external = cues[file.path]
                    val slices = external?.slices
                        ?: tags.cueSheet?.let { text -> runCatching { CueMatcher.embedded(CueParser.parse(text)) }.getOrNull() }
                    if (slices.isNullOrEmpty()) {
                        val keep = rows.minByOrNull { it.startMs }
                        rows.filter { it.id != keep?.id }.map { it.id }.takeIf { it.isNotEmpty() }?.let { dao.deleteSongs(it) }
                        if (writer.write(indexer.index(file, tags), keep?.id)) added++ else updated++
                    } else {
                        // Reuse rows by start time so favorites, play counts and playlist entries survive a rescan.
                        val matches = slices.associateWith { sl -> rows.firstOrNull { abs(it.startMs - sl.startMs) < CUE_MATCH_MS } }
                        val used = matches.values.mapNotNullTo(HashSet()) { it?.id }
                        rows.filter { it.id !in used }.map { it.id }.takeIf { it.isNotEmpty() }?.let { dao.deleteSongs(it) }
                        val fileDuration = tags.audio?.durationMs?.takeIf { it > 0 } ?: file.durationMs ?: 0L
                        val modifiedAt = maxOf(file.modifiedAt, external?.modifiedAt ?: 0L)
                        for ((sl, row) in matches) {
                            val trackTags = CueMatcher.trackMetadata(tags, sl, fileDuration)
                            val song = indexer.index(file, trackTags)
                            val cue = Cue(sl.startMs, sl.endMs, external?.path ?: SongEntity.CUE_EMBEDDED, modifiedAt, trackTags.audio?.durationMs ?: 0L)
                            if (writer.write(song, row?.id, cue)) added++ else updated++
                        }
                    }
                }
            }
            processed += batch.size
            _state.value = ScanState.Running(processed, changed.size, batch.last().path.substringAfterLast('/'))
        }
        db.withTransaction {
            if (removedIds.isNotEmpty()) removedIds.chunked(500).forEach { dao.deleteSongs(it) }
            dao.deleteOrphanAlbums()
            dao.deleteOrphanGenres()
            dao.deleteOrphanArtists()
        }
        settings.setLastScanAt(System.currentTimeMillis())
        val elapsed = System.currentTimeMillis() - started
        Log.i(TAG, "scan: ${discovered.size} files, +$added ~$updated -${removedIds.size} (moved ${relinked.size}) in ${elapsed}ms")
        return ScanState.Finished(added, updated, removedIds.size, discovered.size, elapsed)
    }

    /** An external sheet that splits one audio file. */
    private class ExternalCue(val path: String, val modifiedAt: Long, val slices: List<CueSlice>)

    /** How a CUE track is written: its slice, where the sheet came from, and the track's own length. */
    private class Cue(val startMs: Long, val endMs: Long?, val source: String, val modifiedAt: Long, val durationMs: Long)

    private fun findCueSheets(discovered: List<DiscoveredFile>): Map<String, ExternalCue> {
        val out = HashMap<String, ExternalCue>()
        discovered.groupBy { it.path.substringBeforeLast('/') }.forEach { (dir, files) ->
            val sheets = File(dir).listFiles { f -> f.isFile && f.name.endsWith(".cue", ignoreCase = true) && f.length() < MAX_CUE_BYTES } ?: return@forEach
            val audio = files.map { it.path }
            for (cf in sheets.sortedBy { it.name }) {
                val sheet = runCatching { CueParser.parse(TextDecoding.decodeFile(cf.readBytes())) }
                    .onFailure { Log.w(TAG, "cue: ${cf.path}: $it") }.getOrNull() ?: continue
                CueMatcher.match(sheet, dir, cf.nameWithoutExtension, audio).forEach { (path, slices) ->
                    out.putIfAbsent(path, ExternalCue(cf.path, cf.lastModified(), slices))
                }
            }
        }
        return out
    }

    private fun readTags(file: DiscoveredFile): AudioMetadata? = runCatching {
        val f = File(file.path)
        if (f.canRead()) {
            TagReader.read(f)
        } else {
            val id = file.mediaStoreId ?: return null
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { input ->
                    TagReader.read(FileChannelSource(input.channel) {}, extensionHint = f.extension.lowercase())
                }
            }
        }
    }.onFailure { Log.w(TAG, "tags: ${file.path}: $it") }.getOrNull()

    /** Applies [IndexedSong]s to the database, caching artist / album / genre ids for the whole scan. */
    private inner class Writer {
        private val artistIds = HashMap<String, Long>()
        private val albumIds = HashMap<String, Long>()
        private val genreIds = HashMap<String, Long>()

        suspend fun preload() {
            dao.allArtists().forEach { artistIds[it.nameKey] = it.id }
            dao.allAlbums().forEach { albumIds[it.groupKey] = it.id }
        }

        /** @return true if the song was inserted, false if updated. */
        suspend fun write(s: IndexedSong, existingId: Long?, cue: Cue? = null): Boolean {
            val albumId = s.albumGroupKey?.let { key -> albumIds[key] ?: insertAlbum(s, key) }
            val m = s.meta
            val a = m.audio
            // Formats like WMA, TAK or DSD where our reader has no duration: ask the decoder pack, if installed.
            val probed = if (cue == null && (a?.durationMs ?: 0L) <= 0 && (s.file.durationMs ?: 0L) <= 0) probers.firstNotNullOfOrNull { runCatching { it.probe(s.file.path) }.getOrNull() } else null
            val previous = existingId?.let { dao.songEntity(it) }
            val entity = SongEntity(
                id = existingId ?: 0,
                path = s.file.path,
                mediaStoreId = s.file.mediaStoreId,
                folder = s.folder,
                size = s.file.size,
                modifiedAt = cue?.modifiedAt ?: s.file.modifiedAt,
                addedAt = previous?.addedAt ?: s.file.addedAt,
                title = s.title,
                titleKey = s.titleSort.key,
                titleBucket = s.titleSort.bucket,
                titleSortOverride = previous?.titleSortOverride,
                titleSortTag = m.titleSort,
                artistText = s.artistText,
                artistKey = s.artists.first().sort.key,
                artistSortTag = m.artistSort,
                albumArtistText = s.albumArtistText,
                album = s.album,
                albumKey = s.albumSort?.key,
                albumSortTag = m.albumSort,
                albumId = albumId,
                genreText = s.genres.joinToString(" / ") { it.name }.ifEmpty { null },
                composerText = s.composers.joinToString(" / ") { it.name }.ifEmpty { null },
                lyricistText = s.lyricists.joinToString(" / ") { it.name }.ifEmpty { null },
                year = m.year,
                date = m.date,
                trackNumber = m.trackNumber,
                trackTotal = m.trackTotal,
                discNumber = m.discNumber,
                discTotal = m.discTotal,
                durationMs = cue?.durationMs ?: a?.durationMs?.takeIf { it > 0 } ?: s.file.durationMs?.takeIf { it > 0 } ?: probed?.durationMs ?: 0,
                format = a?.format?.takeIf { it != com.luchangcs.swan.core.metadata.tags.AudioFormat.UNKNOWN }?.label
                    ?: s.file.path.substringAfterLast('.').uppercase(),
                sampleRate = a?.sampleRate ?: probed?.sampleRate,
                bitDepth = a?.bitDepth,
                channels = a?.channels,
                bitrate = a?.bitrate,
                lossless = a?.lossless ?: false,
                trackGain = m.replayGain?.trackGainDb,
                trackPeak = m.replayGain?.trackPeak,
                albumGain = m.replayGain?.albumGainDb,
                albumPeak = m.replayGain?.albumPeak,
                hasArt = m.hasPicture,
                hasEmbeddedLyrics = !m.lyrics.isNullOrBlank(),
                comment = m.comment,
                searchText = s.searchText,
                startMs = cue?.startMs ?: 0,
                endMs = cue?.endMs,
                cue = cue?.source,
            )
            val songId = if (existingId == null) dao.insertSong(entity) else existingId.also { dao.updateSong(entity) }

            dao.clearSongArtists(songId)
            val links = mutableListOf<SongArtistEntity>()
            for ((names, role) in listOf(
                s.artists to ArtistRole.ARTIST, s.albumArtists to ArtistRole.ALBUM_ARTIST,
                s.composers to ArtistRole.COMPOSER, s.lyricists to ArtistRole.LYRICIST,
            )) {
                names.forEachIndexed { i, n -> links += SongArtistEntity(songId, artistId(n), role.ordinal, i) }
            }
            dao.insertSongArtists(links)

            dao.clearSongGenres(songId)
            dao.insertSongGenres(s.genres.map { SongGenreEntity(songId, genreId(it)) })
            return existingId == null
        }

        private suspend fun artistId(n: IndexedName): Long = artistIds[n.key] ?: run {
            val id = dao.insertArtist(ArtistEntity(name = n.name, nameKey = n.key, sortKey = n.sort.key, bucket = n.sort.bucket, searchText = n.sort.searchText(n.name)))
                .takeIf { it > 0 } ?: dao.artistByKey(n.key)!!.id
            artistIds[n.key] = id
            id
        }

        private suspend fun genreId(n: IndexedName): Long = genreIds[n.key] ?: run {
            val id = dao.insertGenre(GenreEntity(name = n.name, nameKey = n.key, sortKey = n.sort.key, bucket = n.sort.bucket))
                .takeIf { it > 0 } ?: dao.genreByKey(n.key)!!.id
            genreIds[n.key] = id
            id
        }

        private suspend fun insertAlbum(s: IndexedSong, key: String): Long {
            val sort = s.albumSort!!
            val entity = AlbumEntity(
                title = s.album!!,
                artistText = s.albumArtistText.orEmpty(),
                groupKey = key,
                sortKey = sort.key,
                bucket = sort.bucket,
                artistKey = s.albumArtists.firstOrNull()?.sort?.key.orEmpty(),
                searchText = sort.searchText(s.album) + "\u0002" + s.albumArtists.joinToString("\u0002") { it.sort.searchText(it.name) },
                year = s.meta.year,
            )
            val id = dao.insertAlbum(entity).takeIf { it > 0 } ?: dao.albumByKey(key)!!.id
            dao.insertAlbumArtists(s.albumArtists.mapIndexed { i, n -> AlbumArtistEntity(id, artistId(n), i) })
            albumIds[key] = id
            return id
        }
    }

    private companion object {
        const val TAG = "LibraryScanner"
        const val BATCH = 50
        const val CUE_MATCH_MS = 50L
        const val MAX_CUE_BYTES = 1_000_000L
    }
}

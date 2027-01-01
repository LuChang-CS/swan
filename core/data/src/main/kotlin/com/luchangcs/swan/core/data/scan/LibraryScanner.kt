package com.luchangcs.swan.core.data.scan

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import androidx.room.withTransaction
import com.luchangcs.swan.core.data.settings.LibrarySettings
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.text.SortKeys
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.dao.AlbumSongPathRow
import com.luchangcs.swan.core.database.dao.ScanIndexRow
import com.luchangcs.swan.core.database.entity.AlbumArtistEntity
import com.luchangcs.swan.core.database.entity.AlbumEntity
import com.luchangcs.swan.core.database.entity.ArtistEntity
import com.luchangcs.swan.core.database.entity.GenreEntity
import com.luchangcs.swan.core.database.entity.SongArtistEntity
import com.luchangcs.swan.core.database.entity.SongEntity
import com.luchangcs.swan.core.database.entity.SongGenreEntity
import com.luchangcs.swan.core.i18n.SortKeyGenerator
import com.luchangcs.swan.core.i18n.TextKind
import com.luchangcs.swan.core.metadata.cue.CueParser
import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.tags.AudioFormat
import com.luchangcs.swan.core.metadata.tags.AudioMetadata
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.metadata.text.TextDecoding
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.ScanState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicBoolean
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Files read at the same time (one limit for the whole scan: a new limited view per file wouldn't limit anything). */
    private val readers = Dispatchers.IO.limitedParallelism(4)

    /** Missing songs the last scan kept back until the user confirms (see [ScanState.Finished.held]). */
    @Volatile private var held: List<Long> = emptyList()

    private val queued = AtomicBoolean(false)

    /**
     * Starts a scan that keeps going when the screen that asked for it is closed. Requests made while one is already
     * waiting to start are folded into it (a burst of file changes rescans once).
     */
    fun scanInBackground(force: Boolean = false, allowRemoval: Boolean = false): Job? {
        if (!force && !allowRemoval && !queued.compareAndSet(false, true)) return null
        return scope.launch {
            mutex.withLock { queued.set(false) }
            scan(force, allowRemoval)
        }
    }

    private val _removed = MutableSharedFlow<List<Long>>(extraBufferCapacity = 4)
    /** Ids of songs a scan (or a confirmed removal) took out of the library, e.g. to drop them from the play queue. */
    val removed: SharedFlow<List<Long>> = _removed

    /**
     * @param force re-read every file (used after changing separators / sort options).
     * @param allowRemoval the user changed which folders / lengths count, so many songs may leave the library at once.
     */
    suspend fun scan(force: Boolean = false, allowRemoval: Boolean = false): ScanState = mutex.withLock {
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            // An index made by an older version (e.g. before albums without an album artist were grouped by folder)
            // is rebuilt once.
            val outdated = settings.libraryIndexVersion() < INDEX_VERSION
            val result = try {
                doScan(force || outdated, allowRemoval, started).also {
                    if (outdated && it is ScanState.Finished) settings.setLibraryIndexVersion(INDEX_VERSION)
                }
            } catch (e: CancellationException) {
                _state.value = ScanState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "scan failed", e)
                ScanState.Failed(e.message ?: e.javaClass.simpleName)
            }
            result.also { _state.value = it }
        }
    }

    /** Removes the songs [held] back by the last scan, with their favorites, playlist entries and statistics. */
    suspend fun removeHeld() = mutex.withLock {
        withContext(Dispatchers.IO) {
            val ids = held
            held = emptyList()
            db.withTransaction {
                ids.chunked(500).forEach { dao.deleteSongs(it) }
                dao.deleteOrphanAlbums()
                dao.deleteOrphanGenres()
                dao.deleteOrphanArtists()
            }
            if (ids.isNotEmpty()) _removed.tryEmit(ids)
            (_state.value as? ScanState.Finished)?.let { _state.value = it.copy(removed = it.removed + ids.size, held = 0) }
        }
    }

    /**
     * How many songs now in the library a scan with the folder and length filters of [next] would take out; their
     * favorites, playlist places and play counts go with them, so the user is asked first.
     */
    suspend fun songsLeaving(next: LibrarySettings): Int = withContext(Dispatchers.IO) {
        if (!StorageAccess.hasAudioAccess(context)) return@withContext 0
        val discovery = MediaDiscovery(context)
        val rows = dao.scanIndex()
        val index = rows.groupBy { it.path }
        val current = settings.currentLibrary()
        val now = withinMinimum(discovery.discover(current) ?: return@withContext 0, index, current).mapTo(HashSet()) { it.path }
        val after = withinMinimum(discovery.discover(next) ?: return@withContext 0, index, next).mapTo(HashSet()) { it.path }
        val mounted = mountedRoots()
        val allFiles = StorageAccess.hasAllFiles()
        rows.distinctBy { it.id }.count { it.path in now && isMissing(it, after, mounted, allFiles) }
    }

    /** Keeps the [held] songs for now; they are offered again after the next scan if still missing. */
    fun keepHeld() {
        held = emptyList()
        (_state.value as? ScanState.Finished)?.let { _state.value = it.copy(held = 0) }
    }

    /**
     * MediaStore doesn't know the length of every format (DSF, TAK…), so those pass discovery's length check; once the
     * library knows their length, they still have to meet the minimum (as when they were first read).
     */
    private fun withinMinimum(discovered: List<DiscoveredFile>, index: Map<String, List<ScanIndexRow>>, s: LibrarySettings) =
        discovered.filter { f ->
            if ((f.durationMs ?: 0L) > 0) return@filter true
            val row = index[f.path]?.singleOrNull()?.takeIf { it.cue == null } ?: return@filter true
            row.durationMs !in 1 until s.minDurationSec * 1000L
        }

    private fun isMissing(row: ScanIndexRow, discoveredPaths: Set<String>, mounted: Set<String>, allFiles: Boolean): Boolean =
        row.path !in discoveredPaths &&
            // An SD card or USB drive that isn't plugged in: its songs come back with it.
            volumeRoot(row.path).let { it == null || it in mounted } &&
            // Files only found by walking folders (formats MediaStore skips, songs in the user's music folders it
            // doesn't index) are invisible, not gone, without file access.
            (allFiles || (row.mediaStoreId != null && row.path.substringAfterLast('.').lowercase() !in MediaDiscovery.EXTRA_EXTENSIONS))

    private suspend fun doScan(force: Boolean, allowRemoval: Boolean, started: Long): ScanState {
        // Without access MediaStore just looks empty; scanning would delete the whole library with its favorites.
        if (!StorageAccess.hasAudioAccess(context)) {
            Log.w(TAG, "no storage permission: library left untouched")
            return ScanState.NoPermission
        }
        val libSettings = settings.currentLibrary()
        // Progress shows only when there is work to show: the first scan, a rebuild, or files that changed. A check
        // that finds nothing new (every start, a pull to refresh) stays quiet instead of flashing a progress bar.
        val index = dao.scanIndex().groupBy { it.path }
        if (force || index.isEmpty()) _state.value = ScanState.Running(0, 0, null)
        val discovered = withinMinimum(MediaDiscovery(context).discover(libSettings) ?: return ScanState.Failed("MediaStore unavailable"), index, libSettings)
        val allFiles = StorageAccess.hasAllFiles()
        // External .cue sheets need file access to the folders (non-media files aren't visible otherwise).
        val cues = if (allFiles) findCueSheets(discovered) else emptyMap()
        val changed = discovered.filter { f ->
            val rows = index[f.path] ?: return@filter true
            val old = rows.first()
            // Sheets can't be read without file access: keep the tracks as they are instead of merging them back.
            if (!allFiles && old.cue != null && old.cue != SongEntity.CUE_EMBEDDED) return@filter false
            val cue = cues[f.path]
            val expectedMtime = maxOf(f.modifiedAt, cue?.modifiedAt ?: 0L)
            val oldExternal = old.cue?.takeIf { it != SongEntity.CUE_EMBEDDED }
            force || old.size != f.size || old.modifiedAt != expectedMtime || oldExternal != cue?.path ||
                // Unknown length: retry, a prober (decoder pack) may have been installed since.
                (old.durationMs <= 0 && probers.isNotEmpty())
        }
        if (changed.isNotEmpty()) _state.value = ScanState.Running(0, changed.size, null)
        val discoveredPaths = discovered.mapTo(HashSet()) { it.path }
        val mounted = mountedRoots()
        // Files that moved or were renamed: reuse their rows so favorites, playlists and statistics follow them. Only
        // files that are really gone can have moved: songs on a card that isn't plugged in keep their rows for when it is.
        val relinked = Relinker.match(
            removed = index.filterValues { rows -> isMissing(rows.first(), discoveredPaths, mounted, allFiles) },
            added = discovered.filter { it.path !in index },
        )
        val relinkedIds = relinked.values.flatten().mapTo(HashSet()) { it.id }
        // A hidden file that moved stays hidden under its new path.
        val hiddenMoves = relinked.mapNotNull { (newPath, rows) -> rows.firstOrNull { it.path in libSettings.hiddenFiles }?.let { it.path to newPath } }
        val hiddenPaths = libSettings.hiddenFiles - hiddenMoves.map { it.first }.toSet() + hiddenMoves.map { it.second }
        if (hiddenMoves.isNotEmpty()) {
            settings.updateLibrary { it.copy(hiddenFiles = it.hiddenFiles - hiddenMoves.map { m -> m.first }.toSet() + hiddenMoves.map { m -> m.second }) }
        }
        val missing = index.values.flatten().filter { row -> row.id !in relinkedIds && isMissing(row, discoveredPaths, mounted, allFiles) }
        val total = index.values.sumOf { it.size }
        val hold = !allowRemoval && missing.isNotEmpty() &&
            (discovered.isEmpty() || missing.size >= MASS_REMOVAL_MIN && missing.size * 4 > total)
        val removedIds = if (hold) emptyList() else missing.map { it.id }
        held = if (hold) missing.map { it.id } else emptyList()
        if (hold) Log.w(TAG, "${missing.size} of $total songs are missing: kept until confirmed")

        val indexer = SongIndexer(sortKeys.generator(libSettings), libSettings)
        // A forced scan re-reads every file: also refresh the order of artists, albums and genres that already exist
        // (sort options or the sort key format may have changed).
        val writer = Writer(hiddenPaths, refreshSort = force)
        writer.preload()
        var added = 0
        var updated = 0
        var processed = 0
        var junk = 0
        changed.chunked(BATCH).forEach { batch ->
            val parsed = coroutineScope {
                batch.map { f ->
                    async(readers) { val meta = readTags(f); Triple(f, meta, probeUnknownLength(f, meta, cues[f.path])) }
                }.awaitAll()
            }
            db.withTransaction {
                for ((file, meta, probed) in parsed) {
                    val rows = relinked[file.path] ?: index[file.path].orEmpty()
                    probed?.let { writer.probedLengths[file.path] = it }
                    if (isJunk(file, meta, probed, libSettings.minDurationSec)) {
                        rows.map { it.id }.takeIf { it.isNotEmpty() }?.let { dao.deleteSongs(it) }
                        junk++
                        continue
                    }
                    // One unreadable or inconsistent file must not stop the rest of the scan.
                    try {
                        writeFile(file, meta, rows, cues[file.path], indexer, writer).let { (a, u) -> added += a; updated += u }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "write: ${file.path}: $e")
                    }
                }
            }
            processed += batch.size
            _state.value = ScanState.Running(processed, changed.size, batch.last().path.substringAfterLast('/'))
        }
        db.withTransaction {
            if (removedIds.isNotEmpty()) removedIds.chunked(500).forEach { dao.deleteSongs(it) }
            dao.clearHidden()
            hiddenPaths.toList().chunked(900).forEach { dao.setHidden(it, true) }
            dao.deleteOrphanAlbums()
            consolidateAlbums(sortKeys.generator(libSettings))
            dao.deleteOrphanAlbums()
            if (force) {
                val keys = sortKeys.generator(libSettings)
                db.playlistDao().allPlaylists().forEach { p ->
                    keys.generate(p.name.trim()).let { db.playlistDao().setSort(p.id, it.key, it.bucket) }
                }
            }
            dao.deleteOrphanGenres()
            dao.deleteOrphanArtists()
        }
        if (removedIds.isNotEmpty()) _removed.tryEmit(removedIds)
        settings.setLastScanAt(System.currentTimeMillis())
        val elapsed = System.currentTimeMillis() - started
        Log.i(TAG, "scan: ${discovered.size} files, +$added ~$updated -${removedIds.size} junk $junk held ${held.size} (moved ${relinked.size}) in ${elapsed}ms")
        return ScanState.Finished(added, updated, removedIds.size, discovered.size, elapsed, held.size, firstScan = index.isEmpty(), rebuilt = force)
    }

    /**
     * Tidies albums whose tracks have no album artist tag (grouped by title and folder):
     * - if they look like two albums that happen to share a title (artists repeating each other's track numbers),
     *   they are split by artist, as before folder grouping;
     * - else, when the same folder holds the tagged tracks of an album with that title that fits (no track number
     *   twice), they join it;
     * - else the album artist becomes the artist most tracks share, or Various Artists.
     */
    private suspend fun consolidateAlbums(keys: SortKeyGenerator) {
        val albums = dao.allAlbums()
        val sep = SongIndexer.GROUP_SEPARATOR
        val marker = sep + SongIndexer.FOLDER_GROUP
        val byFolder = albums.filter { it.groupKey.contains(marker) }
        if (byFolder.isEmpty()) return
        val tagged = albums.filterNot { it.groupKey.contains(marker) }.groupBy { it.groupKey.substringBefore(sep) }
        val ids = (byFolder + byFolder.flatMap { tagged[it.groupKey.substringBefore(sep)].orEmpty() }).map { it.id }.distinct()
        // Platform SQLite on older Android allows 999 parameters per query.
        val songs = ids.chunked(900).flatMap { dao.albumSongPaths(it) }.groupBy { it.albumId }
        fun firstArtist(r: AlbumSongPathRow) = r.artistText.substringBefore(" / ")
        fun fits(a: List<AlbumSongPathRow>, b: List<AlbumSongPathRow>): Boolean {
            val tracks = a.mapNotNull { r -> r.trackNumber?.let { (r.discNumber ?: 1) to it } }.toSet()
            // Years aren't compared: one soundtrack can gather songs from different years.
            return b.none { r -> r.trackNumber?.let { (r.discNumber ?: 1) to it } in tracks }
        }
        for (album in byFolder) {
            val title = album.groupKey.substringBefore(sep)
            val folder = album.groupKey.substringAfter(marker)
            val own = songs[album.id].orEmpty()
            if (own.isEmpty()) continue
            val byArtist = own.groupBy(::firstArtist)
            if (byArtist.size > 1 && byArtist.values.withIndex().any { (i, g) -> byArtist.values.drop(i + 1).any { !fits(g, it) } }) {
                for ((artist, group) in byArtist) {
                    val key = title + sep + SongIndexer.nameKey(artist)
                    val target = dao.albumByKey(key)?.id ?: insertSplitAlbum(album, artist, key, group.mapNotNull { it.year }.firstOrNull(), keys)
                    dao.moveSongsToAlbum(group.map { it.id }, target)
                }
                continue
            }
            val sameFolder = tagged[title].orEmpty().filter { t ->
                val theirs = songs[t.id].orEmpty()
                theirs.any { SongIndexer.nameKey(SongIndexer.albumFolder(it.path)) == folder } && fits(own, theirs)
            }
            if (sameFolder.size == 1) {
                dao.moveAlbumSongs(album.id, sameFolder.single().id)
                continue
            }
            val firstArtists = own.map(::firstArtist)
            val (top, count) = firstArtists.groupingBy { it }.eachCount().maxByOrNull { it.value } ?: continue
            val artist = if (count * 2 > firstArtists.size) top else SongIndexer.VARIOUS_ARTISTS
            if (artist == album.artistText) continue
            val entity = dao.artistByKey(SongIndexer.nameKey(artist))
            dao.updateAlbum(album.copy(artistText = artist, artistKey = entity?.sortKey ?: keys.generate(artist, TextKind.NAME).key))
            dao.clearAlbumArtists(album.id)
            if (entity != null) dao.insertAlbumArtists(listOf(AlbumArtistEntity(album.id, entity.id, 0)))
        }
    }

    /** An album for one artist's share of a folder group that turned out to be several albums. */
    private suspend fun insertSplitAlbum(from: AlbumEntity, artist: String, key: String, year: Int?, keys: SortKeyGenerator): Long {
        val entity = dao.artistByKey(SongIndexer.nameKey(artist))
        val id = dao.insertAlbum(
            from.copy(
                id = 0, artistText = artist, groupKey = key, year = year ?: from.year,
                artistKey = entity?.sortKey ?: keys.generate(artist, TextKind.NAME).key,
            ),
        ).takeIf { it > 0 } ?: dao.albumByKey(key)!!.id
        if (entity != null) dao.insertAlbumArtists(listOf(AlbumArtistEntity(id, entity.id, 0)))
        return id
    }

    /** Writes one file's song(s). @return (added, updated) counts. */
    private suspend fun writeFile(
        file: DiscoveredFile,
        meta: AudioMetadata?,
        rows: List<ScanIndexRow>,
        external: ExternalCue?,
        indexer: SongIndexer,
        writer: Writer,
    ): Pair<Int, Int> {
        var added = 0
        var updated = 0
        val tags = meta ?: AudioMetadata()
        val slices = external?.slices
            ?: tags.cueSheet?.let { text -> runCatching { CueMatcher.embedded(CueParser.parse(text)) }.getOrNull() }
        if (slices.isNullOrEmpty()) {
            val keep = rows.minByOrNull { it.startMs }
            rows.filter { it.id != keep?.id }.map { it.id }.takeIf { it.isNotEmpty() }?.let { dao.deleteSongs(it) }
            if (writer.write(indexer.index(file, tags), keep?.id)) added++ else updated++
        } else {
            // Reuse rows by start time (each row once) so favorites, play counts and playlist entries survive a rescan.
            val free = rows.toMutableList()
            val matches = slices.associateWith { sl -> free.firstOrNull { abs(it.startMs - sl.startMs) < CUE_MATCH_MS }?.also(free::remove) }
            free.map { it.id }.takeIf { it.isNotEmpty() }?.let { dao.deleteSongs(it) }
            val fileDuration = tags.audio?.durationMs?.takeIf { it > 0 } ?: file.durationMs ?: 0L
            val modifiedAt = maxOf(file.modifiedAt, external?.modifiedAt ?: 0L)
            for ((sl, row) in matches) {
                val trackTags = CueMatcher.trackMetadata(tags, sl, fileDuration)
                val song = indexer.index(file, trackTags)
                val cue = Cue(sl.startMs, sl.endMs, external?.path ?: SongEntity.CUE_EMBEDDED, modifiedAt, trackTags.audio?.durationMs ?: 0L)
                if (writer.write(song, row?.id, cue)) added++ else updated++
            }
        }
        return added to updated
    }

    /**
     * Files that aren't songs: empty, or in a format Swan reads itself but with no audio found (a renamed text file,
     * a broken download), and songs shorter than the minimum once their real length is known.
     */
    private fun isJunk(file: DiscoveredFile, meta: AudioMetadata?, probed: ProbedAudio?, minDurationSec: Int): Boolean {
        if (file.size == 0L) return true
        val parsed = meta?.audio?.durationMs?.takeIf { it > 0 } ?: probed?.durationMs ?: 0L
        val known = file.durationMs ?: 0L
        if (meta?.cueSheet == null && known <= 0 && parsed in 1 until minDurationSec * 1000L) return true
        return parsed <= 0 && known <= 0 && file.path.substringAfterLast('.').lowercase() in NATIVE_EXTENSIONS
    }

    /** Roots of the storage volumes that are mounted now ("/storage/emulated/0", "/storage/1A2B-3C4D"). */
    private fun mountedRoots(): Set<String> =
        context.getExternalFilesDirs(null).filterNotNull().mapNotNullTo(HashSet()) { it.absolutePath.substringBefore("/Android/", "").ifEmpty { null } }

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

    /** Formats like WMA, TAK or DSD where neither our reader nor MediaStore has a length: ask the decoder pack, if installed. */
    private fun probeUnknownLength(file: DiscoveredFile, meta: AudioMetadata?, external: ExternalCue?): ProbedAudio? {
        if (probers.isEmpty() || (meta?.audio?.durationMs ?: 0L) > 0 || (file.durationMs ?: 0L) > 0) return null
        // Tracks of a cue sheet get their lengths from it.
        if (!external?.slices.isNullOrEmpty()) return null
        if (meta?.cueSheet?.let { text -> runCatching { CueMatcher.embedded(CueParser.parse(text)) }.getOrNull() }?.isNotEmpty() == true) return null
        return probers.firstNotNullOfOrNull { runCatching { it.probe(file.path) }.getOrNull() }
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
    private inner class Writer(private val hiddenPaths: Set<String>, private val refreshSort: Boolean = false) {
        private val artistIds = HashMap<String, Long>()
        private val albumIds = HashMap<String, Long>()
        private val genreIds = HashMap<String, Long>()
        /** Existing rows whose sort data this scan already rewrote. */
        private val resorted = HashSet<String>()
        /** Lengths the decoder pack found for this scan's files (asked once, before deciding whether they are songs). */
        val probedLengths = HashMap<String, ProbedAudio>()

        suspend fun preload() {
            dao.allArtists().forEach { artistIds[it.nameKey] = it.id }
            dao.allAlbums().forEach { albumIds[it.groupKey] = it.id }
        }

        /** @return true if the song was inserted, false if updated. */
        suspend fun write(s: IndexedSong, existingId: Long?, cue: Cue? = null): Boolean {
            val albumId = s.albumGroupKey?.let { key -> albumIds[key]?.also { resortAlbum(it, s, key) } ?: insertAlbum(s, key) }
            val m = s.meta
            val a = m.audio
            // Formats like WMA, TAK or DSD where our reader has no duration: what the decoder pack found while the file was
            // read (never asked here, inside the database transaction, where a slow pack would hold up the database).
            val probed = if (cue == null && (a?.durationMs ?: 0L) <= 0 && (s.file.durationMs ?: 0L) <= 0) probedLengths[s.file.path] else null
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
                format = a?.format?.takeIf { it != AudioFormat.UNKNOWN }?.label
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
                hidden = s.file.path in hiddenPaths,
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

        private suspend fun resortAlbum(id: Long, s: IndexedSong, key: String) {
            if (!refreshSort || !resorted.add("album\u0000$key")) return
            val sort = s.albumSort ?: return
            dao.updateAlbumSort(id, sort.key, sort.bucket, s.albumArtists.firstOrNull()?.sort?.key.orEmpty(), albumSearchText(s))
        }

        private fun albumSearchText(s: IndexedSong): String =
            s.albumSort!!.searchText(s.album!!) + "\u0002" + s.albumArtists.joinToString("\u0002") { it.sort.searchText(it.name) }

        private suspend fun artistId(n: IndexedName): Long = artistIds[n.key]?.also { id ->
            if (refreshSort && resorted.add("artist\u0000${n.key}")) dao.updateArtistSort(id, n.sort.key, n.sort.bucket, n.sort.searchText(n.name))
        } ?: run {
            val id = dao.insertArtist(ArtistEntity(name = n.name, nameKey = n.key, sortKey = n.sort.key, bucket = n.sort.bucket, searchText = n.sort.searchText(n.name)))
                .takeIf { it > 0 } ?: dao.artistByKey(n.key)!!.id
            artistIds[n.key] = id
            id
        }

        private suspend fun genreId(n: IndexedName): Long = genreIds[n.key] ?: run {
            val id = dao.insertGenre(GenreEntity(name = n.name, nameKey = n.key, sortKey = n.sort.key, bucket = n.sort.bucket))
                .takeIf { it > 0 } ?: dao.genreByKey(n.key)!!.id.also { if (refreshSort) dao.updateGenreSort(it, n.sort.key, n.sort.bucket) }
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
                searchText = albumSearchText(s),
                year = s.meta.year,
            )
            val id = dao.insertAlbum(entity).takeIf { it > 0 } ?: dao.albumByKey(key)!!.id
            dao.insertAlbumArtists(s.albumArtists.mapIndexed { i, n -> AlbumArtistEntity(id, artistId(n), i) })
            albumIds[key] = id
            return id
        }
    }

    internal companion object {
        const val TAG = "LibraryScanner"
        /** Bump to rebuild existing libraries once after a change to how songs are indexed. */
        const val INDEX_VERSION = 10
        const val BATCH = 50
        const val CUE_MATCH_MS = 50L
        const val MAX_CUE_BYTES = 1_000_000L
        /** Missing songs that need confirmation: at least this many, and more than a quarter of the library. */
        const val MASS_REMOVAL_MIN = 20
        /** Formats whose length Swan's own readers always find in a valid file. */
        val NATIVE_EXTENSIONS = setOf("flac", "mp3", "m4a", "m4b", "mp4", "ogg", "oga", "opus", "wav")

        /** The storage volume a path lives on, or null if it isn't under /storage. */
        fun volumeRoot(path: String): String? {
            val parts = path.split('/')
            return when {
                parts.size > 4 && parts[1] == "storage" && parts[2] == "emulated" -> parts.take(4).joinToString("/")
                parts.size > 3 && parts[1] == "storage" -> parts.take(3).joinToString("/")
                else -> null
            }
        }
    }
}

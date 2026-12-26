package com.luchangcs.swan.core.data.playlist

import androidx.room.withTransaction
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.text.SortKeys
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.dao.PlaylistRow
import com.luchangcs.swan.core.database.dao.SongRow
import com.luchangcs.swan.core.database.entity.PlaylistEntity
import com.luchangcs.swan.core.database.entity.PlaylistEntryEntity
import com.luchangcs.swan.core.metadata.playlist.M3u
import com.luchangcs.swan.core.metadata.playlist.M3uEntry
import com.luchangcs.swan.core.metadata.playlist.M3uPlaylist
import com.luchangcs.swan.core.model.Playlist
import com.luchangcs.swan.core.model.PlaylistSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PlaylistDetails(val playlist: Playlist, val rules: SmartRules?)

private const val COVER_MAX_PX = 1200

data class M3uImportResult(val playlistId: Long, val matched: Int, val missing: List<String>)

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class PlaylistRepository @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val db: SwanDatabase,
    private val sortKeys: SortKeys,
    private val settings: SettingsRepository,
) {
    private val dao = db.playlistDao()
    private val libraryDao = db.libraryDao()

    fun playlists(): Flow<List<Playlist>> = dao.observePlaylists().flatMapLatest { rows ->
        if (rows.none { it.smartRules != null }) {
            flowOf(rows.map { toPlaylist(it, null) })
        } else {
            libraryDao.observeSongs().map { songs ->
                rows.map { r -> toPlaylist(r, SmartRules.decode(r.smartRules)?.let { SmartPlaylistEvaluator.evaluate(it, songs, seed = r.id) }) }
            }
        }
    }.flowOn(Dispatchers.Default)

    /** [Playlist.cover] is only set when the user chose one; screens fall back to the first song's artwork. */
    fun details(id: Long): Flow<PlaylistDetails?> = dao.observePlaylist(id).map { p ->
        p?.let {
            val cover = customImage(it.id, it.coverFile)
                ?: it.coverSongId?.let { sid -> libraryDao.songEntity(sid) }?.let { e -> LibraryRepository.cover(e.id, e.path, e.mediaStoreId) }
            PlaylistDetails(Playlist(it.id, it.name, 0, 0, cover, it.smartRules != null, it.updatedAt), SmartRules.decode(it.smartRules))
        }
    }

    /** Uses one of the playlist's songs' artwork as its cover. */
    suspend fun setCoverSong(id: Long, songId: Long) = withContext(Dispatchers.IO) {
        dao.playlist(id)?.coverFile?.let { File(coversDir(), it).delete() }
        dao.setCover(id, songId, null)
    }

    /** Copies (and downsizes) a picked image into app storage and uses it as the cover. */
    suspend fun setCoverImage(id: Long, image: android.net.Uri): Boolean = withContext(Dispatchers.IO) {
        val name = "$id-${System.currentTimeMillis()}.jpg"
        val ok = runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(image)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= COVER_MAX_PX) sample *= 2
            val bitmap = context.contentResolver.openInputStream(image)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching false
            // Camera photos store their rotation in EXIF instead of in the pixels.
            val degrees: Int = runCatching {
                context.contentResolver.openInputStream(image)?.use { input ->
                    when (android.media.ExifInterface(input).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                        else -> 0
                    }
                }
            }.getOrNull() ?: 0
            val upright = if (degrees == 0) bitmap else android.graphics.Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }, true,
            )
            File(coversDir(), name).outputStream().use { upright.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            true
        }.getOrDefault(false)
        if (ok) {
            dao.playlist(id)?.coverFile?.let { File(coversDir(), it).delete() }
            dao.setCover(id, null, name)
        }
        ok
    }

    suspend fun clearCover(id: Long) = withContext(Dispatchers.IO) {
        dao.playlist(id)?.coverFile?.let { File(coversDir(), it).delete() }
        dao.setCover(id, null, null)
    }

    fun coversDir(): File = File(context.filesDir, "playlist_covers").apply { mkdirs() }

    private fun customImage(id: Long, file: String?): com.luchangcs.swan.core.model.ArtworkRef? =
        file?.let { com.luchangcs.swan.core.model.ArtworkRef(-id, File(coversDir(), it).path, "", isImage = true) }

    fun songs(id: Long): Flow<List<PlaylistSong>> = dao.observePlaylist(id).flatMapLatest { p ->
        val rules = SmartRules.decode(p?.smartRules)
        when {
            p == null -> flowOf(emptyList())
            rules != null -> libraryDao.observeSongs().map { songs ->
                SmartPlaylistEvaluator.evaluate(rules, songs, seed = id).mapIndexed { i, r -> PlaylistSong(-1L - i, LibraryRepository.toSong(r)) }
            }
            else -> dao.observeEntries(id).map { rows -> rows.map { PlaylistSong(it.entryId, LibraryRepository.toSong(it.song)) } }
        }
    }.flowOn(Dispatchers.Default)

    /** Evaluates unsaved rules for the editor preview. */
    suspend fun preview(rules: SmartRules): Int = withContext(Dispatchers.Default) {
        SmartPlaylistEvaluator.evaluate(rules, libraryDao.observeSongs().first()).size
    }

    fun playlistsContaining(songId: Long): Flow<Set<Long>> = dao.observePlaylistsContaining(songId).map { it.toSet() }

    suspend fun create(name: String, songIds: List<Long> = emptyList(), rules: SmartRules? = null): Long {
        val now = System.currentTimeMillis()
        val sort = sortInfo(name)
        val id = dao.insert(PlaylistEntity(name = name.trim(), sortKey = sort.first, bucket = sort.second, createdAt = now, updatedAt = now, smartRules = rules?.encode()))
        if (songIds.isNotEmpty()) add(id, songIds, skipDuplicates = false)
        return id
    }

    suspend fun rename(id: Long, name: String) {
        val p = dao.playlist(id) ?: return
        val sort = sortInfo(name)
        dao.update(p.copy(name = name.trim(), sortKey = sort.first, bucket = sort.second, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateRules(id: Long, rules: SmartRules) {
        val p = dao.playlist(id) ?: return
        dao.update(p.copy(smartRules = rules.encode(), updatedAt = System.currentTimeMillis()))
    }

    suspend fun delete(id: Long) {
        dao.playlist(id)?.coverFile?.let { File(coversDir(), it).delete() }
        dao.delete(id)
    }

    /** Appends songs; returns how many were added (songs already in the playlist are skipped unless asked otherwise). */
    suspend fun add(id: Long, songIds: List<Long>, skipDuplicates: Boolean = true): Int = db.withTransaction {
        val existing = if (skipDuplicates) dao.songIds(id).toHashSet() else hashSetOf()
        val toAdd = songIds.filter { existing.add(it) || !skipDuplicates }
        var position = dao.maxPosition(id)
        dao.insertEntries(toAdd.map { PlaylistEntryEntity(playlistId = id, songId = it, position = ++position) })
        dao.touch(id, System.currentTimeMillis())
        toAdd.size
    }

    /** Removes entries; the result can be passed to [restore] to undo. */
    suspend fun remove(id: Long, entryIds: List<Long>): RemovedEntries = db.withTransaction {
        // Android 10 / 11 SQLite allows 999 variables per statement.
        val removed = entryIds.chunked(900).flatMap { dao.entriesByIds(it) }.filter { it.playlistId == id }
        entryIds.chunked(900).forEach { dao.deleteEntries(it) }
        dao.touch(id, System.currentTimeMillis())
        RemovedEntries(id, removed)
    }

    /** Puts removed entries back where they were (skipping songs that have left the library meanwhile). */
    suspend fun restore(removed: RemovedEntries) = db.withTransaction {
        if (dao.playlist(removed.playlistId) == null) return@withTransaction
        val alive = removed.entries.map { it.songId }.distinct().chunked(900).flatMap { dao.existingSongIds(it) }.toHashSet()
        val back = removed.entries.filter { it.songId in alive }
        if (back.isEmpty()) return@withTransaction
        dao.insertEntries(back)
        dao.touch(removed.playlistId, System.currentTimeMillis())
    }

    suspend fun move(id: Long, from: Int, to: Int) = db.withTransaction {
        val ids = dao.entryIds(id).toMutableList()
        if (from !in ids.indices || to !in ids.indices) return@withTransaction
        ids.add(to, ids.removeAt(from))
        ids.forEachIndexed { i, entry -> dao.setPosition(entry, i) }
        dao.touch(id, System.currentTimeMillis())
    }

    suspend fun exportM3u(id: Long): Pair<String, String>? = withContext(Dispatchers.IO) {
        val p = dao.playlist(id) ?: return@withContext null
        val rules = SmartRules.decode(p.smartRules)
        val rows: List<SongRow> = if (rules != null) SmartPlaylistEvaluator.evaluate(rules, libraryDao.observeSongs().first(), seed = id) else dao.entries(id).map { it.song }
        val entries = rows.map { r ->
            val artist = LibraryRepository.toSong(r).artist
            M3uEntry(r.path, (r.durationMs / 1000).toInt(), if (artist.isBlank()) r.title else "$artist - ${r.title}")
        }
        p.name to M3u.write(M3uPlaylist(p.name, entries))
    }

    suspend fun importM3u(fallbackName: String, bytes: ByteArray, baseDir: String?): M3uImportResult = withContext(Dispatchers.Default) {
        val parsed = M3u.parse(bytes)
        val resolver = PlaylistPathResolver(
            libraryDao.observeSongs().first().map { PlaylistPathResolver.Candidate(it.id, it.path, it.title, LibraryRepository.toSong(it).artist) },
        )
        val ids = mutableListOf<Long>()
        val missing = mutableListOf<String>()
        parsed.entries.forEach { e -> resolver.resolve(e, baseDir)?.let(ids::add) ?: missing.add(e.title ?: e.location.substringAfterLast('/')) }
        val id = create(parsed.name ?: fallbackName, ids)
        M3uImportResult(id, ids.size, missing)
    }

    private suspend fun sortInfo(name: String): Pair<String, String> {
        val info = sortKeys.generator(settings.library.first()).generate(name.trim())
        return info.key to info.bucket
    }

    private fun toPlaylist(r: PlaylistRow, smartSongs: List<SongRow>?): Playlist {
        val custom = customImage(r.id, r.coverFile)
        if (smartSongs == null) {
            return Playlist(r.id, r.name, r.songCount, r.durationMs, custom ?: LibraryRepository.cover(r.coverSongId, r.coverPath, r.coverMediaStoreId), r.smartRules != null, r.updatedAt)
        }
        // Smart playlists have no entries, so coverSongId is only set when the user picked one.
        val picked = LibraryRepository.cover(r.coverSongId, r.coverPath, r.coverMediaStoreId)
        val first = smartSongs.firstOrNull { it.hasArt } ?: smartSongs.firstOrNull()
        return Playlist(
            r.id, r.name, smartSongs.size, smartSongs.sumOf { it.durationMs },
            custom ?: picked ?: first?.let { LibraryRepository.cover(it.id, it.path, it.mediaStoreId) }, true, r.updatedAt,
        )
    }
}

/** Playlist entries taken out by [PlaylistRepository.remove], kept for undo. */
class RemovedEntries internal constructor(internal val playlistId: Long, internal val entries: List<PlaylistEntryEntity>) {
    val size: Int get() = entries.size
}

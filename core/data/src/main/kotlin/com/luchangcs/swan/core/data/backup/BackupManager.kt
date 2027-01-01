package com.luchangcs.swan.core.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.luchangcs.swan.core.data.repository.LyricsRepository
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.data.settings.PrefEntry
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.database.entity.FavoriteEntity
import com.luchangcs.swan.core.database.entity.LyricsSettingsEntity
import com.luchangcs.swan.core.database.entity.PlayEventEntity
import com.luchangcs.swan.core.database.entity.PlaylistEntity
import com.luchangcs.swan.core.database.entity.PlaylistEntryEntity
import com.luchangcs.swan.core.database.entity.SongStatsEntity
import com.luchangcs.swan.core.model.ScanState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Songs are referenced by path (plus the start time for CUE tracks, which share a file),
 * with title/artist as a fallback, so a backup survives a library rebuild or a new phone.
 */
@Serializable
data class SongRef(val path: String, val title: String, val artist: String, val startMs: Long = 0)

@Serializable data class FavoriteBackup(val song: SongRef, val addedAt: Long)
@Serializable data class PlaylistBackup(
    val name: String, val sortKey: String, val bucket: String, val createdAt: Long, val updatedAt: Long, val smartRules: String?, val songs: List<SongRef>,
    val coverSong: SongRef? = null,
    /** Zip entry holding a custom cover image. */
    val coverEntry: String? = null,
)
@Serializable data class EventBackup(
    val song: SongRef?, val title: String, val artistText: String, val album: String?, val startedAt: Long, val playedMs: Long,
    val durationMs: Long, val counted: Boolean, val skipped: Boolean, val source: String?,
)
@Serializable data class StatsBackup(val song: SongRef, val playCount: Int, val skipCount: Int, val totalPlayedMs: Long, val firstPlayedAt: Long?, val lastPlayedAt: Long?)
@Serializable data class OffsetBackup(val song: SongRef, val offsetMs: Long)
@Serializable data class UserLyricsBackup(val song: SongRef, val text: String)

@Serializable
data class Backup(
    val format: Int = 1,
    val createdAt: Long,
    val appVersion: String,
    val preferences: List<PrefEntry> = emptyList(),
    val favorites: List<FavoriteBackup> = emptyList(),
    val playlists: List<PlaylistBackup> = emptyList(),
    val events: List<EventBackup> = emptyList(),
    val stats: List<StatsBackup> = emptyList(),
    val lyricsOffsets: List<OffsetBackup> = emptyList(),
    val userLyrics: List<UserLyricsBackup> = emptyList(),
)

data class BackupSummary(val favorites: Int, val playlists: Int, val events: Int, val unmatched: Int)

/** Restoring now would match nothing: the library is empty or its first scan is still running. */
class LibraryNotReadyException : IllegalStateException("library not ready")

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SwanDatabase,
    private val settings: SettingsRepository,
    private val scanner: LibraryScanner,
    private val lyrics: LyricsRepository,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val user = db.userDataDao()
    private val playlists = db.playlistDao()
    private val library = db.libraryDao()

    suspend fun export(out: OutputStream, appVersion: String): BackupSummary = withContext(Dispatchers.IO) {
        val songs = library.allSongEntities().associateBy { it.id }
        fun ref(id: Long?): SongRef? = id?.let { songs[it] }?.let { SongRef(it.path, it.title, it.artistText, it.startMs) }
        val entries = playlists.allEntries().groupBy { it.playlistId }
        val backup = Backup(
            createdAt = System.currentTimeMillis(),
            appVersion = appVersion,
            preferences = settings.exportPreferences(),
            favorites = user.allFavorites().mapNotNull { f -> ref(f.songId)?.let { FavoriteBackup(it, f.addedAt) } },
            playlists = playlists.allPlaylists().map { p ->
                PlaylistBackup(
                    p.name, p.sortKey, p.bucket, p.createdAt, p.updatedAt, p.smartRules, entries[p.id].orEmpty().mapNotNull { ref(it.songId) },
                    coverSong = ref(p.coverSongId),
                    coverEntry = p.coverFile?.takeIf { File(coversDir(), it).exists() }?.let { "$COVERS_PREFIX$it" },
                )
            },
            events = user.allEvents().map { e ->
                EventBackup(ref(e.songId), e.title, e.artistText, e.album, e.startedAt, e.playedMs, e.durationMs, e.counted, e.skipped, e.source)
            },
            stats = user.allStats().mapNotNull { s -> ref(s.songId)?.let { StatsBackup(it, s.playCount, s.skipCount, s.totalPlayedMs, s.firstPlayedAt, s.lastPlayedAt) } },
            lyricsOffsets = user.allLyricsSettings().mapNotNull { l -> ref(l.songId)?.let { OffsetBackup(it, l.offsetMs) } },
            userLyrics = userLyricsDir().listFiles()?.mapNotNull { f -> ref(f.nameWithoutExtension.toLongOrNull())?.let { UserLyricsBackup(it, f.readText()) } }.orEmpty(),
        )
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(ENTRY))
            zip.write(json.encodeToString(Backup.serializer(), backup).toByteArray())
            zip.closeEntry()
            backup.playlists.mapNotNull { it.coverEntry }.forEach { entry ->
                zip.putNextEntry(ZipEntry(entry))
                File(coversDir(), entry.removePrefix(COVERS_PREFIX)).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        BackupSummary(backup.favorites.size, backup.playlists.size, backup.events.size, 0)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Runs [block] (a backup or restore) to completion even if the screen that started it is closed, then reports the
     * result on the main thread.
     */
    fun runDetached(block: suspend () -> BackupSummary, onDone: (Result<BackupSummary>) -> Unit) {
        scope.launch {
            val result = runCatching { block() }
            withContext(Dispatchers.Main) { onDone(result) }
        }
    }

    /** Replaces favorites, playlists, history, statistics, lyric offsets and settings with the backup's content. */
    suspend fun restore(input: InputStream): BackupSummary = withContext(Dispatchers.IO) {
        var parsed: Backup? = null
        val images = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { e ->
                when {
                    e.name == ENTRY -> parsed = json.decodeFromString(Backup.serializer(), zip.readBytes().decodeToString())
                    e.name.startsWith(COVERS_PREFIX) && !e.name.contains("..") -> images[e.name] = zip.readBytes()
                }
            }
        }
        val backup = parsed ?: error("Not a Swan backup")
        require(backup.format <= FORMAT) { "This backup was made by a newer version of Swan" }
        // Songs are matched by path or title: with no songs yet, favorites, playlists and statistics would all be lost.
        if (scanner.state.value is ScanState.Running || library.allSongEntities().isEmpty()) throw LibraryNotReadyException()
        var unmatched = 0
        var favorites = 0
        val oldCovers = coversDir().listFiles()?.toList().orEmpty()
        val newCovers = mutableListOf<File>()
        // Lyrics edited in Swan are replaced too, not mixed with the ones of songs the backup doesn't have.
        val userLyrics = StagedFolder(userLyricsDir())
        try {
            userLyrics.begin()
            db.withTransaction {
                // Read inside the transaction so a concurrent scan can't remove songs we're about to reference.
                val songs = library.allSongEntities()
                val byPath = songs.associate { (it.path to it.startMs) to it.id }
                val byName = songs.groupBy { key(it.title, it.artistText) }.mapValues { it.value.first().id }
                fun resolve(r: SongRef?): Long? = r?.let { byPath[it.path to it.startMs] ?: byName[key(it.title, it.artist)] }.also { if (r != null && it == null) unmatched++ }
                user.clearFavorites(); user.clearEvents(); user.clearStats(); user.clearLyricsSettings(); playlists.clearAll()
                val favs = backup.favorites.mapNotNull { f -> resolve(f.song)?.let { FavoriteEntity(it, f.addedAt) } }.distinctBy { it.songId }
                user.insertFavorites(favs)
                favorites = favs.size
                backup.playlists.forEach { p ->
                    val coverFile = p.coverEntry?.let { images[it] }?.let { bytes ->
                        "restored-${System.nanoTime()}.jpg".also { File(coversDir(), it).apply { writeBytes(bytes); newCovers += this } }
                    }
                    val id = playlists.insert(
                        PlaylistEntity(
                            name = p.name, sortKey = p.sortKey, bucket = p.bucket, createdAt = p.createdAt, updatedAt = p.updatedAt, smartRules = p.smartRules,
                            coverSongId = p.coverSong?.let { byPath[it.path to it.startMs] ?: byName[key(it.title, it.artist)] }, coverFile = coverFile,
                        ),
                    )
                    playlists.insertEntries(p.songs.mapNotNull(::resolve).mapIndexed { i, songId -> PlaylistEntryEntity(playlistId = id, songId = songId, position = i) })
                }
                // History is kept even for songs that are no longer in the library: statistics are based on snapshots.
                backup.events.chunked(500).forEach { chunk ->
                    user.insertEvents(chunk.map { e -> PlayEventEntity(songId = e.song?.let { byPath[it.path to it.startMs] ?: byName[key(it.title, it.artist)] }, title = e.title, artistText = e.artistText, album = e.album, startedAt = e.startedAt, playedMs = e.playedMs, durationMs = e.durationMs, counted = e.counted, skipped = e.skipped, source = e.source) })
                }
                user.upsertStatsList(backup.stats.mapNotNull { s -> resolve(s.song)?.let { SongStatsEntity(it, s.playCount, s.skipCount, s.totalPlayedMs, s.firstPlayedAt, s.lastPlayedAt) } })
                user.upsertLyricsSettingsList(backup.lyricsOffsets.mapNotNull { o -> resolve(o.song)?.let { LyricsSettingsEntity(it, o.offsetMs) } })
                // Written before the rest commits, like the covers: if one can't be written (a full disk), the restore
                // fails as a whole and the user is told, instead of losing their lyrics behind a success message.
                backup.userLyrics.forEach { l -> resolve(l.song)?.let { userLyrics.write("$it.lrc", l.text) } }
            }
        } catch (e: Exception) {
            // Nothing was replaced: keep the old covers and lyrics, drop the ones written for the failed restore.
            newCovers.forEach { it.delete() }
            userLyrics.discard()
            throw e
        }
        oldCovers.forEach { it.delete() }
        userLyrics.commit()
        lyrics.reloadAll()
        library.invalidateLyricsIndex()
        val before = settings.currentLibrary()
        settings.importPreferences(backup.preferences)
        // Restored separators, folders or hidden songs only apply once the library is read again with them.
        scanner.scanInBackground(force = settings.currentLibrary() != before)
        BackupSummary(favorites, backup.playlists.size, backup.events.size, unmatched)
    }

    private fun userLyricsDir() = File(context.filesDir, "lyrics").apply { mkdirs() }

    private fun coversDir() = File(context.filesDir, "playlist_covers").apply { mkdirs() }

    private fun key(title: String, artist: String) = "${title.trim().lowercase()}\u0001${artist.trim().lowercase()}"

    private companion object {
        const val ENTRY = "swan-backup.json"
        const val FORMAT = 1
        const val COVERS_PREFIX = "playlist_covers/"
    }
}

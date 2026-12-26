package com.luchangcs.swan.core.data.history

import com.luchangcs.swan.core.data.playlist.PlaylistRepository
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.model.PlayContext
import com.luchangcs.swan.core.model.PlayContextKind
import com.luchangcs.swan.core.model.RecentPlay
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Recently played" albums, playlists, artists, genres and folders for the home screen.
 * Contexts are recorded when playback starts from one of those screens; until a few exist,
 * albums are inferred from the play history so the row isn't empty for existing users.
 */
@Singleton
class RecentPlaysRepository @Inject constructor(
    private val settings: SettingsRepository,
    private val library: LibraryRepository,
    private val playlists: PlaylistRepository,
    db: SwanDatabase,
) {
    private val dao = db.libraryDao()

    suspend fun note(context: PlayContext) = settings.addRecentContext(context)

    fun observe(limit: Int = 10): Flow<List<RecentPlay>> =
        combine(settings.recentContexts, dao.observeRecentAlbums(limit)) { recorded, history ->
            val entries = recorded.toMutableList()
            if (recorded.size < HISTORY_FILL_BELOW) {
                val known = recorded.map { it.first }.toSet()
                history.map { PlayContext.album(it.albumId) to it.playedAt }.filterNot { it.first in known }.forEach(entries::add)
            }
            entries.sortedByDescending { it.second }
        }.mapLatest { entries ->
            buildList {
                for ((ctx, at) in entries) {
                    if (size >= limit) break
                    resolve(ctx, at)?.let(::add)
                }
            }
        }

    /** The songs a context plays, in its natural order. */
    suspend fun songs(context: PlayContext): List<Song> = when (context.kind) {
        PlayContextKind.ALBUM -> library.albumSongs(context.id).first()
        PlayContextKind.ARTIST -> library.artistSongs(context.id).first()
        PlayContextKind.PLAYLIST -> playlists.songs(context.id).first().map { it.song }
        PlayContextKind.GENRE -> library.genreSongs(context.id).first()
        PlayContextKind.FOLDER -> library.folderSongs(context.key).first()
    }

    private suspend fun resolve(ctx: PlayContext, at: Long): RecentPlay? = when (ctx.kind) {
        PlayContextKind.ALBUM -> library.album(ctx.id)?.let { RecentPlay(ctx, it.title, it.artist.ifBlank { null }, it.songCount, it.cover, at) }
        PlayContextKind.PLAYLIST -> playlists.playlists().first().firstOrNull { it.id == ctx.id }
            ?.let { RecentPlay(ctx, it.name, null, it.songCount, it.cover, at) }
        PlayContextKind.ARTIST -> library.artistName(ctx.id)?.let { name ->
            val songs = library.artistSongs(ctx.id).first()
            if (songs.isEmpty()) null else RecentPlay(ctx, name, null, songs.size, songs.first().artwork, at)
        }
        PlayContextKind.GENRE -> library.genres().first().firstOrNull { it.id == ctx.id }?.let { RecentPlay(ctx, it.name, null, it.songCount, it.cover, at) }
        PlayContextKind.FOLDER -> library.folders().first().firstOrNull { it.path == ctx.key }?.let { RecentPlay(ctx, it.name, null, it.songCount, it.cover, at) }
    }

    private companion object {
        const val HISTORY_FILL_BELOW = 6
    }
}

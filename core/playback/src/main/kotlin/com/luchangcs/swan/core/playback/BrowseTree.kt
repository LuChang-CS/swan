package com.luchangcs.swan.core.playback

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import com.luchangcs.swan.core.data.playlist.PlaylistRepository
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.Song
import kotlinx.coroutines.flow.first

/**
 * The library as controllers such as Android Auto browse it: playlists (favorites, recently played, the user's own),
 * albums, artists and songs, and the songs each of those ids plays.
 *
 * A song inside a list has the list in its id ("album:12/345"), so tapping it can play the whole list from that song.
 */
internal class BrowseTree(private val library: LibraryRepository, private val playlists: PlaylistRepository) {
    fun root(): MediaItem = folder(ROOT, "Swan")

    /** What is listed under [parentId]; [text] is a context in the app's language for the folder names. */
    suspend fun children(parentId: String, text: Context): List<MediaItem> = when (parentId) {
        // Up to four tabs in the car: playlists first (favorites, recently played, your own), then the library.
        ROOT -> listOf(
            folder(PLAYLISTS, text.getString(R.string.playback_browse_playlists)),
            folder(ALBUMS, text.getString(R.string.playback_browse_albums), childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM),
            folder(ARTISTS, text.getString(R.string.playback_browse_artists)),
            folder(SONGS, text.getString(R.string.playback_browse_songs)),
        )
        PLAYLISTS -> buildList {
            add(folder(FAVORITES, text.getString(R.string.playback_browse_favorites), playable = true))
            add(folder(RECENT, text.getString(R.string.playback_browse_recent), playable = true))
            playlists.playlists().first().forEach { p ->
                add(folder("$PLAYLIST_PREFIX${p.id}", p.name, songCount(text, p.songCount), MediaItems.playlistArtworkUri(p.id), playable = true))
            }
        }
        ALBUMS -> library.albums().first().map { a ->
            folder("$ALBUM_PREFIX${a.id}", a.title, a.artist, a.cover?.takeIf { !it.isImage }?.let { MediaItems.artworkUri(it.songId, it.path, it.uri) }, playable = true)
        }
        ARTISTS -> library.artists().first().map { a ->
            folder("$ARTIST_PREFIX${a.id}", a.name, songCount(text, a.songCount), a.cover?.takeIf { !it.isImage }?.let { MediaItems.artworkUri(it.songId, it.path, it.uri) }, playable = true)
        }
        else -> songs(parentId).map { item(parentId, it) }
    }

    /** The songs listed under a browsing folder (also what plays when the folder or one of them is tapped). */
    suspend fun songs(parentId: String): List<Song> = when {
        parentId == SONGS -> library.songs().first().map { it.song }
        parentId == FAVORITES -> library.favorites().first()
        parentId == RECENT -> library.recentlyPlayed(100).first()
        parentId.startsWith(ALBUM_PREFIX) -> parentId.removePrefix(ALBUM_PREFIX).toLongOrNull()?.let { library.albumSongs(it).first() }.orEmpty()
        parentId.startsWith(ARTIST_PREFIX) -> parentId.removePrefix(ARTIST_PREFIX).toLongOrNull()?.let { library.artistSongs(it, ArtistRole.ARTIST).first() }.orEmpty()
        parentId.startsWith(PLAYLIST_PREFIX) -> parentId.removePrefix(PLAYLIST_PREFIX).toLongOrNull()?.let { id -> playlists.songs(id).first().map { it.song } }.orEmpty()
        parentId.startsWith(SEARCH_PREFIX) -> library.bestMatch(parentId.removePrefix(SEARCH_PREFIX), shuffleAll = false)
        else -> emptyList()
    }

    /** Search results as a list, so a tapped result plays the results from there on. */
    suspend fun searchResults(query: String): List<MediaItem> =
        library.bestMatch(query, shuffleAll = false).map { item("$SEARCH_PREFIX$query", it) }

    private fun item(parentId: String, song: Song): MediaItem = MediaItems.fromSong(song).buildUpon().setMediaId("$parentId/${song.id}").build()

    private fun songCount(text: Context, count: Int) = text.resources.getQuantityString(R.plurals.playback_browse_song_count, count, count)

    private fun folder(
        id: String,
        title: String,
        subtitle: String? = null,
        artwork: Uri? = null,
        playable: Boolean = false,
        childStyle: Int? = null,
    ): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setArtworkUri(artwork).setIsBrowsable(true).setIsPlayable(playable)
                .setMediaType(
                    when {
                        id.startsWith(ALBUM_PREFIX) -> MediaMetadata.MEDIA_TYPE_ALBUM
                        id.startsWith(ARTIST_PREFIX) -> MediaMetadata.MEDIA_TYPE_ARTIST
                        id.startsWith(PLAYLIST_PREFIX) || id == FAVORITES || id == RECENT -> MediaMetadata.MEDIA_TYPE_PLAYLIST
                        else -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                    },
                )
                .setExtras(Bundle().apply { childStyle?.let { putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, it) } })
                .build(),
        )
        .build()

    companion object {
        private const val ROOT = "root"
        private const val SONGS = "songs"
        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private const val ALBUM_PREFIX = "album:"
        private const val ARTIST_PREFIX = "artist:"
        private const val PLAYLISTS = "playlists"
        private const val FAVORITES = "favorites"
        private const val RECENT = "recent"
        private const val PLAYLIST_PREFIX = "playlist:"
        private const val SEARCH_PREFIX = "search:"

        /** The song a browsed item stands for ("album:12/345" → 345, a plain song id as well). */
        fun songId(mediaId: String): Long? = mediaId.substringAfterLast('/').toLongOrNull()

        /** The list a browsed song was tapped in ("album:12/345" → "album:12"), or "" for a song on its own. */
        fun parentOf(mediaId: String): String = mediaId.substringBeforeLast('/', "")

        /** A list that plays as a whole when tapped (a song inside a list, "album:12/345", isn't the list itself). */
        fun isPlayableFolder(id: String): Boolean =
            '/' !in id && (id == FAVORITES || id == RECENT || id.startsWith(ALBUM_PREFIX) || id.startsWith(ARTIST_PREFIX) || id.startsWith(PLAYLIST_PREFIX))
    }
}

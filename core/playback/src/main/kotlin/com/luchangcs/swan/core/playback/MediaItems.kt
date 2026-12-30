package com.luchangcs.swan.core.playback

import android.net.Uri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.luchangcs.swan.core.model.Song

object MediaItems {
    const val ART_SCHEME = "swan-art"

    fun fromSong(song: Song): MediaItem = MediaItem.Builder()
        .setMediaId(song.id.toString())
        // Formats ExoPlayer can't decode go through the optional decoder pack app.
        .setUri(if (com.luchangcs.swan.core.playback.pack.DecoderPack.needsPack(song.path)) com.luchangcs.swan.core.playback.pack.DecoderPack.wrap(song.uri) else android.net.Uri.parse(song.uri))
        .setMediaMetadata(metadata(song))
        .apply {
            // A CUE track plays its slice of the shared file.
            if (song.isCueTrack) {
                setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(song.startMs)
                        .setEndPositionMs(song.endMs ?: androidx.media3.common.C.TIME_END_OF_SOURCE)
                        .build(),
                )
            }
        }
        .build()

    fun metadata(song: Song): MediaMetadata = MediaMetadata.Builder()
        .setTitle(song.title)
        .setArtist(song.artist)
        .setAlbumTitle(song.album)
        .setAlbumArtist(song.albumArtist)
        .setTrackNumber(song.trackNumber)
        .setDiscNumber(song.discNumber)
        .setReleaseYear(song.year)
        .setGenre(song.genre)
        .setDurationMs(song.durationMs)
        .setArtworkUri(artworkUri(song.id, song.path, song.uri))
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(bundleOf(EXTRA_PATH to song.path))
        .build()

    /**
     * Artwork for a song: a content URI of [ArtworkProvider], so other apps showing the library (Android Auto, the
     * car's media centre) can load it too. Swan's own loader reads the file named in the query directly; the provider
     * ignores those parameters and looks the song up by id, so it can't be used to read arbitrary files.
     */
    fun artworkUri(songId: Long, path: String, uri: String): Uri = Uri.Builder()
        .apply { artAuthority?.let { scheme("content").authority(it) } ?: scheme(ART_SCHEME).authority(ART_SCHEME) }
        .appendPath("song")
        .appendPath(songId.toString())
        .appendQueryParameter("path", path)
        .appendQueryParameter("uri", uri)
        .build()

    /** Playlist artwork (its own picture or a song's) for browsing clients. */
    fun playlistArtworkUri(playlistId: Long): Uri? = artAuthority?.let { Uri.Builder().scheme("content").authority(it).appendPath("playlist").appendPath(playlistId.toString()).build() }

    fun isArtworkUri(uri: Uri): Boolean = uri.scheme == ART_SCHEME || (artAuthority != null && uri.authority == artAuthority)

    /** Set by [ArtworkProvider] as the process starts (before any media item is built). */
    @Volatile var artAuthority: String? = null

    fun songId(item: MediaItem?): Long? = item?.mediaId?.toLongOrNull()

    const val EXTRA_PATH = "swan.path"

    /** Audio details of a file opened from outside the library (library songs have them in the database). */
    const val EXTRA_FORMAT = "swan.format"
    const val EXTRA_SAMPLE_RATE = "swan.sampleRate"
    const val EXTRA_BIT_DEPTH = "swan.bitDepth"
    const val EXTRA_BITRATE = "swan.bitrate"
    const val EXTRA_LOSSLESS = "swan.lossless"
}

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

    fun artworkUri(songId: Long, path: String, uri: String): Uri = Uri.Builder()
        .scheme(ART_SCHEME)
        .authority("song")
        .appendPath(songId.toString())
        .appendQueryParameter("path", path)
        .appendQueryParameter("uri", uri)
        .build()

    fun songId(item: MediaItem?): Long? = item?.mediaId?.toLongOrNull()

    const val EXTRA_PATH = "swan.path"
}

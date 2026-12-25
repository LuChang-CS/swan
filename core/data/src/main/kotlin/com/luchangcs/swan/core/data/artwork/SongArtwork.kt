package com.luchangcs.swan.core.data.artwork

import android.content.Context
import android.net.Uri
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.Options
import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.model.ArtworkRef
import okio.Buffer
import java.io.File
import java.io.FileInputStream

/** Loads [ArtworkRef]s: embedded picture, else `cover.jpg` / `folder.jpg` next to the file. */
class SongArtworkFetcher(private val data: ArtworkRef, private val options: Options, private val context: Context) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val (bytes, mime) = (if (data.isImage) imageFile() else embedded() ?: folderImage()) ?: return null
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), options.fileSystem),
            mimeType = mime,
            dataSource = DataSource.DISK,
        )
    }

    private fun embedded(): Pair<ByteArray, String>? = runCatching {
        val file = File(data.path)
        val meta = if (file.canRead()) {
            TagReader.read(file, readPictures = true)
        } else {
            context.contentResolver.openFileDescriptor(Uri.parse(data.uri), "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { TagReader.read(FileChannelSource(it.channel) {}, readPictures = true) }
            }
        }
        meta?.frontCover?.let { it.data to it.mimeType }
    }.getOrNull()

    private fun imageFile(): Pair<ByteArray, String>? = runCatching {
        val f = File(data.path)
        f.readBytes() to if (f.extension.equals("png", true)) "image/png" else "image/jpeg"
    }.getOrNull()

    private fun folderImage(): Pair<ByteArray, String>? {
        val dir = File(data.path).parentFile ?: return null
        val candidate = FOLDER_NAMES.firstNotNullOfOrNull { n -> File(dir, n).takeIf { it.canRead() } } ?: return null
        val mime = if (candidate.extension.equals("png", true)) "image/png" else "image/jpeg"
        return runCatching { candidate.readBytes() to mime }.getOrNull()
    }

    class Factory(private val context: Context) : Fetcher.Factory<ArtworkRef> {
        override fun create(data: ArtworkRef, options: Options, imageLoader: ImageLoader): Fetcher =
            SongArtworkFetcher(data, options, context)
    }

    object ArtworkKeyer : Keyer<ArtworkRef> {
        override fun key(data: ArtworkRef, options: Options): String = "art:${data.songId}:${data.path}"
    }

    private companion object {
        val FOLDER_NAMES = listOf("cover.jpg", "cover.png", "folder.jpg", "folder.png", "Cover.jpg", "Folder.jpg", "front.jpg", "AlbumArt.jpg")
    }
}

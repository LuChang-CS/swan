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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.Path.Companion.toOkioPath
import okio.buffer
import okio.source
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream

/** Loads [ArtworkRef]s: embedded picture, else `cover.jpg` / `folder.jpg` next to the file. */
class SongArtworkFetcher(private val data: ArtworkRef, private val options: Options, private val context: Context) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        if (data.isImage) return imageFile()?.let { (bytes, mime) -> result(bytes, mime) }
        // Very large embedded covers (several MB, e.g. 4000 px scans) are shrunk once and kept on disk: reading them
        // again for every list row and size would exhaust memory.
        val file = File(data.path)
        val cached = cacheFile(file)
        if (cached.isFile) return SourceFetchResult(ImageSource(cached.toOkioPath(), options.fileSystem), "image/jpeg", DataSource.DISK)
        val (bytes, mime) = largeArt.withPermit { embedded() } ?: folderImage() ?: return null
        if (bytes.size > LARGE_BYTES) {
            val small = largeArt.withPermit { shrink(bytes) }
            if (small != null) {
                runCatching { cached.parentFile?.mkdirs(); cached.writeBytes(small) }
                return result(small, "image/jpeg")
            }
        }
        return result(bytes, mime)
    }

    private fun result(bytes: ByteArray, mime: String) = SourceFetchResult(
        // Streams the array instead of copying it into a buffer.
        source = ImageSource(ByteArrayInputStream(bytes).source().buffer(), options.fileSystem),
        mimeType = mime,
        dataSource = DataSource.DISK,
    )

    private fun cacheFile(file: File): File =
        File(context.cacheDir, "art/${"${data.songId}:${data.identity}:${file.lastModified()}:${file.length()}".hashCode().toUInt()}.jpg")

    /** Downsamples to at most [MAX_SIDE] px; null if the picture can't be decoded. */
    private fun shrink(bytes: ByteArray): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it); bmp.recycle() }.toByteArray()
    }.getOrNull()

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
        override fun key(data: ArtworkRef, options: Options): String = "art:${data.songId}:${data.identity}"
    }

    private companion object {
        /** Files opened from outside the library have no path (and no song id): their URI tells them apart. */
        val ArtworkRef.identity: String get() = path.ifEmpty { uri }
        const val LARGE_BYTES = 1_500_000
        const val MAX_SIDE = 1_200
        /** At most two big pictures in memory at once. */
        val largeArt = Semaphore(2)
        val FOLDER_NAMES = listOf("cover.jpg", "cover.png", "folder.jpg", "folder.png", "Cover.jpg", "Folder.jpg", "front.jpg", "AlbumArt.jpg")
    }
}

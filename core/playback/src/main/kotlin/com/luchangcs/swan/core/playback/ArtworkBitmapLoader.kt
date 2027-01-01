package com.luchangcs.swan.core.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.luchangcs.swan.core.data.artwork.FolderArt
import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.tags.TagReader
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Loads notification / lock screen artwork for Swan's artwork URIs (see [MediaItems.artworkUri]) from embedded pictures. */
@UnstableApi
class ArtworkBitmapLoader(private val context: Context) : BitmapLoader {
    // One thread that ends when idle: the service makes a new loader every time it starts, and a plain single-thread
    // executor would leave its thread behind each time.
    private val executor: ListeningExecutorService = MoreExecutors.listeningDecorator(
        ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, LinkedBlockingQueue()) { r -> Thread(r, "swan-artwork") }
            .apply { allowCoreThreadTimeOut(true) },
    )
    private val fallback = DataSourceBitmapLoader.Builder(context).build()

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = executor.submit<Bitmap> { decode(data) }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        // Our own URIs are read directly (the path rides along), without going through the provider.
        if (!MediaItems.isArtworkUri(uri)) return fallback.loadBitmap(uri)
        return executor.submit<Bitmap> {
            val path = uri.getQueryParameter("path").orEmpty()
            val contentUri = uri.getQueryParameter("uri")
            // Only a song's own artwork: controllers from other apps can send URIs too, so a path is never read as an
            // arbitrary image here.
            val bytes = coverBytes(context, path, contentUri) ?: throw IOException("no artwork")
            decode(bytes)
        }
    }

    private fun decode(bytes: ByteArray): Bitmap = decodeScaled(bytes, MAX_SIZE)

    companion object {
        private const val MAX_SIZE = 720

        /** The picture for a song file (embedded, else cover.jpg next to it), or the image file itself for [isImage]. */
        fun coverBytes(context: Context, path: String, contentUri: String?, isImage: Boolean = false): ByteArray? =
            if (isImage) runCatching { File(path).readBytes() }.getOrNull() else readEmbedded(context, path, contentUri) ?: folderImage(path)

        fun decodeScaled(bytes: ByteArray, maxSize: Int): Bitmap {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxSize) sample *= 2
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw IOException("cannot decode artwork")
        }

        private fun readEmbedded(context: Context, path: String, contentUri: String?): ByteArray? = runCatching {
        val file = File(path)
        val meta = if (file.canRead()) {
            TagReader.read(file, readPictures = true)
        } else {
            contentUri?.let { Uri.parse(it) }?.let { u ->
                context.contentResolver.openFileDescriptor(u, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { TagReader.read(FileChannelSource(it.channel) {}, readPictures = true) }
                }
            }
        }
        meta?.frontCover?.data
    }.getOrNull()

        private fun folderImage(path: String): ByteArray? = runCatching { FolderArt.find(path)?.readBytes() }.getOrNull()
    }
}

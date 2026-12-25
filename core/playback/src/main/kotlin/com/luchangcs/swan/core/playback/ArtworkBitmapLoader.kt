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
import com.luchangcs.swan.core.metadata.io.FileChannelSource
import com.luchangcs.swan.core.metadata.tags.TagReader
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.concurrent.Executors

/** Loads notification / lock screen artwork for `swan-art://` URIs from embedded pictures. */
@UnstableApi
class ArtworkBitmapLoader(private val context: Context) : BitmapLoader {
    private val executor: ListeningExecutorService = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val fallback = DataSourceBitmapLoader.Builder(context).build()

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = executor.submit<Bitmap> { decode(data) }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        if (uri.scheme != MediaItems.ART_SCHEME) return fallback.loadBitmap(uri)
        return executor.submit<Bitmap> {
            val path = uri.getQueryParameter("path").orEmpty()
            val contentUri = uri.getQueryParameter("uri")
            val bytes = readEmbedded(path, contentUri) ?: folderImage(path) ?: throw IOException("no artwork")
            decode(bytes)
        }
    }

    private fun readEmbedded(path: String, contentUri: String?): ByteArray? = runCatching {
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

    private fun folderImage(path: String): ByteArray? {
        val dir = File(path).parentFile ?: return null
        return listOf("cover.jpg", "cover.png", "folder.jpg", "folder.png").map { File(dir, it) }.firstOrNull { it.canRead() }?.readBytes()
    }

    private fun decode(bytes: ByteArray): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_SIZE) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("cannot decode artwork")
    }

    private companion object {
        const val MAX_SIZE = 720
    }
}

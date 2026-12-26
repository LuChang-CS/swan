package com.luchangcs.swan.core.data.tags

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import coil3.SingletonImageLoader
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.metadata.tags.TagEdit
import com.luchangcs.swan.core.metadata.tags.TagReader
import com.luchangcs.swan.core.metadata.tags.TagWriter
import com.luchangcs.swan.core.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

class EditableSong(
    val song: Song,
    val tags: TagEdit,
    val cover: ByteArray?,
    val supported: Boolean,
)

sealed interface SaveResult {
    data object Success : SaveResult
    /** Android asks the user before an app may modify a file it did not create. */
    class NeedsPermission(val intentSender: IntentSender) : SaveResult
    class Failed(val message: String) : SaveResult
}

@Singleton
class TagEditorRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val scanner: LibraryScanner,
) {
    suspend fun load(songId: Long): EditableSong? = withContext(Dispatchers.IO) {
        val song = library.songsByIds(listOf(songId)).firstOrNull() ?: return@withContext null
        val file = File(song.path)
        val meta = runCatching { TagReader.read(file, readPictures = true) }.getOrNull()
        EditableSong(song, meta?.let(TagEdit::from) ?: TagEdit(title = song.title), meta?.frontCover?.data, TagWriter.supports(file) && !song.isCueTrack)
    }

    suspend fun save(song: Song, edit: TagEdit): SaveResult = withContext(Dispatchers.IO) {
        val result = runCatching {
            // On Android 10 legacy storage can read but not write without WRITE_EXTERNAL_STORAGE, so go through MediaStore.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
                TagWriter.write(File(song.path), edit, File(context.cacheDir, "tagwriter"))
            } else {
                val uri = contentUri(song) ?: return@withContext SaveResult.Failed("not in MediaStore")
                try {
                    context.contentResolver.openFileDescriptor(uri, "rw")!!.use { pfd ->
                        java.io.FileInputStream(pfd.fileDescriptor).channel.use { reader ->
                            java.io.FileOutputStream(pfd.fileDescriptor).channel.use { writer ->
                                TagWriter.write(TagWriter.Io(reader, writer), edit, File(context.cacheDir, "tagwriter"))
                            }
                        }
                    }
                } catch (e: SecurityException) {
                    val sender = when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender
                        e is RecoverableSecurityException -> e.userAction.actionIntent.intentSender
                        else -> throw e
                    }
                    return@withContext SaveResult.NeedsPermission(sender)
                }
            }
        }
        result.exceptionOrNull()?.let { return@withContext SaveResult.Failed(it.message ?: it.javaClass.simpleName) }
        mediaScan(song.path)
        SingletonImageLoader.get(context).memoryCache?.clear()
        scanner.scan(force = false)
        SaveResult.Success
    }

    /** Downscales very large images so covers stay a reasonable size inside the file. */
    fun prepareCover(bytes: ByteArray): Pair<String, ByteArray> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (maxSide <= MAX_COVER && bytes.size <= MAX_BYTES) return (bounds.outMimeType ?: "image/jpeg") to bytes
        var sample = 1
        while (maxSide / (sample * 2) >= MAX_COVER) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return "image/jpeg" to bytes
        val scale = MAX_COVER.toFloat() / maxOf(bmp.width, bmp.height)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
        return "image/jpeg" to out.toByteArray()
    }

    private fun contentUri(song: Song): Uri? {
        val uri = Uri.parse(song.uri)
        if (uri.scheme == "content") return uri
        return context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID), "${MediaStore.Audio.Media.DATA} = ?", arrayOf(song.path), null,
        )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0)) else null }
    }

    private suspend fun mediaScan(path: String) = suspendCancellableCoroutine { cont ->
        MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ -> if (cont.isActive) cont.resume(Unit) }
    }

    private companion object {
        const val MAX_COVER = 1_600
        const val MAX_BYTES = 1_500_000
    }
}

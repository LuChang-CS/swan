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
import android.util.Log
import coil3.SingletonImageLoader
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.LyricsRepository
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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

class EditableSong(
    val song: Song,
    val tags: TagEdit,
    val cover: ByteArray?,
    val supported: Boolean,
    /** The file's tags couldn't be read completely (damaged file), so editing is off to avoid erasing them. */
    val unreadable: Boolean = false,
)

sealed interface SaveResult {
    data object Success : SaveResult
    /** Android asks the user before an app may modify a file it did not create. */
    class NeedsPermission(val intentSender: IntentSender) : SaveResult
    class Failed(val message: String) : SaveResult
    /** Writing stopped midway; a complete copy is kept and the edit is finished on the next start. */
    data object Interrupted : SaveResult
}

@Singleton
class TagEditorRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val scanner: LibraryScanner,
    private val lyrics: LyricsRepository,
) {
    suspend fun load(songId: Long): EditableSong? = withContext(Dispatchers.IO) {
        val song = library.songsByIds(listOf(songId)).firstOrNull() ?: return@withContext null
        val file = File(song.path)
        // Strict: saving a partial read would erase the tags that couldn't be read.
        val meta = runCatching { TagReader.read(file, readPictures = true, strict = true) }.getOrNull()
        val writable = TagWriter.supports(file)
        EditableSong(song, meta?.let(TagEdit::from) ?: TagEdit(title = song.title), meta?.frontCover?.data, meta != null && writable && !song.isCueTrack, unreadable = meta == null && writable)
    }

    suspend fun save(song: Song, edit: TagEdit): SaveResult = withContext(Dispatchers.IO) {
        val result = runCatching {
            // On Android 10 legacy storage can read but not write without WRITE_EXTERNAL_STORAGE, so go through MediaStore.
            val direct = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
            val uri = if (direct) null else contentUri(song) ?: return@withContext SaveResult.Failed("not in MediaStore")
            // Recorded before the file is touched, so even a process killed while copying back is finished on the next start.
            var pending: Pending? = null
            try {
                openForWrite(song.path, uri) { io ->
                    TagWriter.write(io, edit, tempDir()) { tail, offset -> pending = Pending(tail, song.path, uri, offset).also { it.save() } }
                }
                pending?.delete()
            } catch (e: TagWriter.InterruptedWriteException) {
                // The file is incomplete but e.tail holds the rest: finish now if possible, otherwise on the next start.
                val interrupted = pending ?: Pending(e.tail, song.path, uri, e.offset).also { it.save() }
                if (runCatching { finish(interrupted) }.isFailure) {
                    return@withContext SaveResult.Interrupted
                }
            } catch (e: SecurityException) {
                if (direct) throw e
                run {
                    val sender = when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> MediaStore.createWriteRequest(context.contentResolver, listOf(requireNotNull(uri))).intentSender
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
        lyrics.sourceChanged(song.id)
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

    /**
     * Completes tag writes that were interrupted (storage full, card removed, app killed while copying back) using the
     * copies kept in [tempDir]; leftovers of writes that never started touching the file are deleted.
     */
    suspend fun recoverInterruptedWrites() = withContext(Dispatchers.IO) {
        val dir = tempDir()
        val files = dir.listFiles() ?: return@withContext
        val pending = files.filter { it.name.endsWith(PENDING) }.mapNotNull { Pending.load(it) }
        val kept = pending.mapTo(HashSet()) { it.tail.name }
        files.filter { !it.name.endsWith(PENDING) && it.name !in kept }.forEach { it.delete() }
        pending.forEach { p ->
            runCatching { finish(p) }
                .onSuccess { mediaScan(p.path) }
                .onFailure { Log.w("TagEditor", "could not complete ${p.path}: $it") }
        }
    }

    private fun finish(p: Pending) {
        openForWrite(p.path, p.uri) { io -> TagWriter.complete(io, p.tail, p.offset) }
        p.delete()
    }

    private fun <T> openForWrite(path: String, uri: Uri?, block: (TagWriter.Io) -> T): T =
        if (uri == null) {
            RandomAccessFile(File(path), "rw").use { raf -> block(TagWriter.Io(raf.channel, raf.channel)) }
        } else {
            context.contentResolver.openFileDescriptor(uri, "rw")!!.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { reader ->
                    FileOutputStream(pfd.fileDescriptor).channel.use { writer -> block(TagWriter.Io(reader, writer)) }
                }
            }
        }

    /** Kept in files/, not cache/: the system may clear the cache exactly when storage runs out. */
    private fun tempDir() = File(context.filesDir, "tagwriter").apply { mkdirs() }

    /** An interrupted write: [tail] belongs at [offset] of the file at [path] (opened through [uri] when not null). */
    private class Pending(val tail: File, val path: String, val uri: Uri?, val offset: Long) {
        private val record get() = File(tail.parentFile, tail.name + PENDING)

        fun save() = FileOutputStream(record).use { out ->
            out.write(listOf(tail.name, path, uri?.toString().orEmpty(), offset.toString()).joinToString("\n").toByteArray())
            out.fd.sync()
        }

        fun delete() {
            tail.delete()
            record.delete()
        }

        companion object {
            fun load(record: File): Pending? = runCatching {
                val (name, path, uri, offset) = record.readText().split('\n')
                val tail = File(record.parentFile, name)
                if (!tail.isFile) { record.delete(); return null }
                Pending(tail, path, uri.takeIf { it.isNotEmpty() }?.let(Uri::parse), offset.toLong())
            }.getOrNull()
        }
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
        const val PENDING = ".pending"
        const val MAX_COVER = 1_600
        const val MAX_BYTES = 1_500_000
    }
}

package com.luchangcs.swan.core.data.files

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.room.withTransaction
import com.luchangcs.swan.core.database.SwanDatabase
import com.luchangcs.swan.core.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DeleteResult {
    data object Deleted : DeleteResult
    /** Android asks the user first; call [SongFiles.finishDelete] when the request was approved. */
    class NeedsPermission(val intentSender: IntentSender) : DeleteResult
    class Failed(val message: String) : DeleteResult
}

/** Deleting songs' files from the device (and from the library). */
@Singleton
class SongFiles @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: SwanDatabase,
    private val settings: com.luchangcs.swan.core.data.settings.SettingsRepository,
    private val scanner: com.luchangcs.swan.core.data.scan.LibraryScanner,
) {
    private val dao = db.libraryDao()

    /**
     * Hides a song without touching its file: it leaves the library (with its favorites, playlist entries and
     * statistics) and stays out of later scans until [unhide].
     */
    suspend fun hide(song: Song) = withContext(Dispatchers.IO) {
        settings.updateLibrary { it.copy(hiddenFiles = it.hiddenFiles + song.path) }
        removeFromLibrary(song)
    }

    /** Brings hidden files back (they are scanned in again as new songs). */
    suspend fun unhide(paths: Collection<String>) {
        settings.updateLibrary { it.copy(hiddenFiles = it.hiddenFiles - paths.toSet()) }
        scanner.scanInBackground()
    }

    suspend fun delete(song: Song): DeleteResult = withContext(Dispatchers.IO) {
        val file = File(song.path)
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager() -> {
                    if (file.exists() && !file.delete()) return@withContext DeleteResult.Failed("could not delete ${file.name}")
                    finishDelete(song)
                    DeleteResult.Deleted
                }
                else -> {
                    val uri = contentUri(song) ?: run {
                        // Not in MediaStore any more: the file is already gone.
                        if (file.exists()) return@withContext DeleteResult.Failed("not in MediaStore")
                        finishDelete(song)
                        return@withContext DeleteResult.Deleted
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        DeleteResult.NeedsPermission(MediaStore.createDeleteRequest(context.contentResolver, listOf(uri)).intentSender)
                    } else {
                        try {
                            context.contentResolver.delete(uri, null, null)
                            finishDelete(song)
                            DeleteResult.Deleted
                        } catch (e: RecoverableSecurityException) {
                            DeleteResult.NeedsPermission(e.userAction.actionIntent.intentSender)
                        }
                    }
                }
            }
        }.getOrElse { DeleteResult.Failed(it.message ?: it.javaClass.simpleName) }
    }

    /**
     * After the file is gone: removes the song from the library (with its favorites, playlist entries and statistics)
     * and from MediaStore. On Android 10 an approved request still has to delete the file itself.
     */
    suspend fun finishDelete(song: Song) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) contentUri(song)?.let { runCatching { context.contentResolver.delete(it, null, null) } }
        removeFromLibrary(song)
        MediaScannerConnection.scanFile(context, arrayOf(song.path), null, null)
    }

    private suspend fun removeFromLibrary(song: Song) {
        val ids = listOfNotNull(dao.songByPath(song.path)?.id, song.id.takeIf { it > 0 }).distinct()
        db.withTransaction {
            if (ids.isNotEmpty()) dao.deleteSongs(ids)
            dao.deleteOrphanAlbums()
            dao.deleteOrphanGenres()
            dao.deleteOrphanArtists()
        }
    }

    private fun contentUri(song: Song): Uri? {
        val uri = Uri.parse(song.uri)
        if (uri.scheme == "content") return uri
        return context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media._ID), "${MediaStore.Audio.Media.DATA} = ?", arrayOf(song.path), null,
        )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0)) else null }
    }
}

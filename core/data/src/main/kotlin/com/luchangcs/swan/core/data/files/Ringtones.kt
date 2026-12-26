package com.luchangcs.swan.core.data.files

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import com.luchangcs.swan.core.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Sets a song as the phone's ringtone, notification sound or alarm. */
object Ringtones {
    enum class Kind(val type: Int) {
        RINGTONE(RingtoneManager.TYPE_RINGTONE),
        NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION),
        ALARM(RingtoneManager.TYPE_ALARM),
    }

    /** Changing the default sounds needs the "Modify system settings" special access. */
    fun canWrite(context: Context): Boolean = Settings.System.canWrite(context)

    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}"))

    /** False when the file isn't in Android's media library (the system sound player could not read it) or the call fails. */
    suspend fun set(context: Context, song: Song, kind: Kind): Boolean = withContext(Dispatchers.IO) {
        val uri = mediaStoreUri(context, song) ?: return@withContext false
        runCatching { RingtoneManager.setActualDefaultRingtoneUri(context, kind.type, uri) }.isSuccess
    }

    private suspend fun mediaStoreUri(context: Context, song: Song): Uri? {
        if (song.uri.startsWith("content://media/")) return Uri.parse(song.uri)
        if (song.path.isEmpty()) return null
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        runCatching {
            context.contentResolver.query(collection, arrayOf(MediaStore.Audio.Media._ID), "${MediaStore.Audio.Media.DATA} = ?", arrayOf(song.path), null)
                ?.use { c -> if (c.moveToFirst()) return ContentUris.withAppendedId(collection, c.getLong(0)) }
        }
        // Not indexed yet: ask the media scanner (it returns null for folders it skips, e.g. with .nomedia).
        return withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                MediaScannerConnection.scanFile(context, arrayOf(song.path), null) { _, uri -> if (cont.isActive) cont.resume(uri) }
            }
        }
    }
}

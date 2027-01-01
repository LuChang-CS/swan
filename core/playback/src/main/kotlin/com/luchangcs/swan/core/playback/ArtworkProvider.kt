package com.luchangcs.swan.core.playback

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ApplicationInfo
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.media3.common.util.UnstableApi
import com.luchangcs.swan.core.data.playlist.PlaylistRepository
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.model.artwork
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException

/**
 * Serves cover art to the apps that browse Swan's library from outside — Android Auto, a car's media centre,
 * the system media controls — which can't read Swan's files themselves. Read-only, pictures only, and only for
 * songs and playlists in the library (looked up by id), to those callers.
 */
@UnstableApi
class ArtworkProvider : ContentProvider() {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ArtworkEntryPoint {
        fun library(): LibraryRepository
        fun playlists(): PlaylistRepository
    }

    override fun onCreate(): Boolean {
        MediaItems.artAuthority = context!!.packageName + AUTHORITY_SUFFIX
        return true
    }

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read-only")
        val context = context ?: throw FileNotFoundException()
        // Debug builds also answer adb's shell, for testing.
        val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val caller = callingPackage
        if (Binder.getCallingUid() != Process.myUid() && caller !in ALLOWED && !(debuggable && caller == "com.android.shell")) throw SecurityException("not allowed: $caller")
        val id = uri.pathSegments.getOrNull(1)?.toLongOrNull() ?: throw FileNotFoundException(uri.toString())
        val ep = EntryPointAccessors.fromApplication(context.applicationContext, ArtworkEntryPoint::class.java)
        val bytes = runBlocking {
            when (uri.pathSegments.firstOrNull()) {
                "song" -> ep.library().songsByIds(listOf(id)).firstOrNull()?.let { ArtworkBitmapLoader.coverBytes(context, it.path, it.uri) }
                // The playlist's own picture, else its first song with a cover (as Swan shows it).
                "playlist" -> (ep.playlists().playlists().first().firstOrNull { it.id == id }?.cover
                    ?: ep.playlists().songs(id).first().firstOrNull { it.song.hasArt }?.song?.artwork)
                    ?.let { ArtworkBitmapLoader.coverBytes(context, it.path, it.uri, it.isImage) }
                else -> null
            }
        } ?: throw FileNotFoundException(uri.toString())
        // Cars show small tiles: a modest JPEG is plenty and quick to send.
        val jpeg = ByteArrayOutputStream().also { ArtworkBitmapLoader.decodeScaled(bytes, MAX_SIZE).compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
        val (read, write) = ParcelFileDescriptor.createPipe()
        Thread { runCatching { ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(jpeg) } } }.start()
        return read
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private companion object {
        const val AUTHORITY_SUFFIX = ".art"
        const val MAX_SIZE = 512
        val ALLOWED = setOf(
            "com.google.android.projection.gearhead", // Android Auto
            "com.android.car.media", // Android Automotive media centre
            "com.google.android.apps.automotive.media",
            "com.android.systemui",
            "com.google.android.wearable.app",
        )
    }
}

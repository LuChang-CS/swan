package com.luchangcs.swan.core.data.files

import android.content.Context
import android.net.Uri
import com.luchangcs.swan.core.data.scan.SongIndexer
import com.luchangcs.swan.core.model.ArtworkRef
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pictures the user picked for artists, kept in app storage by a hash of the artist's name (so they survive
 * rescans, which may renumber artists). Without one, an artist shows the cover of one of their songs.
 */
@Singleton
class ArtistImages @Inject constructor(@ApplicationContext private val context: Context) {
    private val dir = File(context.filesDir, "artist_images")
    private val _files = MutableStateFlow(load())

    /** Picked images by name hash; changes whenever one is set or removed. */
    val files: StateFlow<Map<String, File>> = _files.asStateFlow()

    private fun load(): Map<String, File> =
        dir.listFiles().orEmpty().filter { it.name.endsWith(".jpg") }.associateBy { it.name.substringBefore('-') }

    /** The picked image of [artist], if any. */
    fun imageFor(artist: String, files: Map<String, File> = _files.value): ArtworkRef? =
        files[hash(artist)]?.let { ArtworkRef(-1, it.path, "", isImage = true) }

    /** Copies (downsized) [image] as the artist's picture. */
    suspend fun set(artist: String, image: Uri): Boolean = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val key = hash(artist)
        // A new name each time, so cached bitmaps of the previous picture aren't shown.
        val file = File(dir, "$key-${System.currentTimeMillis()}.jpg")
        val ok = ImageFiles.importScaled(context, image, file, MAX_PX)
        if (ok) {
            dir.listFiles().orEmpty().filter { it.name.startsWith("$key-") && it != file }.forEach { it.delete() }
            _files.value = load()
        }
        ok
    }

    suspend fun clear(artist: String) = withContext(Dispatchers.IO) {
        val key = hash(artist)
        dir.listFiles().orEmpty().filter { it.name.startsWith("$key-") }.forEach { it.delete() }
        _files.value = load()
    }

    private fun hash(artist: String): String =
        MessageDigest.getInstance("SHA-1").digest(SongIndexer.nameKey(artist).toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MAX_PX = 1200
    }
}

package com.luchangcs.swan.core.data.scan

import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.luchangcs.swan.core.data.settings.LibrarySettings
import java.io.File

/** Lists candidate audio files from MediaStore, plus formats MediaStore ignores when all-files access is granted. */
internal class MediaDiscovery(private val context: Context) {
    /** @return null when MediaStore couldn't be queried (it must not look like an empty library). */
    fun discover(settings: LibrarySettings): List<DiscoveredFile>? {
        val found = LinkedHashMap<String, DiscoveredFile>()
        (queryMediaStore() ?: return null).forEach { found[it.path] = it }
        if (StorageAccess.hasAllFiles()) walkFolders(settings).forEach { found.putIfAbsent(it.path, it) }
        return found.values.filter { f -> accept(f, settings) }
    }

    private fun accept(f: DiscoveredFile, s: LibrarySettings): Boolean {
        if (!inFolders(f.path, s)) return false
        val d = f.durationMs
        return d == null || d <= 0 || d >= s.minDurationSec * 1000L
    }

    private fun queryMediaStore(): List<DiscoveredFile>? {
        val uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val cols = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DURATION,
        )
        // Until Android has read a new file its flags (and size / date) can still be empty: treat that as "not set".
        fun notSet(col: String) = "($col = 0 OR $col IS NULL)"
        val selection = buildString {
            append(notSet(MediaStore.Audio.Media.IS_RINGTONE))
            append(" AND ").append(notSet(MediaStore.Audio.Media.IS_NOTIFICATION))
            append(" AND ").append(notSet(MediaStore.Audio.Media.IS_ALARM))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) append(" AND ").append(notSet(MediaStore.Audio.Media.IS_RECORDING))
        }
        val out = mutableListOf<DiscoveredFile>()
        val cursor = context.contentResolver.query(uri, cols, selection, null, null) ?: return null
        cursor.use { c ->
            while (c.moveToNext()) {
                val path = c.getString(1) ?: continue
                var size = c.getLong(2)
                var modifiedAt = c.getLong(3) * 1000
                // Not read by Android yet: take size and date from the file itself.
                if (size <= 0 || modifiedAt <= 0) {
                    val f = File(path)
                    if (size <= 0) size = f.length()
                    if (modifiedAt <= 0) modifiedAt = f.lastModified()
                }
                out += DiscoveredFile(
                    path = path,
                    mediaStoreId = c.getLong(0),
                    size = size,
                    modifiedAt = modifiedAt,
                    addedAt = c.getLong(4).takeIf { it > 0 }?.times(1000) ?: modifiedAt,
                    durationMs = c.getLong(5).takeIf { it > 0 },
                )
            }
        }
        return out
    }

    /**
     * Files MediaStore doesn't list. In the user's own music folders: every playable file it hasn't indexed, also when
     * the chosen folder itself is marked .nomedia. Otherwise only the formats MediaStore commonly ignores, in Music and
     * Download. Sub-folders marked .nomedia (app sounds, caches) are skipped either way.
     */
    private fun walkFolders(settings: LibrarySettings): List<DiscoveredFile> {
        val chosen = settings.includedFolders.isNotEmpty()
        val roots = if (chosen) settings.includedFolders.map(::File)
        else listOf(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
        // Not .mp4 there: in a folder Android skipped, that is more likely a video than music.
        val extensions = if (chosen) EXTRA_EXTENSIONS + LibraryScanner.NATIVE_EXTENSIONS - "mp4" + OTHER_EXTENSIONS else EXTRA_EXTENSIONS
        val out = mutableListOf<DiscoveredFile>()
        roots.filter { it.isDirectory }.forEach { root ->
            root.walkTopDown()
                .onEnter { dir -> (chosen && dir == root) || (!dir.name.startsWith('.') && !File(dir, ".nomedia").exists()) }
                .filter { it.isFile && it.extension.lowercase() in extensions }
                .forEach { f -> out += DiscoveredFile(f.absolutePath, null, f.length(), f.lastModified(), f.lastModified(), null) }
        }
        return out
    }

    companion object {
        /** [path] is in the music folders (if any are set) and not in an excluded one. */
        fun inFolders(path: String, s: LibrarySettings): Boolean {
            if (s.excludedFolders.any { path.startsWith(it.trimEnd('/') + "/") }) return false
            return s.includedFolders.isEmpty() || s.includedFolders.any { path.startsWith(it.trimEnd('/') + "/") }
        }

        /** Formats MediaStore commonly does not index as audio. */
        val EXTRA_EXTENSIONS = setOf("ape", "wv", "dsf", "dff", "tta", "tak", "mpc", "wma", "aif", "aiff", "aifc", "mka")
        /** Other formats Android plays, looked for in the user's own music folders. */
        private val OTHER_EXTENSIONS = setOf("aac", "mp2")
    }
}

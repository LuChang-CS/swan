package com.luchangcs.swan.core.data.artwork

import java.io.File

/** The cover picture kept next to the audio files (`cover.jpg` and the like), shared by the app and the notification. */
object FolderArt {
    private val NAMES = listOf(
        "cover.jpg", "cover.png", "folder.jpg", "folder.png",
        "Cover.jpg", "Cover.png", "Folder.jpg", "Folder.png",
        "front.jpg", "front.png", "AlbumArt.jpg",
    )

    /** The picture for the song at [songPath], or null if its folder has none (or can't be read). */
    fun find(songPath: String): File? {
        val dir = File(songPath).parentFile ?: return null
        return NAMES.firstNotNullOfOrNull { n -> File(dir, n).takeIf { it.canRead() } }
    }

    fun mimeType(file: File): String = if (file.extension.equals("png", true)) "image/png" else "image/jpeg"
}

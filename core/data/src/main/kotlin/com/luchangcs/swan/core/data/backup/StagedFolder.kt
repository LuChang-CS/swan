package com.luchangcs.swan.core.data.backup

import java.io.File
import java.io.IOException

/**
 * Replaces the files in [target] all at once: new files are written next to it first, and swapped in by renaming
 * the folders. A write that fails (a full disk) leaves [target] as it was.
 */
internal class StagedFolder(private val target: File) {
    private val staging = File(target.parentFile, "${target.name}.restoring")
    private val old = File(target.parentFile, "${target.name}.old")

    /** Starts empty; a folder left by a restore that was interrupted is cleared first. */
    fun begin() {
        staging.deleteRecursively()
        if (!staging.mkdirs()) throw IOException("Can't create $staging")
    }

    fun write(name: String, text: String) = File(staging, name).writeText(text)

    fun discard() {
        staging.deleteRecursively()
    }

    /** Puts the written files in place of [target]'s, which are deleted. */
    fun commit() {
        old.deleteRecursively()
        if (target.exists() && !target.renameTo(old)) throw IOException("Can't replace $target")
        if (!staging.renameTo(target)) {
            old.renameTo(target)
            throw IOException("Can't replace $target")
        }
        old.deleteRecursively()
    }
}

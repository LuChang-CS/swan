package com.luchangcs.swan.core.data.settings

import android.content.Context
import java.io.File

/**
 * Whether Swan has been able to read the music on this install. Android's backup brings Swan's settings and library
 * back into a new install (a reinstall, a new phone) but not its permissions: this mark is kept in the one folder
 * backups leave out, so such an install can be told from one that had access and lost it.
 */
object ThisInstall {
    private fun mark(context: Context) = File(context.noBackupFilesDir, "music_access")

    fun hadAccess(context: Context): Boolean = mark(context).exists()

    fun noteAccess(context: Context) {
        runCatching { mark(context).createNewFile() }
    }
}

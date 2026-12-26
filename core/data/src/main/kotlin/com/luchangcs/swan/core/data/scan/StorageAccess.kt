package com.luchangcs.swan.core.data.scan

import android.os.Build
import android.os.Environment

object StorageAccess {
    /**
     * Direct file-path access to shared storage: "All files access" on Android 11+,
     * legacy storage (requestLegacyExternalStorage + read permission) on Android 10.
     */
    fun hasAllFiles(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else Environment.isExternalStorageLegacy()

    /** The "All files access" system screen only exists on Android 11+. */
    val canRequestAllFiles: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
}

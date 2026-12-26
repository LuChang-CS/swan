package com.luchangcs.swan.core.data.scan

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment

object StorageAccess {
    /** The runtime permission that lets Swan see music in MediaStore. */
    val audioPermission: String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    /** Whether Swan can list the user's music at all (media permission or all-files access). */
    fun hasAudioAccess(context: Context): Boolean =
        context.checkSelfPermission(audioPermission) == PackageManager.PERMISSION_GRANTED ||
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    /**
     * Direct file-path access to shared storage: "All files access" on Android 11+,
     * legacy storage (requestLegacyExternalStorage + read permission) on Android 10.
     */
    fun hasAllFiles(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else Environment.isExternalStorageLegacy()

    /** The "All files access" system screen only exists on Android 11+. */
    val canRequestAllFiles: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
}

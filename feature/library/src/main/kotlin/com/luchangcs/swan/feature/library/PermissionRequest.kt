package com.luchangcs.swan.feature.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Asks for [permission]; when Android answers "denied" without showing anything (the user chose "don't ask again"
 * earlier), opens Swan's system settings page instead, the only place it can still be granted.
 * @return a function that starts the request.
 */
@Composable
fun rememberPermissionRequest(context: Context, permission: String, onGranted: () -> Unit = {}): () -> Unit {
    val launchedAt = remember { longArrayOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onGranted() else if (SystemClock.elapsedRealtime() - launchedAt[0] < AUTO_DENY_MS) openAppSettings(context)
    }
    return {
        launchedAt[0] = SystemClock.elapsedRealtime()
        launcher.launch(permission)
    }
}

fun openAppSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
}

/** A system dialog takes longer than this to be answered by a person. */
private const val AUTO_DENY_MS = 400L

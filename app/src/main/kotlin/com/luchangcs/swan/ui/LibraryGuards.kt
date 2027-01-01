package com.luchangcs.swan.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.R
import com.luchangcs.swan.core.data.scan.StorageAccess
import com.luchangcs.swan.core.model.ScanState
import com.luchangcs.swan.feature.library.rememberPermissionRequest

/**
 * Two safety prompts over the whole app: the music permission was revoked (the library is kept, nothing plays until
 * it's granted again), and a scan found many songs missing (removed only when the user confirms).
 */
@Composable
fun LibraryGuards(appVm: AppViewModel) {
    val context = LocalContext.current
    var hasAccess by rememberSaveable { mutableStateOf(true) }
    var dismissed by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                val now = StorageAccess.hasAudioAccess(context)
                if (now && !hasAccess) appVm.rescan()
                hasAccess = now
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val request = rememberPermissionRequest(context, StorageAccess.audioPermission)
    if (!hasAccess && !dismissed) {
        AlertDialog(
            onDismissRequest = { dismissed = true },
            title = { Text(stringResource(R.string.guard_permission_title)) },
            text = { Text(stringResource(R.string.guard_permission_text)) },
            confirmButton = { TextButton(onClick = request) { Text(stringResource(R.string.guard_permission_grant)) } },
            dismissButton = { TextButton(onClick = { dismissed = true }) { Text(stringResource(R.string.guard_later)) } },
        )
    }

    val scan by appVm.scanState.collectAsStateWithLifecycle()
    val held = (scan as? ScanState.Finished)?.held ?: 0
    if (held > 0) {
        AlertDialog(
            onDismissRequest = appVm::keepMissing,
            title = { Text(pluralStringResource(R.plurals.guard_missing_title, held, held)) },
            text = { Text(stringResource(R.string.guard_missing_text)) },
            confirmButton = {
                TextButton(onClick = appVm::removeMissing) { Text(stringResource(R.string.guard_missing_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = appVm::keepMissing) { Text(stringResource(R.string.guard_missing_keep)) } },
        )
    }
}

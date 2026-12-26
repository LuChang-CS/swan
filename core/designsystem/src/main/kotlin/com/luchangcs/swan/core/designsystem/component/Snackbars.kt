package com.luchangcs.swan.core.designsystem.component

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The app-wide snackbar host (above the mini player), for short notices with an action such as "Undo". */
val LocalSnackbarHost = staticCompositionLocalOf<SnackbarHostState?> { null }

/** Shows [message]; runs [onAction] if the user taps [actionLabel] before it goes away. */
fun SnackbarHostState.notify(scope: CoroutineScope, message: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    scope.launch {
        currentSnackbarData?.dismiss()
        val r = showSnackbar(message, actionLabel, withDismissAction = actionLabel == null, duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) onAction()
    }
}

/** Shows [message] with "Undo" in the app's snackbar; returns the function to call with the undo action. */
@androidx.compose.runtime.Composable
fun rememberUndoNotice(message: String): (onUndo: () -> Unit) -> Unit {
    val host = LocalSnackbarHost.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val label = androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_undo)
    return androidx.compose.runtime.remember(host, message, label) { { onUndo -> host?.notify(scope, message, label, onUndo) } }
}

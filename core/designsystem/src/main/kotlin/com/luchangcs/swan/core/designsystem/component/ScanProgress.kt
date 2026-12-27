package com.luchangcs.swan.core.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.R
import com.luchangcs.swan.core.model.ScanState

/**
 * What a running scan is doing, for places where the library is still empty (first launch): looking for files
 * (indeterminate), then reading them one by one with a count and the file name, so it never looks stuck.
 */
@Composable
fun ScanProgressCard(scan: ScanState.Running, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.ds_scan_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Spacer(Modifier.height(12.dp))
            ScanProgressBar(scan, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(
                if (scan.total > 0) stringResource(R.string.ds_scan_reading, scan.processed, scan.total) else stringResource(R.string.ds_scan_finding),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            scan.current?.takeIf { scan.total > 0 }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Determinate once the number of files to read is known; moving (indeterminate) while files are still being found. */
@Composable
fun ScanProgressBar(scan: ScanState.Running, modifier: Modifier = Modifier) {
    if (scan.total > 0) {
        LinearProgressIndicator(progress = { scan.processed.toFloat() / scan.total }, modifier = modifier, drawStopIndicator = {})
    } else {
        LinearProgressIndicator(modifier = modifier)
    }
}

package com.luchangcs.swan.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A list of folders, each with a checkbox (unchecked folders stay listed but don't count) and a delete button.
 * Folders are added with the system folder picker; [accept] can turn a picked path down (it shows its own message).
 */
@Composable
internal fun FolderListDialog(
    title: String,
    hint: String?,
    emptyText: String,
    on: Set<String>,
    off: Set<String>,
    onDismiss: () -> Unit,
    accept: (String) -> Boolean = { true },
    onSave: (on: Set<String>, off: Set<String>) -> Unit,
) {
    val context = LocalContext.current
    var folders by rememberSaveable { mutableStateOf((on + off).sorted()) }
    var checked by rememberSaveable { mutableStateOf(on.toList()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val path = uri?.let(::treeUriToPath)?.trimEnd('/')
        when {
            uri == null -> Unit
            path.isNullOrEmpty() -> android.widget.Toast.makeText(context, R.string.settings_folder_unsupported, android.widget.Toast.LENGTH_LONG).show()
            !accept(path) -> Unit
            else -> {
                if (path !in folders) folders = (folders + path).sorted()
                if (path !in checked) checked = checked + path
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
                if (folders.isEmpty()) {
                    Text(
                        emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(folders, key = { it }) { path ->
                            val isOn = path in checked
                            Row(
                                Modifier.fillMaxWidth().clickable { checked = if (isOn) checked - path else checked + path },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = isOn, onCheckedChange = { checked = if (it) checked + path else checked - path })
                                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                    Text(path.substringAfterLast('/').ifEmpty { path }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        displayPath(path), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { folders = folders - path; checked = checked - path }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.settings_folder_remove))
                                }
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { runCatching { picker.launch(null) } }, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.settings_folder_add))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val on2 = folders.filter { it in checked }.toSet()
                onSave(on2, folders.toSet() - on2)
                onDismiss()
            }) { Text(stringResource(R.string.settings_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.settings_cancel)) } },
    )
}

/** `/storage/emulated/0/Music/Live` -> `Phone storage/Music/Live`; card paths stay as they are. */
@Composable
internal fun displayPath(path: String): String {
    val internal = "/storage/emulated/0"
    return if (path == internal || path.startsWith("$internal/")) stringResource(R.string.settings_storage_internal) + path.removePrefix(internal) else path
}

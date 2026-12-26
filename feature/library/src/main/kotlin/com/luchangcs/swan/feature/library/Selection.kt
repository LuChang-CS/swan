package com.luchangcs.swan.feature.library

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.model.Song

/** Multi-select state for a song list; keys are song ids (or playlist entry ids, which allow duplicates). */
@Stable
class SongSelection {
    var active by mutableStateOf(false)
        private set
    private val keys = mutableStateMapOf<Long, Unit>()

    val size: Int get() = keys.size
    operator fun contains(key: Long) = keys.containsKey(key)

    fun begin() {
        keys.clear()
        active = true
    }

    fun start(key: Long) {
        keys.clear()
        keys[key] = Unit
        active = true
    }

    fun toggle(key: Long) {
        if (keys.remove(key) == null) keys[key] = Unit
    }

    /** Selects everything, or clears the selection when everything is already selected. */
    fun toggleAll(all: Collection<Long>) {
        if (all.isNotEmpty() && all.all { it in keys }) keys.clear() else all.forEach { keys[it] = Unit }
    }

    fun clear() {
        keys.clear()
        active = false
    }

    companion object {
        /** Keeps the selection through rotation, theme / language changes and process death. */
        val Saver: androidx.compose.runtime.saveable.Saver<SongSelection, LongArray> = androidx.compose.runtime.saveable.Saver(
            save = { s -> if (s.active) longArrayOf(1L) + s.keys.keys.toLongArray() else longArrayOf(0L) },
            restore = { a ->
                SongSelection().apply {
                    if (a.firstOrNull() == 1L) {
                        active = true
                        a.drop(1).forEach { keys[it] = Unit }
                    }
                }
            },
        )
    }
}

@Composable
fun rememberSongSelection() = androidx.compose.runtime.saveable.rememberSaveable(saver = SongSelection.Saver) { SongSelection() }

/**
 * Bottom bar for a selection: play, play next, add to queue, add to playlist and (in playlists) remove.
 * [selected] returns the chosen songs in list order.
 */
@Composable
fun SelectionBar(
    selection: SongSelection,
    allKeys: List<Long>,
    selected: () -> List<Song>,
    viewModel: SongActionsViewModel,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
) {
    if (!selection.active) return
    BackHandler { selection.clear() }
    val context = LocalContext.current
    var addTo by remember { mutableStateOf<List<Song>?>(null) }
    addTo?.let { songs -> AddToPlaylistFlow(songs, viewModel, onDismiss = { addTo = null; selection.clear() }) }
    val count = selection.size
    var confirmRemove by remember { mutableStateOf(false) }
    if (confirmRemove && onRemove != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(androidx.compose.ui.res.pluralStringResource(R.plurals.select_remove_confirm, count, count)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { confirmRemove = false; onRemove(); selection.clear() }) {
                    Text(stringResource(R.string.select_remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmRemove = false }) { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_cancel)) } },
        )
    }
    Surface(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = selection::clear) { Icon(Icons.Rounded.Close, stringResource(R.string.select_cancel)) }
                Text(
                    pluralStringResource(R.plurals.select_count, count, count), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { selection.toggleAll(allKeys) }) {
                    Text(stringResource(if (count == allKeys.size) R.string.select_none else R.string.select_all))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                val enabled = count > 0
                fun done(n: Int, plural: Int) {
                    Toast.makeText(context, context.resources.getQuantityString(plural, n, n), Toast.LENGTH_SHORT).show()
                    selection.clear()
                }
                SelectionAction(Icons.Rounded.PlayArrow, stringResource(R.string.library_play_all), enabled) {
                    viewModel.play(selected(), 0)
                    selection.clear()
                }
                SelectionAction(Icons.AutoMirrored.Rounded.PlaylistPlay, stringResource(R.string.action_play_next), enabled) {
                    val s = selected()
                    viewModel.playNext(s)
                    done(s.size, R.plurals.collection_play_next_done)
                }
                SelectionAction(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.select_queue), enabled) {
                    val s = selected()
                    viewModel.addToQueue(s)
                    done(s.size, R.plurals.collection_queued)
                }
                SelectionAction(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.select_add_to_playlist), enabled) { addTo = selected() }
                // Several songs at once can't be undone: ask first.
                onRemove?.let { remove ->
                    SelectionAction(Icons.Rounded.PlaylistRemove, stringResource(R.string.select_remove), enabled) {
                        if (count > 1) confirmRemove = true else { remove(); selection.clear() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.38f
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

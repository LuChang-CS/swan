package com.luchangcs.swan.feature.player

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.metadata.lyrics.EditableLine
import com.luchangcs.swan.core.metadata.lyrics.LrcWriter

/** Full-screen lyrics editor: paste text, then tap along with the music to time each line. */
@Composable
fun LyricsEditorDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val position by viewModel.collectPosition()
    val context = LocalContext.current
    // The lyrics as shown, with the song's offset already applied: saving makes the offset part of the times (it is
    // reset then), instead of losing it.
    val initial = remember {
        (lyricsState as? LyricsState.Ready)?.lyrics?.let(LrcWriter::toEditable).orEmpty()
    }
    var lines by remember { mutableStateOf(initial) }
    var text by remember { mutableStateOf(LrcWriter.write(initial)) }
    var tab by remember { mutableIntStateOf(if (initial.isEmpty()) 1 else 0) }
    var cursor by remember { mutableIntStateOf(initial.indexOfFirst { it.timeMs == null }.coerceAtLeast(0)) }
    val listState = rememberLazyListState()
    LaunchedEffect(cursor) { if (lines.isNotEmpty()) listState.animateScrollToItem((cursor - 2).coerceAtLeast(0)) }
    // The song the editor was opened for: playback may move on to the next song before Save is tapped.
    val songId = remember { state.current?.id?.takeIf { it > 0 } }
    val songTitle = remember { state.current?.title.orEmpty() }
    val sameSong = state.current?.id == songId
    val userEdited = songId != null && viewModel.hasUserLyrics(songId)
    var confirmDrop by remember { mutableIntStateOf(0) }
    var confirmDiscard by remember { mutableStateOf(false) }
    // Timing a whole song is a lot of work: closing with changes asks first.
    val close = {
        val changed = if (tab == 1) text != LrcWriter.write(initial) else lines != initial
        if (changed) confirmDiscard = true else onDismiss()
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.lyrics_editor_discard_title)) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onDismiss() }) { Text(stringResource(R.string.lyrics_editor_discard)) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.lyrics_editor_keep_editing)) } },
        )
    }
    val save: (List<EditableLine>) -> Unit = { out ->
        if (songId != null) viewModel.saveLyrics(songId, LrcWriter.write(out.filter { l -> l.timeMs != null || out.all { it.timeMs == null } }))
        Toast.makeText(context, context.getString(R.string.lyrics_editor_saved), Toast.LENGTH_SHORT).show()
        onDismiss()
    }
    if (confirmDrop > 0) {
        AlertDialog(
            onDismissRequest = { confirmDrop = 0 },
            title = { Text(stringResource(R.string.lyrics_editor_unsynced_title)) },
            text = { Text(pluralStringResource(R.plurals.lyrics_editor_unsynced, confirmDrop, confirmDrop)) },
            confirmButton = {
                TextButton(onClick = { confirmDrop = 0; save(if (tab == 1) LrcWriter.fromText(text) else lines) }) { Text(stringResource(R.string.lyrics_editor_save_anyway)) }
            },
            dismissButton = { TextButton(onClick = { confirmDrop = 0 }) { Text(stringResource(R.string.lyrics_editor_keep_editing)) } },
        )
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val dialogView = LocalView.current
        val lightBars = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        LaunchedEffect(lightBars) {
            (dialogView.parent as? DialogWindowProvider)?.window?.let { w ->
                WindowCompat.getInsetsController(w, dialogView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
        }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = close) { Icon(Icons.Rounded.Close, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_close)) }
                    Text(stringResource(R.string.lyrics_editor_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (userEdited) TextButton(onClick = { viewModel.resetLyrics(songId!!); onDismiss() }) { Text(stringResource(R.string.lyrics_editor_reset)) }
                    Button(onClick = {
                        val out = if (tab == 1) LrcWriter.fromText(text) else lines
                        val unsynced = out.count { it.timeMs == null }
                        // Timed lyrics can't keep lines without a time: say so instead of dropping them silently.
                        if (unsynced > 0 && unsynced < out.size) confirmDrop = unsynced
                        else save(out)
                    }) { Text(stringResource(R.string.lyrics_editor_save)) }
                    Spacer(Modifier.width(8.dp))
                }
                SecondaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { if (tab == 1) { lines = LrcWriter.fromText(text); cursor = cursor.coerceIn(0, lines.lastIndex.coerceAtLeast(0)) }; tab = 0 }, text = { Text(stringResource(R.string.lyrics_editor_sync)) })
                    Tab(selected = tab == 1, onClick = { if (tab == 0) text = LrcWriter.write(lines); tab = 1 }, text = { Text(stringResource(R.string.lyrics_editor_text)) })
                }
                if (tab == 1) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it },
                        placeholder = { Text(stringResource(R.string.lyrics_editor_hint)) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth().weight(1f).padding(12.dp),
                    )
                    Text(stringResource(R.string.lyrics_editor_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    return@Column
                }
                if (lines.isEmpty()) {
                    Text(stringResource(R.string.lyrics_editor_empty), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    return@Column
                }
                LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(lines) { i, l ->
                        val active = i == cursor
                        // Text on the highlight uses its own "on" color: with a black-and-white cover the highlight is
                        // dark grey, and the normal text color (black) disappeared on it.
                        val onRow = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(12.dp))
                                .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                .clickable { cursor = i }.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                l.timeMs?.let { "[${LrcWriter.timestamp(it)}]" } ?: "[--:--.--]",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = when {
                                    active -> onRow.copy(alpha = if (l.timeMs == null) 0.6f else 1f)
                                    l.timeMs == null -> MaterialTheme.colorScheme.outline
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.clickable(enabled = sameSong) { val now = viewModel.positionNow(); lines = lines.toMutableList().also { it[i] = l.at(now) } },
                            )
                            Spacer(Modifier.width(12.dp))
                            // An empty line marks a break (where the line before it ends).
                            Text(
                                l.text.ifEmpty { "♪" }, style = MaterialTheme.typography.bodyLarge,
                                color = if (l.text.isEmpty()) onRow.copy(alpha = 0.5f) else onRow, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(LrcWriter.timestamp(position), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.seekTo((position - 3_000).coerceAtLeast(0)) }) { Text(stringResource(R.string.lyrics_editor_back3)) }
                        IconButton(onClick = viewModel::togglePlay) { Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_pause).takeIf { state.isPlaying } ?: stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_play)) }
                    }
                    // Stamps would take another song's times: pause stamping and say where saving goes.
                    if (sameSong) Text(stringResource(R.string.lyrics_editor_tap), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else Text(stringResource(R.string.lyrics_editor_song_changed, songTitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(onClick = { cursor = (cursor - 1).coerceAtLeast(0) }) { Text(stringResource(R.string.lyrics_editor_prev)) }
                        Button(
                            onClick = {
                                if (cursor in lines.indices) {
                                    // The player's position at the tap, not the last 5-per-second update (up to 0.2 s late).
                                    val position = viewModel.positionNow()
                                    val l = lines[cursor]
                                    // Translation lines that shared this line's old time follow it.
                                    val updated = lines.toMutableList()
                                    updated[cursor] = l.at(position)
                                    var j = cursor + 1
                                    while (j < updated.size && l.timeMs != null && updated[j].timeMs == l.timeMs) { updated[j] = updated[j].at(position); j++ }
                                    lines = updated
                                    cursor = j.coerceAtMost(lines.lastIndex)
                                }
                            },
                            enabled = sameSong,
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) { Text(stringResource(R.string.lyrics_editor_stamp), style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }
}


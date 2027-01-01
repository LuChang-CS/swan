package com.luchangcs.swan.feature.player

import androidx.compose.foundation.selection.toggleable
import com.luchangcs.swan.core.designsystem.component.sheetMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.lerp
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.RepeatOn
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.luchangcs.swan.core.designsystem.component.notify
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.text.appendInlineContent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.formatDuration
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import kotlinx.coroutines.delay
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Editable queue: drag the handle to reorder, tap to jump, swipe left to remove (with undo), long-press for more. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun QueueSheet(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
    onOpenAlbum: ((Long) -> Unit)? = null,
    onOpenArtist: ((String) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val artistCover by viewModel.artistCover.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Local copy so drags feel instant; the controller is updated when the item is dropped.
    var items by remember { mutableStateOf(state.queue) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(state.queue) { if (!dragging) items = state.queue }
    val listState = rememberLazyListState()
    var dragFrom by remember { mutableStateOf(-1) }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        items = items.toMutableList().apply { add(to.index - 1, removeAt(from.index - 1)) }
    }
    // Opens with the playing song in view below the sticky header, the one before it peeking out above.
    LaunchedEffect(Unit) { if (state.currentIndex > 1) listState.scrollToItem(state.currentIndex - 1) }

    var naming by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // The sheet covers the app's snackbar, so it has its own.
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun offerUndo(message: String, undo: com.luchangcs.swan.core.playback.QueueUndo) =
        snackbar.notify(scope, message, context.getString(R.string.player_undo)) { undo.undo() }
    if (naming) {
        com.luchangcs.swan.core.designsystem.component.NameDialog(
            stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_new_playlist), "",
            stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_create),
            onConfirm = { name ->
                naming = false
                viewModel.saveQueueAsPlaylist(name) { n ->
                    android.widget.Toast.makeText(context, context.getString(com.luchangcs.swan.core.designsystem.R.string.ds_added_to, n, name), android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { naming = false },
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
      Box(Modifier.sheetMaxHeight().fillMaxWidth()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            // Sticky so the title and actions stay reachable when the list opens scrolled to the current song.
            stickyHeader(key = "header") {
                Row(
                    Modifier.fillMaxWidth().background(androidx.compose.material3.BottomSheetDefaults.ContainerColor).padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.player_queue), style = MaterialTheme.typography.titleLarge)
                        Text(
                            pluralStringResource(R.plurals.player_queue_count, items.size, items.size, formatDuration(items.sumOf { it.song?.durationMs ?: 0 })),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // The hint shows the very handle icon the rows use (a text "≡" didn't match it).
                        val hint = stringResource(R.string.player_queue_hint)
                        val hintColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        Text(
                            androidx.compose.ui.text.buildAnnotatedString {
                                append(hint.substringBefore("%1\$s"))
                                if ("%1\$s" in hint) appendInlineContent("handle", "≡")
                                append(hint.substringAfter("%1\$s", ""))
                            },
                            style = MaterialTheme.typography.bodySmall, color = hintColor,
                            inlineContent = mapOf(
                                "handle" to androidx.compose.foundation.text.InlineTextContent(
                                    androidx.compose.ui.text.Placeholder(1.2.em, 1.2.em, androidx.compose.ui.text.PlaceholderVerticalAlign.Center),
                                ) { Icon(Icons.Rounded.DragHandle, null, tint = hintColor) },
                            ),
                        )
                    }
                    TextButton(onClick = { naming = true }, enabled = items.any { (it.song?.id ?: 0) > 0 }) { Text(stringResource(R.string.player_queue_save)) }
                    TextButton(
                        onClick = { viewModel.clearUpcoming { undo -> offerUndo(context.getString(R.string.player_queue_cleared), undo) } },
                        enabled = items.size > 1,
                    ) { Text(stringResource(R.string.player_queue_clear)) }
                }
            }
            items(items, key = { "${it.songId}-${it.index}" }) { entry ->
                val index = items.indexOf(entry)
                ReorderableItem(reorderState, key = "${entry.songId}-${entry.index}") { isDragging ->
                    val current = entry.index == state.currentIndex
                    val song = entry.song
                    fun remove() {
                        items = items - entry
                        viewModel.removeQueueItem(entry.index) { undo ->
                            offerUndo(context.getString(R.string.player_queue_removed, song?.title.orEmpty()), undo)
                        }
                    }
                    // Swipe left to remove (not the song playing); long-press for more; the handle on the left reorders.
                    // Not saveable: "Undo" brings the entry back under the same key, and a restored "dismissed" state
                    // would remove it again at once.
                    val swipe = remember {
                        androidx.compose.material3.SwipeToDismissBoxState(
                            androidx.compose.material3.SwipeToDismissBoxValue.Settled,
                            positionalThreshold = { it * 0.4f },
                        )
                    }
                    LaunchedEffect(swipe.currentValue) {
                        if (swipe.currentValue == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) remove()
                    }
                    var menu by remember { mutableStateOf(false) }
                    androidx.compose.material3.SwipeToDismissBox(
                        state = swipe,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = !current && !isDragging,
                        backgroundContent = {
                            Box(
                                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Icon(Icons.Rounded.Delete, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_remove), tint = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        },
                    ) {
                    Box {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                when {
                                    isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    current -> lerp(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.primary, 0.1f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                            )
                            .combinedClickable(onClick = { viewModel.skipTo(entry.index) }, onLongClick = { menu = true })
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle, stringResource(R.string.player_queue_drag),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.draggableHandle(
                                onDragStarted = { dragging = true; dragFrom = index },
                                onDragStopped = {
                                    dragging = false
                                    val to = items.indexOfFirst { it == entry }
                                    if (dragFrom >= 0 && to >= 0 && dragFrom != to) viewModel.moveQueueItem(dragFrom, to)
                                    dragFrom = -1
                                },
                            ).padding(8.dp),
                        )
                        CoverImage(song?.artwork, song?.album ?: song?.title.orEmpty(), RoundedCornerShape(10.dp), Modifier.size(44.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                song?.title.orEmpty(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(song?.artist.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (current) {
                            com.luchangcs.swan.core.designsystem.component.PlayingBars(state.isPlaying, MaterialTheme.colorScheme.primary, Modifier.padding(horizontal = 14.dp).size(20.dp))
                        } else if (song != null) {
                            Text(
                                formatDuration(song.durationMs), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                    com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu(expanded = menu, onDismissRequest = { menu = false }, offset = androidx.compose.ui.unit.DpOffset(56.dp, 0.dp)) {
                        val currentIndex = state.currentIndex
                        if (!current && entry.index != currentIndex + 1) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(R.string.player_queue_play_next)) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
                                onClick = {
                                    menu = false
                                    viewModel.moveQueueItem(entry.index, if (entry.index > currentIndex) currentIndex + 1 else currentIndex)
                                },
                            )
                        }
                        if (!current && entry.index != items.lastIndex) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(R.string.player_queue_to_end)) },
                                leadingIcon = { Icon(Icons.Rounded.VerticalAlignBottom, null) },
                                onClick = {
                                    menu = false
                                    viewModel.moveQueueItem(entry.index, items.lastIndex)
                                },
                            )
                        }
                        val albumId = song?.albumId
                        if (albumId != null && onOpenAlbum != null) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(R.string.player_go_album)) },
                                leadingIcon = { Icon(Icons.Rounded.Album, null) },
                                onClick = { menu = false; onOpenAlbum(albumId) },
                            )
                        }
                        val artists = song?.artist.orEmpty().split(" / ").map { it.trim() }.filter { it.isNotEmpty() }
                        if (onOpenArtist != null) artists.forEach { name ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(if (artists.size > 1) name else stringResource(R.string.player_go_artist), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { if (artists.size > 1) ArtistAvatar(artistCover(name), name) else Icon(Icons.Rounded.Person, null) },
                                onClick = { menu = false; onOpenArtist(name) },
                            )
                        }
                        if (!current) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(stringResource(R.string.player_queue_remove)) },
                                leadingIcon = { Icon(Icons.Rounded.RemoveCircleOutline, null) },
                                onClick = { menu = false; remove() },
                            )
                        }
                    }
                    }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
        androidx.compose.material3.SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
      }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val timer by viewModel.sleepTimer.collectAsStateWithLifecycle()
    var finishSong by remember { mutableStateOf(timer?.finishCurrentSong ?: false) }
    val remaining by produceState(0L, timer) {
        while (true) {
            value = ((timer?.endsAt ?: 0L) - System.currentTimeMillis()).coerceAtLeast(0)
            delay(1000)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text(stringResource(R.string.player_sleep_timer), style = MaterialTheme.typography.titleLarge)
            if (timer != null) {
                Text(stringResource(R.string.player_sleep_remaining, formatDuration(remaining)), color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 20, 30, 45, 60, 90, 120).forEach { m ->
                    FilterChip(selected = false, onClick = { viewModel.setSleepTimer(m, finishSong); onDismiss() }, label = { Text(stringResource(R.string.player_sleep_minutes, m)) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.player_sleep_finish_song), modifier = Modifier.weight(1f))
                Switch(checked = finishSong, onCheckedChange = { finishSong = it })
            }
            if (timer != null) {
                OutlinedButton(onClick = { viewModel.setSleepTimer(null, false); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.player_sleep_off))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var speed by remember { mutableFloatStateOf(state.speed) }
    var pitch by remember { mutableFloatStateOf(state.pitch) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text(stringResource(R.string.player_speed), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.player_speed_value, speed))
            Slider(value = speed, onValueChange = { speed = it }, valueRange = 0.5f..2f, steps = 29, onValueChangeFinished = { viewModel.setPlaybackParameters(speed, pitch) })
            Text(stringResource(R.string.player_pitch_value, pitch))
            Slider(value = pitch, onValueChange = { pitch = it }, valueRange = 0.5f..2f, steps = 29, onValueChangeFinished = { viewModel.setPlaybackParameters(speed, pitch) })
            OutlinedButton(onClick = { speed = 1f; pitch = 1f; viewModel.setPlaybackParameters(1f, 1f) }) { Text(stringResource(R.string.player_reset)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsOffsetSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val offset = (lyrics as? LyricsState.Ready)?.offsetMs ?: 0L
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // The offset is added to every line's time: negative shows the lyrics earlier, positive later.
            val seconds = "%.1f".format(kotlin.math.abs(offset) / 1000f)
            Text(
                when {
                    offset < 0 -> stringResource(R.string.player_lyrics_offset_earlier, seconds)
                    offset > 0 -> stringResource(R.string.player_lyrics_offset_later, seconds)
                    else -> stringResource(R.string.player_lyrics_offset_none)
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { viewModel.adjustLyricsOffset(-500) }) { Text(stringResource(R.string.player_lyrics_earlier) + " 0.5s") }
                OutlinedButton(onClick = { viewModel.adjustLyricsOffset(null) }) { Text(stringResource(R.string.player_lyrics_reset)) }
                OutlinedButton(onClick = { viewModel.adjustLyricsOffset(500) }) { Text(stringResource(R.string.player_lyrics_later) + " 0.5s") }
            }
        }
    }
}

/** Quick look settings from Now Playing: layout, background, visualizer, progress bar style (with live previews) and lyrics size. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit, onCustomize: () -> Unit = {}) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val waveform = remember { com.luchangcs.swan.core.designsystem.component.pseudoWaveform(7) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = onCustomize, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Text(stringResource(R.string.np_customize_open))
            }
            Text(stringResource(R.string.player_style), style = MaterialTheme.typography.titleMedium)
            ChipRow(com.luchangcs.swan.core.data.settings.NowPlayingStyle.entries, ui.nowPlayingStyle, { styleLabel(it) }) { viewModel.setNowPlayingStyle(it) }
            if (ui.nowPlayingStyle == com.luchangcs.swan.core.data.settings.NowPlayingStyle.VINYL) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .toggleable(ui.vinylHole, role = androidx.compose.ui.semantics.Role.Switch) { v -> viewModel.updateUi { it.copy(vinylHole = v) } }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.player_vinyl_hole), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = ui.vinylHole, onCheckedChange = null)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (ui.nowPlayingStyle == com.luchangcs.swan.core.data.settings.NowPlayingStyle.FULLBLEED) {
                // The full cover has no backdrop: what shows under it is the page it runs into.
                Text(stringResource(R.string.player_full_cover_page), style = MaterialTheme.typography.titleMedium)
                ChipRow(com.luchangcs.swan.core.data.settings.FullCoverPage.entries, ui.fullCoverPage, { fullCoverPageLabel(it) }) { v -> viewModel.updateUi { it.copy(fullCoverPage = v) } }
            } else {
                Text(stringResource(R.string.player_background), style = MaterialTheme.typography.titleMedium)
                ChipRow(com.luchangcs.swan.core.data.settings.NpBackground.entries, ui.npBackground, { backgroundLabel(it) }) { v -> viewModel.updateUi { it.copy(npBackground = v) } }
                if (ui.npBackground == com.luchangcs.swan.core.data.settings.NpBackground.BLUR) BlurSlider(ui.npBlurDp) { v -> viewModel.updateUi { it.copy(npBlurDp = v) } }
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.player_visualizer_style), style = MaterialTheme.typography.titleMedium)
            ChipRow(
                com.luchangcs.swan.core.data.settings.VisualizerStyle.entries.filter { it != com.luchangcs.swan.core.data.settings.VisualizerStyle.NEBULA || com.luchangcs.swan.core.designsystem.component.shadersSupported },
                ui.visualizerStyle, { visualizerLabel(it) },
            ) { v -> viewModel.updateUi { it.copy(visualizerStyle = v, nowPlayingStyle = com.luchangcs.swan.core.data.settings.NowPlayingStyle.VISUALIZER) } }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.player_seek_style), style = MaterialTheme.typography.titleMedium)
            com.luchangcs.swan.core.data.settings.SeekBarStyle.entries.forEach { st ->
                val selected = ui.seekBarStyle == st
                Column(
                    Modifier.padding(vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { viewModel.updateUi { it.copy(seekBarStyle = st) } }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(seekStyleLabel(st), style = MaterialTheme.typography.labelLarge, color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
                    com.luchangcs.swan.core.designsystem.component.StyledSeekBar(
                        style = com.luchangcs.swan.core.designsystem.component.SeekStyle.valueOf(st.name),
                        progress = 0.42f, onSeek = {}, playing = state.isPlaying, amplitudes = waveform, height = 32.dp, interactive = false,
                        playedColor = MaterialTheme.colorScheme.primary, remainingColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.player_lyrics_size), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.luchangcs.swan.core.data.settings.LyricsSize.entries.forEach { size ->
                    androidx.compose.material3.FilterChip(
                        selected = ui.lyricsSize == size,
                        onClick = { viewModel.updateUi { it.copy(lyricsSize = size) } },
                        label = {
                            Text(
                                stringResource(
                                    when (size) {
                                        com.luchangcs.swan.core.data.settings.LyricsSize.SMALL -> R.string.player_lyrics_small
                                        com.luchangcs.swan.core.data.settings.LyricsSize.MEDIUM -> R.string.player_lyrics_medium
                                        com.luchangcs.swan.core.data.settings.LyricsSize.LARGE -> R.string.player_lyrics_large
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            Text(stringResource(R.string.player_title_align), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.luchangcs.swan.core.data.settings.TitleAlign.entries.forEach { align ->
                    androidx.compose.material3.FilterChip(
                        selected = ui.titleAlign == align,
                        onClick = { viewModel.updateUi { it.copy(titleAlign = align) } },
                        label = {
                            Text(
                                stringResource(
                                    when (align) {
                                        com.luchangcs.swan.core.data.settings.TitleAlign.START -> R.string.player_lyrics_align_start
                                        com.luchangcs.swan.core.data.settings.TitleAlign.CENTER -> R.string.player_lyrics_align_center
                                        com.luchangcs.swan.core.data.settings.TitleAlign.END -> R.string.player_lyrics_align_end
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            Text(stringResource(R.string.player_lyrics_align), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.luchangcs.swan.core.data.settings.LyricsAlign.entries.forEach { align ->
                    androidx.compose.material3.FilterChip(
                        selected = ui.lyricsAlign == align,
                        onClick = { viewModel.updateUi { it.copy(lyricsAlign = align) } },
                        label = {
                            Text(
                                stringResource(
                                    when (align) {
                                        com.luchangcs.swan.core.data.settings.LyricsAlign.START -> R.string.player_lyrics_align_start
                                        com.luchangcs.swan.core.data.settings.LyricsAlign.CENTER -> R.string.player_lyrics_align_center
                                        com.luchangcs.swan.core.data.settings.LyricsAlign.END -> R.string.player_lyrics_align_end
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun styleLabel(st: com.luchangcs.swan.core.data.settings.NowPlayingStyle) = stringResource(
    when (st) {
        com.luchangcs.swan.core.data.settings.NowPlayingStyle.CARD -> R.string.player_style_card
        com.luchangcs.swan.core.data.settings.NowPlayingStyle.VINYL -> R.string.player_style_vinyl
        com.luchangcs.swan.core.data.settings.NowPlayingStyle.FULLBLEED -> R.string.player_style_fullbleed
        com.luchangcs.swan.core.data.settings.NowPlayingStyle.VISUALIZER -> R.string.player_style_visualizer
        com.luchangcs.swan.core.data.settings.NowPlayingStyle.LYRICS -> R.string.player_style_lyrics
    },
)

@Composable
fun seekStyleLabel(st: com.luchangcs.swan.core.data.settings.SeekBarStyle) = stringResource(
    when (st) {
        com.luchangcs.swan.core.data.settings.SeekBarStyle.WAVEFORM -> R.string.seek_waveform
        com.luchangcs.swan.core.data.settings.SeekBarStyle.CLASSIC -> R.string.seek_classic
        com.luchangcs.swan.core.data.settings.SeekBarStyle.SQUIGGLE -> R.string.seek_squiggle
        com.luchangcs.swan.core.data.settings.SeekBarStyle.PILL -> R.string.seek_pill
        com.luchangcs.swan.core.data.settings.SeekBarStyle.DOTS -> R.string.seek_dots
        com.luchangcs.swan.core.data.settings.SeekBarStyle.GLOW -> R.string.seek_glow
    },
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: @Composable (T) -> String, onPick: (T) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            androidx.compose.material3.FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(label(o)) })
        }
    }
}

@Composable
private fun fullCoverPageLabel(p: com.luchangcs.swan.core.data.settings.FullCoverPage) = stringResource(
    when (p) {
        com.luchangcs.swan.core.data.settings.FullCoverPage.COVER -> R.string.player_full_cover_page_cover
        com.luchangcs.swan.core.data.settings.FullCoverPage.THEME -> R.string.player_full_cover_page_theme
        com.luchangcs.swan.core.data.settings.FullCoverPage.DARK -> R.string.player_full_cover_page_dark
    },
)

@Composable
fun backgroundLabel(b: com.luchangcs.swan.core.data.settings.NpBackground) = stringResource(
    when (b) {
        com.luchangcs.swan.core.data.settings.NpBackground.FLOW -> R.string.bg_flow
        com.luchangcs.swan.core.data.settings.NpBackground.BLUR -> R.string.bg_blur
        com.luchangcs.swan.core.data.settings.NpBackground.SOLID -> R.string.bg_solid
    },
)

@Composable
fun visualizerLabel(v: com.luchangcs.swan.core.data.settings.VisualizerStyle) = stringResource(
    when (v) {
        com.luchangcs.swan.core.data.settings.VisualizerStyle.RING -> R.string.vis_ring
        com.luchangcs.swan.core.data.settings.VisualizerStyle.BARS -> R.string.vis_bars
        com.luchangcs.swan.core.data.settings.VisualizerStyle.SCOPE -> R.string.vis_scope
        com.luchangcs.swan.core.data.settings.VisualizerStyle.PARTICLES -> R.string.vis_particles
        com.luchangcs.swan.core.data.settings.VisualizerStyle.NEBULA -> R.string.vis_nebula
        com.luchangcs.swan.core.data.settings.VisualizerStyle.DOTS -> R.string.vis_dots
        com.luchangcs.swan.core.data.settings.VisualizerStyle.RIPPLE -> R.string.vis_ripple
        com.luchangcs.swan.core.data.settings.VisualizerStyle.AURORA -> R.string.vis_aurora
        com.luchangcs.swan.core.data.settings.VisualizerStyle.BLOOM -> R.string.vis_bloom
        com.luchangcs.swan.core.data.settings.VisualizerStyle.FLAMES -> R.string.vis_flames
        com.luchangcs.swan.core.data.settings.VisualizerStyle.MIST -> R.string.vis_mist
        com.luchangcs.swan.core.data.settings.VisualizerStyle.KALEIDO -> R.string.vis_kaleido
    },
)


/** What Now Playing shows: opened by long-pressing an element there (or from the look sheet). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NpCustomizeSheet(viewModel: PlayerViewModel, onDismiss: () -> Unit, onEditLayout: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.np_customize_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.np_customize_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
            androidx.compose.material3.FilledTonalButton(onClick = onEditLayout, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.DragHandle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.np_edit_layout))
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).clickable { viewModel.updateUi { it.copy(npShowQuality = !it.npShowQuality) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.np_show_quality), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = ui.npShowQuality, onCheckedChange = { v -> viewModel.updateUi { it.copy(npShowQuality = v) } })
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { viewModel.updateUi { it.copy(npLyricLine = !it.npLyricLine) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.np_lyric_line), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = ui.npLyricLine, onCheckedChange = { v -> viewModel.updateUi { it.copy(npLyricLine = v) } })
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { viewModel.updateUi { it.copy(npPlayButtonFilled = !it.npPlayButtonFilled) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.np_play_filled), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = ui.npPlayButtonFilled, onCheckedChange = { v -> viewModel.updateUi { it.copy(npPlayButtonFilled = v) } })
            }
            if (ui.npLayout != com.luchangcs.swan.core.data.settings.NpLayout() || !ui.npShowQuality || !ui.npLyricLine || ui.npPlayButtonFilled) {
                androidx.compose.material3.TextButton(
                    onClick = { viewModel.updateUi { it.copy(npLayout = com.luchangcs.swan.core.data.settings.NpLayout(), npShowQuality = true, npLyricLine = true, npPlayButtonFilled = false) } },
                    modifier = Modifier.padding(top = 4.dp),
                ) { Text(stringResource(R.string.np_customize_reset)) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Picks the button for one Now Playing slot; a button shown elsewhere trades places with this slot's. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NpSlotPicker(viewModel: PlayerViewModel, slot: com.luchangcs.swan.core.data.settings.NpLayout.Slot, onDismiss: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val layout = ui.npLayout
    val current = layout[slot]
    fun pick(b: com.luchangcs.swan.core.data.settings.NpButton?) {
        viewModel.updateUi { it.copy(npLayout = it.npLayout.assign(slot, b)) }
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).navigationBarsPadding()) {
            Text(
                stringResource(R.string.np_slot_pick, npSlotName(slot, layout)), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Text(
                stringResource(R.string.np_slot_pick_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            if (current != null) {
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.np_slot_none)) },
                    leadingContent = { Icon(Icons.Rounded.Close, null) },
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.clickable { pick(null) },
                )
            }
            // Buttons not shown anywhere yet come first.
            com.luchangcs.swan.core.data.settings.NpButton.entries
                // Empty spots only make sense in the bottom row.
                .filter { it != com.luchangcs.swan.core.data.settings.NpButton.SPACE || slot is com.luchangcs.swan.core.data.settings.NpLayout.Slot.Bottom }
                .sortedBy { layout.slotOf(it) != null }.forEach { b ->
                val where = layout.slotOf(b)?.takeIf { it != slot }
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(npButtonName(b)) },
                    supportingContent = where?.let { w ->
                        { Text(stringResource(if (current == null) R.string.np_slot_now_in_move else R.string.np_slot_now_in, npSlotName(w, layout))) }
                    },
                    leadingContent = { Icon(npButtonIcon(b), null) },
                    trailingContent = if (b == current) ({ Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary) }) else null,
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    modifier = Modifier.clickable { pick(b) },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun npSlotName(slot: com.luchangcs.swan.core.data.settings.NpLayout.Slot, layout: com.luchangcs.swan.core.data.settings.NpLayout): String = when (slot) {
    com.luchangcs.swan.core.data.settings.NpLayout.Slot.Title -> stringResource(R.string.np_slot_title)
    com.luchangcs.swan.core.data.settings.NpLayout.Slot.Left -> stringResource(R.string.np_slot_left)
    com.luchangcs.swan.core.data.settings.NpLayout.Slot.Right -> stringResource(R.string.np_slot_right)
    is com.luchangcs.swan.core.data.settings.NpLayout.Slot.Bottom ->
        if (slot.index < layout.bottom.size) stringResource(R.string.np_slot_bottom, slot.index + 1) else stringResource(R.string.np_slot_bottom_new)
}

private fun npButtonIcon(b: com.luchangcs.swan.core.data.settings.NpButton): androidx.compose.ui.graphics.vector.ImageVector = when (b) {
    com.luchangcs.swan.core.data.settings.NpButton.LYRICS -> com.luchangcs.swan.core.designsystem.component.SwanIcons.Lyrics
    com.luchangcs.swan.core.data.settings.NpButton.DEVICE -> Icons.Rounded.Speaker
    com.luchangcs.swan.core.data.settings.NpButton.SLEEP -> Icons.Rounded.Timer
    com.luchangcs.swan.core.data.settings.NpButton.QUEUE -> Icons.AutoMirrored.Rounded.QueueMusic
    com.luchangcs.swan.core.data.settings.NpButton.SPEED -> Icons.Rounded.Speed
    com.luchangcs.swan.core.data.settings.NpButton.EQUALIZER -> Icons.Rounded.Equalizer
    com.luchangcs.swan.core.data.settings.NpButton.SHARE -> Icons.Rounded.Share
    com.luchangcs.swan.core.data.settings.NpButton.AB_REPEAT -> Icons.Rounded.RepeatOn
    com.luchangcs.swan.core.data.settings.NpButton.ADD_TO_PLAYLIST -> Icons.AutoMirrored.Rounded.PlaylistAdd
    com.luchangcs.swan.core.data.settings.NpButton.INFO -> Icons.Rounded.Info
    com.luchangcs.swan.core.data.settings.NpButton.FAVORITE -> Icons.Rounded.Favorite
    com.luchangcs.swan.core.data.settings.NpButton.SHUFFLE -> Icons.Rounded.Shuffle
    com.luchangcs.swan.core.data.settings.NpButton.REPEAT -> Icons.Rounded.Repeat
    com.luchangcs.swan.core.data.settings.NpButton.LOOK -> Icons.Rounded.Palette
    com.luchangcs.swan.core.data.settings.NpButton.SETTINGS -> Icons.Rounded.Settings
    com.luchangcs.swan.core.data.settings.NpButton.DESKTOP_LYRICS -> Icons.Rounded.Subtitles
    com.luchangcs.swan.core.data.settings.NpButton.SPACE -> Icons.Rounded.SpaceBar
}

@Composable
private fun npButtonName(b: com.luchangcs.swan.core.data.settings.NpButton): String = when (b) {
    com.luchangcs.swan.core.data.settings.NpButton.LYRICS -> stringResource(R.string.player_lyrics)
    com.luchangcs.swan.core.data.settings.NpButton.DEVICE -> stringResource(R.string.np_btn_output)
    com.luchangcs.swan.core.data.settings.NpButton.SLEEP -> stringResource(R.string.player_sleep_timer)
    com.luchangcs.swan.core.data.settings.NpButton.QUEUE -> stringResource(R.string.player_queue)
    com.luchangcs.swan.core.data.settings.NpButton.SPEED -> stringResource(R.string.player_speed)
    com.luchangcs.swan.core.data.settings.NpButton.EQUALIZER -> stringResource(R.string.player_audio_effects)
    com.luchangcs.swan.core.data.settings.NpButton.SHARE -> stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_share)
    com.luchangcs.swan.core.data.settings.NpButton.AB_REPEAT -> stringResource(R.string.np_btn_ab)
    com.luchangcs.swan.core.data.settings.NpButton.ADD_TO_PLAYLIST -> stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_add_to_playlist)
    com.luchangcs.swan.core.data.settings.NpButton.INFO -> stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_song_info)
    com.luchangcs.swan.core.data.settings.NpButton.FAVORITE -> stringResource(R.string.player_favorite)
    com.luchangcs.swan.core.data.settings.NpButton.SHUFFLE -> stringResource(R.string.player_shuffle)
    com.luchangcs.swan.core.data.settings.NpButton.REPEAT -> stringResource(R.string.player_repeat)
    com.luchangcs.swan.core.data.settings.NpButton.LOOK -> stringResource(R.string.player_look)
    com.luchangcs.swan.core.data.settings.NpButton.SETTINGS -> stringResource(R.string.np_btn_settings)
    com.luchangcs.swan.core.data.settings.NpButton.DESKTOP_LYRICS -> stringResource(R.string.player_desktop_lyrics)
    com.luchangcs.swan.core.data.settings.NpButton.SPACE -> stringResource(R.string.np_btn_space)
}

/** The audio info line of Now Playing, with the chosen details (empty when none applies). */
internal fun qualityText(song: com.luchangcs.swan.core.model.Song, fields: Set<com.luchangcs.swan.core.data.settings.QualityField>, output: String?): String {
    return listOfNotNull(
        song.format.takeIf { com.luchangcs.swan.core.data.settings.QualityField.FORMAT in fields && it.isNotBlank() },
        song.bitDepth?.takeIf { com.luchangcs.swan.core.data.settings.QualityField.BIT_DEPTH in fields }?.let { "$it bit" },
        song.sampleRate?.takeIf { com.luchangcs.swan.core.data.settings.QualityField.SAMPLE_RATE in fields }?.let { if (it % 1000 == 0) "${it / 1000} kHz" else "%.1f kHz".format(it / 1000f) },
        song.bitrate?.takeIf { com.luchangcs.swan.core.data.settings.QualityField.BITRATE in fields && it > 0 }?.let { "$it kbps" },
        output?.takeIf { com.luchangcs.swan.core.data.settings.QualityField.OUTPUT in fields },
    ).joinToString(" · ")
}

/** What the audio info line shows (long-press it on Now Playing). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QualitySheet(viewModel: PlayerViewModel, song: com.luchangcs.swan.core.model.Song, onDismiss: () -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val output = rememberOutputDevice(viewModel).name
    val fields = listOf(
        com.luchangcs.swan.core.data.settings.QualityField.FORMAT to R.string.np_quality_format,
        com.luchangcs.swan.core.data.settings.QualityField.BIT_DEPTH to R.string.np_quality_bit_depth,
        com.luchangcs.swan.core.data.settings.QualityField.SAMPLE_RATE to R.string.np_quality_sample_rate,
        com.luchangcs.swan.core.data.settings.QualityField.BITRATE to R.string.np_quality_bitrate,
        com.luchangcs.swan.core.data.settings.QualityField.OUTPUT to R.string.np_quality_output,
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.sheetMaxHeight().fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.np_quality_title), style = MaterialTheme.typography.titleLarge)
            Text(
                qualityText(song, ui.npQualityFields, output).ifEmpty { "—" }.takeIf { ui.npShowQuality } ?: stringResource(R.string.np_quality_hidden),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { viewModel.updateUi { it.copy(npShowQuality = !it.npShowQuality) } }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.np_show_quality), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = ui.npShowQuality, onCheckedChange = { v -> viewModel.updateUi { it.copy(npShowQuality = v) } })
            }
            fields.forEach { (field, label) ->
                val on = field in ui.npQualityFields
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = ui.npShowQuality) { viewModel.updateUi { it.copy(npQualityFields = if (on) it.npQualityFields - field else it.npQualityFields + field) } }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = on, onCheckedChange = null, enabled = ui.npShowQuality, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** How strongly the blurred-cover backdrop is blurred (applied when the finger lifts). */
@Composable
private fun BlurSlider(value: Int, onChange: (Int) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.player_blur), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 12.dp))
        androidx.compose.material3.Slider(
            value = v, onValueChange = { v = (it / 10).roundToInt() * 10f }, onValueChangeFinished = { onChange(v.toInt()) },
            valueRange = 0f..160f, modifier = Modifier.weight(1f),
        )
        Text("${v.toInt()}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp).width(32.dp))
    }
}

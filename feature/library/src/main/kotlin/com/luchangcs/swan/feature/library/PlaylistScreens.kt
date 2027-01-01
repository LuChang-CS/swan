package com.luchangcs.swan.feature.library

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.history.RecentPlaysRepository
import com.luchangcs.swan.core.data.playlist.PlaylistDetails
import com.luchangcs.swan.core.data.playlist.PlaylistRepository
import com.luchangcs.swan.core.data.playlist.SmartRules
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.LyricsRepository
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.designsystem.component.AppOverflowMenu
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.EmptyState
import com.luchangcs.swan.core.designsystem.component.LocalSnackbarHost
import com.luchangcs.swan.core.designsystem.component.NameDialog
import com.luchangcs.swan.core.designsystem.component.SimpleRow
import com.luchangcs.swan.core.designsystem.component.SongRow
import com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu
import com.luchangcs.swan.core.designsystem.component.TabTitle
import com.luchangcs.swan.core.designsystem.component.collapsing
import com.luchangcs.swan.core.designsystem.component.formatDuration
import com.luchangcs.swan.core.designsystem.component.isShortScreen
import com.luchangcs.swan.core.designsystem.component.notify
import com.luchangcs.swan.core.designsystem.component.rememberCollapsingHeaderState
import com.luchangcs.swan.core.designsystem.component.rememberUndoNotice
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.model.PlayContext
import com.luchangcs.swan.core.model.PlaylistSong
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import com.luchangcs.swan.core.designsystem.R as DsR

// ---------------------------------------------------------------- list tab

/** The Playlists tab of the bottom navigation. */
@Composable
fun PlaylistsScreen(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues) {
    ProvideCollectionMenu(viewModel, nav) {
        // Same title as the other tabs, folding away while the list scrolls.
        val header = rememberCollapsingHeaderState()
        // On a landscape phone the title is a single slim row that stays, keeping its buttons in reach.
        val short = isShortScreen()
        Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
            TabTitle(
                stringResource(R.string.library_tab_playlists),
                if (short) Modifier else Modifier.collapsing(header),
            ) {
                IconButton(onClick = nav.openSearch) { Icon(Icons.Rounded.Search, stringResource(DsR.string.ds_search)) }
                AppOverflowMenu(
                    onRescan = { viewModel.scan() }, onAudioEffects = nav.openAudioEffects, onSettings = nav.openSettings, onHelp = nav.openHelp,
                )
            }
            Box(Modifier.weight(1f).then(if (short) Modifier else Modifier.nestedScroll(header.connection))) { PlaylistsPage(viewModel, nav, contentPadding) }
        }
    }
}

@Composable
internal fun PlaylistsPage(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var creating by rememberSaveable { mutableStateOf(false) }
    var creatingSmart by rememberSaveable { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        // A playlist is text: anything over a few MB is the wrong file.
        val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { readAtMost(it, MAX_M3U_BYTES + 1) } }.getOrNull()
        if (bytes == null || bytes.size > MAX_M3U_BYTES) {
            Toast.makeText(context, R.string.playlist_import_failed, Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val name = displayName(context, uri)?.substringBeforeLast('.') ?: context.getString(R.string.playlist_new)
        viewModel.importM3u(name, bytes, documentDirectory(uri)) { r ->
            val msg = if (r.missing.isEmpty()) context.resources.getQuantityString(R.plurals.playlist_imported, r.matched, r.matched)
            else context.getString(R.string.playlist_imported_missing, r.matched, r.missing.size)
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            nav.openPlaylist(r.playlistId)
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
        item(key = "actions") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(onClick = { creating = true }, label = { Text(stringResource(R.string.playlist_new)) }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(AssistChipDefaults.IconSize)) })
                AssistChip(onClick = { creatingSmart = true }, label = { Text(stringResource(R.string.playlist_new_smart)) }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(AssistChipDefaults.IconSize)) })
                AssistChip(
                    onClick = { importLauncher.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "application/octet-stream", "text/plain")) },
                    label = { Text(stringResource(R.string.playlist_import)) },
                    leadingIcon = { Icon(Icons.Rounded.FileOpen, null, Modifier.size(AssistChipDefaults.IconSize)) },
                )
            }
        }
        item(key = "auto_title") { SectionTitle(stringResource(R.string.playlists_auto)) }
        val auto = listOf(
            AutoList("favorites", R.string.auto_favorites, R.string.auto_favorites_desc, Icons.Rounded.Favorite),
            AutoList("added", R.string.auto_recently_added, R.string.auto_recently_added_desc, Icons.Rounded.LibraryAdd),
            AutoList("most", R.string.auto_most_played, R.string.auto_most_played_desc, Icons.AutoMirrored.Rounded.TrendingUp),
            AutoList("recent", R.string.auto_recently_played, R.string.auto_recently_played_desc, Icons.Rounded.History),
            AutoList("never", R.string.auto_never_played, R.string.auto_never_played_desc, Icons.Rounded.VisibilityOff),
        )
        // One compact row of tiles, so the user's own playlists start right below instead of a screen further down.
        item(key = "auto") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                auto.forEach { a -> AutoTile(a, Modifier.weight(1f)) { nav.openCollection(a.kind) } }
            }
        }
        item(key = "mine_title") { SectionTitle(stringResource(R.string.playlists_mine) + if (playlists.isNotEmpty()) " · ${playlists.size}" else "") }
        if (playlists.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.playlists_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        items(playlists, key = { it.id }) { p ->
            val subtitle = buildString {
                if (p.smart) append(stringResource(R.string.playlist_smart_label)).append(" · ")
                append(pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, p.songCount, p.songCount))
                if (p.durationMs > 0) append(" · ").append(formatDuration(p.durationMs))
            }
            SimpleRow(
                p.name, subtitle, onClick = { nav.openPlaylist(p.id) }, cover = p.cover,
                icon = if (p.smart) Icons.Rounded.AutoAwesome else Icons.AutoMirrored.Rounded.QueueMusic,
                onLongClick = collectionLongPress { p.target() },
            )
        }
    }

    if (creating) {
        NameDialog(stringResource(R.string.playlist_new), "", stringResource(DsR.string.ds_create), onConfirm = { name ->
            creating = false
            viewModel.createPlaylist(name) { nav.openPlaylist(it) }
        }, onDismiss = { creating = false })
    }
    if (creatingSmart) {
        SmartPlaylistEditor(
            initialName = "",
            initial = null,
            preview = viewModel::previewRules,
            onSave = { name, rules ->
                creatingSmart = false
                viewModel.createSmartPlaylist(name, rules) { nav.openPlaylist(it) }
            },
            onDismiss = { creatingSmart = false },
        )
    }
}

private data class AutoList(val kind: String, val title: Int, val subtitle: Int, val icon: ImageVector)

/** Same look as the home screen shortcuts: a tonal block with the icon, the name underneath. */
@Composable
private fun AutoTile(a: AutoList, modifier: Modifier, onClick: () -> Unit) {
    val metrics = LocalSwanMetrics.current
    val shape = RoundedCornerShape(metrics.cardRadius * 0.7f)
    val expressive = metrics.style == SwanStyle.EXPRESSIVE
    val container = when (metrics.style) {
        SwanStyle.EXPRESSIVE -> MaterialTheme.colorScheme.secondaryContainer
        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainer
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    }
    val description = stringResource(a.subtitle)
    Column(
        modifier.clip(shape).clickable(onClick = onClick).semantics { contentDescription = description }.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(52.dp).clip(shape).background(container), contentAlignment = Alignment.Center) {
            Icon(a.icon, null, tint = if (expressive) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary)
        }
        Text(
            stringResource(a.title), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
}

// ---------------------------------------------------------------- detail

@HiltViewModel
class PlaylistViewModel @Inject constructor(
    library: LibraryRepository,
    player: PlayerController,
    savedState: SavedStateHandle,
    playlistRepository: PlaylistRepository,
    lyricsRepository: LyricsRepository,
    statsRepository: StatsRepository,
    recents: RecentPlaysRepository,
) : SongActionsViewModel(library, player, playlistRepository, lyricsRepository, statsRepository, recents) {
    val id: Long = savedState.get<String>("id")?.toLongOrNull() ?: -1
    override val playContext = PlayContext.playlist(id)

    val details: StateFlow<PlaylistDetails?> = playlistRepository.details(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    /** True once it's known that the playlist doesn't exist (deleted elsewhere, restored backup, stale link). */
    val missing: StateFlow<Boolean> = playlistRepository.details(id).map { it == null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val songs: StateFlow<List<PlaylistSong>?> = playlistRepository.songs(id)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Every song in the library, for "Add songs" (loaded only while that sheet is open). */
    val allSongs: StateFlow<List<Song>?> = library.songs().map { list -> list.map { it.song } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addSongs(context: Context, songIds: List<Long>, name: String) = viewModelScope.launch {
        val added = playlistRepository.add(id, songIds)
        Toast.makeText(context, context.getString(com.luchangcs.swan.core.designsystem.R.string.ds_added_to, added, name), Toast.LENGTH_SHORT).show()
    }

    fun rename(name: String) = viewModelScope.launch { playlistRepository.rename(id, name) }
    fun updateRules(name: String, rules: SmartRules) = viewModelScope.launch {
        playlistRepository.rename(id, name)
        playlistRepository.updateRules(id, rules)
    }
    fun delete(onDone: () -> Unit) = viewModelScope.launch { playlistRepository.delete(id); onDone() }
    /** Removes entries right away and offers to undo it. */
    fun removeEntries(entryIds: List<Long>, snackbar: SnackbarHostState?, context: Context) {
        if (entryIds.isEmpty()) return
        viewModelScope.launch {
            val removed = playlistRepository.remove(id, entryIds)
            if (removed.size == 0) return@launch
            val msg = context.resources.getQuantityString(R.plurals.playlist_removed, removed.size, removed.size)
            if (snackbar == null) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } else {
                snackbar.notify(viewModelScope, msg, context.getString(R.string.undo)) { viewModelScope.launch { playlistRepository.restore(removed) } }
            }
        }
    }
    fun move(entry: Long, anchor: Long, after: Boolean) = viewModelScope.launch { playlistRepository.move(id, entry, anchor, after) }
    fun setCoverSong(songId: Long) = viewModelScope.launch { playlistRepository.setCoverSong(id, songId) }
    fun clearCover() = viewModelScope.launch { playlistRepository.clearCover(id) }
    fun setCoverImage(context: Context, uri: Uri) = viewModelScope.launch {
        if (!playlistRepository.setCoverImage(id, uri)) Toast.makeText(context, R.string.playlist_cover_failed, Toast.LENGTH_SHORT).show()
    }
    suspend fun preview(rules: SmartRules): Int = playlistRepository.preview(rules)

    fun export(context: Context, uri: Uri) = viewModelScope.launch {
        val text = playlistRepository.exportM3u(id)?.second
        val ok = text != null && withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null }.getOrDefault(false)
        }
        Toast.makeText(context, if (ok) R.string.playlist_exported else R.string.playlist_export_failed, Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun PlaylistScreen(viewModel: PlaylistViewModel, nav: LibraryNav, onBack: () -> Unit, contentPadding: PaddingValues) {
    val queueReplaced = rememberUndoNotice(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_queue_replaced))
    val details by viewModel.details.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val current by viewModel.currentSongId.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = LocalSnackbarHost.current
    val missing by viewModel.missing.collectAsStateWithLifecycle()
    LaunchedEffect(missing) {
        if (missing) {
            Toast.makeText(context, R.string.playlist_gone, Toast.LENGTH_SHORT).show()
            onBack()
        }
    }
    val d = details ?: return
    val smart = d.rules != null
    // Local copy so drags feel instant; the database is updated on drop.
    var items by remember { mutableStateOf(songs ?: emptyList()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(songs) { if (!dragging) songs?.let { items = it } }
    val plain: List<Song> = remember(items) { items.map { it.song } }
    var actions by remember { mutableStateOf<PlaylistSong?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var addingSongs by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var choosingCover by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        uri?.let { viewModel.export(context, it) }
    }
    val listState = rememberLazyListState()
    val selection = rememberSongSelection()
    var dragFrom by remember { mutableStateOf(-1) }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val f = items.indexOfFirst { it.entryId == from.key }
        val t = items.indexOfFirst { it.entryId == to.key }
        if (f >= 0 && t >= 0) items = items.toMutableList().apply { add(t, removeAt(f)) }
    }

    val subtitle = listOfNotNull(
        if (smart) stringResource(R.string.playlist_smart_label) else null,
        pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, items.size, items.size),
        formatDuration(items.sumOf { it.song.durationMs }),
    ).joinToString(" · ")
    CollectionScaffold(
                title = d.playlist.name,
                subtitle = subtitle,
                cover = d.playlist.cover ?: plain.firstOrNull { it.hasArt }?.artwork,
                circle = false,
                onBack = onBack,
                onPlay = { if (plain.isNotEmpty()) viewModel.play(plain, 0) },
                onShuffle = { if (plain.isNotEmpty()) viewModel.shuffle(plain) },
                playable = plain.isNotEmpty(),
                listState = listState,
                listPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + if (selection.active) SelectionBarSpace else 16.dp),
                scrollerBottom = contentPadding.calculateBottomPadding(),
                actions = {
                    if (!smart) IconButton(onClick = { addingSongs = true }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.playlist_add_songs)) }
                    if (items.isNotEmpty()) IconButton(onClick = selection::begin) { Icon(Icons.Rounded.Checklist, stringResource(R.string.select_start)) }
                    if (smart) IconButton(onClick = { editing = true }) { Icon(Icons.Rounded.Tune, stringResource(R.string.playlist_edit_rules)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(DsR.string.ds_more)) }
                        SwanDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_rename)) }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_cover)) }, onClick = { menu = false; choosingCover = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_export)) }, onClick = { menu = false; exportLauncher.launch("${d.playlist.name}.m3u8") })
                            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_delete)) }, onClick = { menu = false; deleting = true })
                        }
                    }
                },
                overlay = {
                    SelectionBar(
                        selection, allKeys = remember(items) { items.map { it.entryId } }, selected = { items.filter { it.entryId in selection }.map { it.song } }, viewModel = viewModel,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding()),
                        onRemove = if (smart) null else ({ viewModel.removeEntries(items.filter { it.entryId in selection }.map { it.entryId }, snackbar, context) }),
                    )
                },
            ) {
        if (songs?.isEmpty() == true) {
            item(key = "empty") {
                EmptyState(
                    Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.playlist_empty_title), if (smart) "" else stringResource(R.string.playlist_empty_message),
                    action = if (smart) null else {
                        { Button(onClick = { addingSongs = true }) { Text(stringResource(R.string.playlist_add_songs)) } }
                    },
                )
            }
        }
        items(items, key = { it.entryId }) { entry ->
            val index = items.indexOf(entry)
            ReorderableItem(reorderState, key = entry.entryId, enabled = !smart && !selection.active) { isDragging ->
                SongRow(
                    song = entry.song,
                    playing = entry.song.id == current,
                    onClick = { if (selection.active) selection.toggle(entry.entryId) else viewModel.playTapped(plain, index) { u -> queueReplaced { u.undo() } } },
                    onMore = { if (selection.active) selection.toggle(entry.entryId) else actions = entry },
                    selected = if (selection.active) entry.entryId in selection else null,
                    trailingEndPadding = false,
                    modifier = if (isDragging) Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest) else Modifier,
                    trailing = if (smart) null else {
                        {
                            Icon(
                                Icons.Rounded.DragHandle, stringResource(R.string.playlist_drag),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.draggableHandle(
                                    // Positions are read when the drag starts / ends: the handle can outlive an
                                    // earlier composition, whose index would be out of date after other moves.
                                    onDragStarted = { dragging = true; dragFrom = items.indexOfFirst { it.entryId == entry.entryId } },
                                    onDragStopped = {
                                        dragging = false
                                        val to = items.indexOfFirst { it.entryId == entry.entryId }
                                        if (dragFrom >= 0 && to >= 0 && dragFrom != to) {
                                            // Moved down: after the song now above it; moved up: before the one below.
                                            val down = to > dragFrom
                                            viewModel.move(entry.entryId, items[if (down) to - 1 else to + 1].entryId, after = down)
                                        }
                                        dragFrom = -1
                                    },
                                ).padding(12.dp),
                            )
                        }
                    },
                )
            }
        }
    }

    actions?.let { entry ->
        SongActionsSheet(
            entry.song, viewModel, nav, onDismiss = { actions = null },
            onRemoveFromPlaylist = if (smart) null else ({ viewModel.removeEntries(listOf(entry.entryId), snackbar, context) }),
            onSelect = { selection.start(entry.entryId) },
        )
    }
    if (choosingCover) {
        PlaylistCoverSheet(
            songs = plain,
            hasCustom = d.playlist.cover != null,
            onSong = { choosingCover = false; viewModel.setCoverSong(it.id) },
            onImage = { choosingCover = false; viewModel.setCoverImage(context, it) },
            onReset = { choosingCover = false; viewModel.clearCover() },
            onDismiss = { choosingCover = false },
        )
    }
    if (addingSongs) {
        AddSongsSheet(
            viewModel, alreadyIn = songs.orEmpty().mapTo(HashSet()) { it.song.id },
            onAdd = { ids -> details?.let { viewModel.addSongs(context, ids, it.playlist.name) } },
            onDismiss = { addingSongs = false },
        )
    }
    if (renaming) {
        NameDialog(stringResource(R.string.playlist_rename), d.playlist.name, stringResource(DsR.string.ds_save), onConfirm = { renaming = false; viewModel.rename(it) }, onDismiss = { renaming = false })
    }
    if (editing && d.rules != null) {
        SmartPlaylistEditor(
            initialName = d.playlist.name, initial = d.rules, preview = viewModel::preview,
            onSave = { name, rules -> editing = false; viewModel.updateRules(name, rules) },
            onDismiss = { editing = false },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.playlist_delete)) },
            text = { Text(stringResource(R.string.playlist_delete_confirm, d.playlist.name)) },
            confirmButton = { TextButton(onClick = { deleting = false; viewModel.delete(onBack) }) { Text(stringResource(R.string.playlist_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(DsR.string.ds_cancel)) } },
        )
    }
}

// ---------------------------------------------------------------- SAF helpers

private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()

/** Best-effort file system folder of a picked document, used to resolve relative paths inside an M3U. */
internal fun documentDirectory(uri: Uri): String? {
    val id = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull() ?: return null
    return when {
        id.startsWith("raw:") -> id.removePrefix("raw:").substringBeforeLast('/')
        uri.authority == "com.android.externalstorage.documents" && ':' in id -> {
            val volume = id.substringBefore(':')
            val relative = id.substringAfter(':')
            val root = if (volume.equals("primary", ignoreCase = true)) "/storage/emulated/0" else "/storage/$volume"
            "$root/$relative".substringBeforeLast('/')
        }
        else -> null
    }
}

/** Pick a playlist cover: one of its songs' artwork (one per album), an image from the gallery, or back to automatic. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaylistCoverSheet(
    songs: List<Song>,
    hasCustom: Boolean,
    onSong: (Song) -> Unit,
    onImage: (Uri) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    // The system photo picker needs no storage permission.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(onImage) }
    val choices = remember(songs) { songs.filter { it.hasArt }.distinctBy { it.albumId ?: it.album ?: it.id }.take(60) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.playlist_cover), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            ListItem(
                headlineContent = { Text(stringResource(R.string.playlist_cover_gallery)) },
                leadingContent = { Icon(Icons.Rounded.Image, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            )
            if (hasCustom) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.playlist_cover_reset)) },
                    leadingContent = { Icon(Icons.Rounded.Restore, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(onClick = onReset),
                )
            }
            if (choices.isNotEmpty()) {
                Text(
                    stringResource(R.string.playlist_cover_from_songs), style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(96.dp),
                    modifier = Modifier.heightIn(max = 420.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(choices.size) { i ->
                        val song = choices[i]
                        CoverImage(
                            song.artwork, song.album ?: song.title, RoundedCornerShape(LocalSwanMetrics.current.listCoverRadius),
                            Modifier.aspectRatio(1f).clickable { onSong(song) }, sizePx = 300,
                        )
                    }
                }
            }
        }
    }
}

private const val MAX_M3U_BYTES = 4 * 1024 * 1024

/** Reads up to [limit] bytes (InputStream.readNBytes needs Android 13). */
private fun readAtMost(input: InputStream, limit: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(8192)
    while (out.size() < limit) {
        val n = input.read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}

/**
 * Add songs to a playlist from its own page: every library song with a search box and check boxes; songs already
 * in the playlist are shown ticked and can't be added twice.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSongsSheet(viewModel: PlaylistViewModel, alreadyIn: Set<Long>, onAdd: (List<Long>) -> Unit, onDismiss: () -> Unit) {
    val all by viewModel.allSongs.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<Long>() }
    val shown = remember(all, query) {
        val q = query.trim().lowercase()
        all.orEmpty().filter { s -> q.isEmpty() || listOfNotNull(s.title, s.artist, s.album).any { it.lowercase().contains(q) } }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.playlist_add_songs), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Button(onClick = { onAdd(picked.toList()); onDismiss() }, enabled = picked.isNotEmpty()) {
                    Text(if (picked.isEmpty()) stringResource(R.string.playlist_add_action) else stringResource(R.string.playlist_add_action_count, picked.size))
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text(stringResource(R.string.playlist_add_search)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(50),
            )
            if (all == null) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            LazyColumn(Modifier.weight(1f).navigationBarsPadding()) {
                items(shown, key = { it.id }) { song ->
                    val already = song.id in alreadyIn
                    val checked = already || song.id in picked
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = !already) { if (song.id in picked) picked.remove(song.id) else picked.add(song.id) }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null, enabled = !already)
                        Spacer(Modifier.width(8.dp))
                        CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(LocalSwanMetrics.current.listCoverRadius), Modifier.size(44.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (already) stringResource(R.string.playlist_add_already) else song.artist,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

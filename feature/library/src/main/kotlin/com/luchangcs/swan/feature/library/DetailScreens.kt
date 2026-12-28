package com.luchangcs.swan.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import kotlinx.coroutines.flow.flatMapLatest
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.luchangcs.swan.core.designsystem.component.collapsing
import com.luchangcs.swan.core.designsystem.component.sheetMaxHeight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import android.widget.Toast
import com.luchangcs.swan.core.designsystem.R as DsR
import com.luchangcs.swan.core.designsystem.component.AddToPlaylistSheet
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.designsystem.component.notify
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.designsystem.component.AlbumCard
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.IndexHeader
import com.luchangcs.swan.core.designsystem.component.SongRow
import com.luchangcs.swan.core.designsystem.component.formatDuration
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.model.Album
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Detail screens share one ViewModel; the route decides what is loaded. */
@HiltViewModel
class CollectionViewModel @Inject constructor(
    library: LibraryRepository,
    player: PlayerController,
    savedState: SavedStateHandle,
    playlistRepository: com.luchangcs.swan.core.data.playlist.PlaylistRepository,
    lyricsRepository: com.luchangcs.swan.core.data.repository.LyricsRepository,
    statsRepository: com.luchangcs.swan.core.data.repository.StatsRepository,
    recents: com.luchangcs.swan.core.data.history.RecentPlaysRepository,
) : SongActionsViewModel(library, player, playlistRepository, lyricsRepository, statsRepository, recents) {
    val kind: String = savedState["kind"] ?: "album"
    private val id: Long = savedState.get<String>("id")?.toLongOrNull() ?: -1
    val key: String = savedState["key"] ?: ""

    override val playContext: com.luchangcs.swan.core.model.PlayContext? = when (kind) {
        "album" -> com.luchangcs.swan.core.model.PlayContext.album(id)
        "artist" -> com.luchangcs.swan.core.model.PlayContext.artist(id)
        "genre" -> com.luchangcs.swan.core.model.PlayContext.genre(id)
        "folder" -> com.luchangcs.swan.core.model.PlayContext.folder(key)
        else -> null
    }

    val songs: StateFlow<List<Song>?> = when (kind) {
        "album" -> library.albumSongs(id)
        "artist" -> library.artistSongs(id, ArtistRole.entries.firstOrNull { it.name == key } ?: ArtistRole.ARTIST)
        "genre" -> library.genreSongs(id)
        "folder" -> library.folderSongs(key)
        "favorites" -> library.favorites()
        "recent" -> library.recentlyPlayed(200)
        "added" -> library.recentlyAdded(200)
        "most" -> library.mostPlayed(200)
        "never" -> library.neverPlayed()
        else -> emptyFlow()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val album: StateFlow<Album?> = flow { if (kind == "album") emit(library.album(id)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val artistAlbums: StateFlow<List<Album>> = (if (kind == "artist") library.artistAlbums(id) else emptyFlow())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artistName: StateFlow<String?> = flow { if (kind == "artist") emit(library.artistName(id)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The picture picked for this artist, if any. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val artistImage: StateFlow<ArtworkRef?> = artistName.flatMapLatest { name -> name?.let(library::artistImage) ?: kotlinx.coroutines.flow.flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setArtistImage(context: android.content.Context, uri: android.net.Uri) = viewModelScope.launch {
        val name = artistName.value ?: return@launch
        if (!library.setArtistImage(name, uri)) android.widget.Toast.makeText(context, R.string.playlist_cover_failed, android.widget.Toast.LENGTH_SHORT).show()
    }

    /** What the artist list shows for this artist too: the picked picture, else the same song cover. */
    val artistCover: StateFlow<ArtworkRef?> = (if (kind == "artist") library.artistCover(id, ArtistRole.entries.firstOrNull { it.name == key } ?: ArtistRole.ARTIST) else emptyFlow())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setArtistImageFrom(context: android.content.Context, art: ArtworkRef) = viewModelScope.launch {
        val name = artistName.value ?: return@launch
        if (!library.setArtistImageFrom(name, art)) android.widget.Toast.makeText(context, R.string.playlist_cover_failed, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun clearArtistImage() = viewModelScope.launch { artistName.value?.let { library.clearArtistImage(it) } }
}

@Composable
fun CollectionScreen(viewModel: CollectionViewModel, nav: LibraryNav, title: String, onBack: () -> Unit, contentPadding: PaddingValues) {
    val queueReplaced = com.luchangcs.swan.core.designsystem.component.rememberUndoNotice(androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_queue_replaced))
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val album by viewModel.album.collectAsStateWithLifecycle()
    val artistName by viewModel.artistName.collectAsStateWithLifecycle()
    val albums by viewModel.artistAlbums.collectAsStateWithLifecycle()
    val artistImage by viewModel.artistImage.collectAsStateWithLifecycle()
    val artistCover by viewModel.artistCover.collectAsStateWithLifecycle()
    var choosingImage by remember { mutableStateOf(false) }
    val current by viewModel.currentSongId.collectAsStateWithLifecycle()
    val list = songs ?: emptyList()
    var actions by remember { mutableStateOf<Song?>(null) }
    var addAll by remember { mutableStateOf(false) }
    val selection = rememberSongSelection()
    // An album / artist / genre / folder whose songs are all gone (rescan, deleted files, stale link): leave.
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(songs) {
        if (songs?.isEmpty() == true && viewModel.kind in setOf("album", "artist", "genre", "folder")) {
            android.widget.Toast.makeText(context, R.string.collection_gone, android.widget.Toast.LENGTH_SHORT).show()
            onBack()
        }
    }
    val headerTitle = when (viewModel.kind) {
        "album" -> album?.title ?: title
        "artist" -> (artistName ?: title).let { com.luchangcs.swan.core.designsystem.component.artistDisplayName(it) }
        else -> title
    }
    val subtitle = when (viewModel.kind) {
        "album" -> listOfNotNull(album?.artist?.ifBlank { null }?.let { com.luchangcs.swan.core.designsystem.component.artistDisplayName(it) }, album?.year?.toString(), pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, list.size, list.size), formatDuration(list.sumOf { it.durationMs })).joinToString(" · ")
        "artist" -> "${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_albums, albums.size, albums.size)} · ${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, list.size, list.size)}"
        else -> "${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, list.size, list.size)} · ${formatDuration(list.sumOf { it.durationMs })}"
    }
    val cover: ArtworkRef? = album?.cover ?: artistImage ?: artistCover ?: when (viewModel.kind) {
        // Same pick as the artist / genre / folder lists (newest song with art), so the page shows the picture the
        // list did (and the artist header doesn't switch when artistCover arrives).
        "artist", "genre", "folder" -> list.filter { it.hasArt }.maxByOrNull { it.id }?.artwork
        else -> list.firstOrNull { it.hasArt }?.artwork
    }
    val multiDisc = viewModel.kind == "album" && list.mapNotNull { it.discNumber }.distinct().size > 1

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    ProvideCollectionMenu(viewModel, nav) {
    CollectionScaffold(
                title = headerTitle,
                subtitle = subtitle,
                cover = cover,
                circle = viewModel.kind == "artist",
                onBack = onBack,
                onPlay = { viewModel.play(list, 0) },
                onShuffle = { viewModel.shuffle(list) },
                listState = listState,
                listPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + if (selection.active) SelectionBarSpace else 16.dp),
                scrollerBottom = contentPadding.calculateBottomPadding(),
                actions = {
                    if (viewModel.kind == "artist" && artistName != null) {
                        IconButton(onClick = { choosingImage = true }) { Icon(Icons.Rounded.AddPhotoAlternate, stringResource(R.string.artist_image_change)) }
                    }
                    if (list.isNotEmpty()) {
                        IconButton(onClick = selection::begin) { Icon(Icons.Rounded.Checklist, stringResource(R.string.select_start)) }
                        IconButton(onClick = { addAll = true }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.action_add_to_playlist)) }
                    }
                },
                overlay = {
                    SelectionBar(
                        selection, allKeys = remember(list) { list.map { it.id } }, selected = { list.filter { it.id in selection } }, viewModel = viewModel,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding()),
                    )
                },
            ) {
        if (viewModel.kind == "artist" && albums.isNotEmpty()) {
            item(key = "albums") {
                Text(stringResource(R.string.artist_albums), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(albums, key = { it.id }) { a -> AlbumCard(a, onClick = { nav.openAlbum(a.id) }, modifier = Modifier.width(150.dp), onLongClick = collectionLongPress { a.target() }) }
                }
                Text(stringResource(R.string.artist_songs), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
            }
        }
        var lastDisc: Int? = null
        list.forEachIndexed { i, song ->
            if (multiDisc && song.discNumber != lastDisc) {
                lastDisc = song.discNumber
                item(key = "disc_${song.discNumber}") { IndexHeader(stringResource(R.string.album_disc, song.discNumber ?: 1)) }
            }
            item(key = song.id) {
                SongRow(
                    song = song,
                    playing = song.id == current,
                    onClick = { if (selection.active) selection.toggle(song.id) else viewModel.playTapped(list, i) { u -> queueReplaced { u.undo() } } },
                    onMore = { if (selection.active) selection.toggle(song.id) else actions = song },
                    trailingEndPadding = false,
                    selected = if (selection.active) song.id in selection else null,
                    leading = if (viewModel.kind == "album") {
                        {
                            Box(Modifier.size(LocalSwanMetrics.current.listCoverSize), contentAlignment = Alignment.Center) {
                                Text((song.trackNumber ?: (i + 1)).toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else null,
                    subtitle = if (viewModel.kind == "album") song.artist else listOf(song.artist, song.album.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                )
            }
        }
    }
    }
    if (choosingImage) {
        ArtistImageSheet(
            hasCustom = artistImage != null,
            // Only songs that really have artwork; one per album title.
            covers = list.filter { it.hasArt }.distinctBy { it.albumId ?: -it.id }.map { (it.album ?: it.title) to it.artwork }
                .distinctBy { it.first }.take(30),
            onCover = { choosingImage = false; viewModel.setArtistImageFrom(context, it) },
            onImage = { choosingImage = false; viewModel.setArtistImage(context, it) },
            onReset = { choosingImage = false; viewModel.clearArtistImage() },
            onDismiss = { choosingImage = false },
        )
    }
    actions?.let { s -> SongActionsSheet(s, viewModel, nav, onDismiss = { actions = null }, onSelect = { selection.start(s.id) }) }
    if (addAll) AddToPlaylistFlow(list, viewModel, onDismiss = { addAll = false })
}

/**
 * An album / artist / playlist page: a big cover, title and play buttons above its songs. Scrolling into the songs
 * folds the cover away (it moves up next to the back button, small) while the info line and the play buttons stay
 * pinned, so only the songs scroll — like the library's own lists. A short (landscape) screen shows only the folded form.
 */
@Composable
internal fun CollectionScaffold(
    title: String,
    subtitle: String,
    cover: ArtworkRef?,
    circle: Boolean,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    listPadding: PaddingValues,
    /** Space under the list (mini player, bottom bar) that the scroll thumb keeps clear of. */
    scrollerBottom: androidx.compose.ui.unit.Dp,
    actions: @Composable () -> Unit = {},
    /** False for an empty collection: the play buttons are shown disabled instead of doing nothing. */
    playable: Boolean = true,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val header = com.luchangcs.swan.core.designsystem.component.rememberCollapsingHeaderState()
    // A landscape phone has no room for the big cover: the page shows its folded form from the start.
    val short = com.luchangcs.swan.core.designsystem.component.isShortScreen()
    val metrics = LocalSwanMetrics.current
    val shape = if (circle) metrics.artistShape else RoundedCornerShape(metrics.cardRadius)
    // Dragging the header itself scrolls too: first folding the cover, then the songs (and the reverse downwards),
    // flinging on like the list, and bringing back the bottom bar when pulled down.
    val revealNavBar = com.luchangcs.swan.core.designsystem.component.LocalRevealNavBar.current
    val fling = androidx.compose.foundation.gestures.ScrollableDefaults.flingBehavior()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val drag = androidx.compose.foundation.gestures.rememberDraggableState { d ->
        val source = androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput
        if (d > 8f) revealNavBar()
        if (d < 0f) {
            val used = header.connection.onPreScroll(androidx.compose.ui.geometry.Offset(0f, d), source).y
            listState.dispatchRawDelta(-(d - used))
        } else {
            val scrolled = listState.dispatchRawDelta(-d)
            header.connection.onPostScroll(androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(0f, d + scrolled), source)
        }
    }
    Column(Modifier.fillMaxSize()) {
        // A header left half-folded settles to folded or unfolded once scrolling stops.
        LaunchedEffect(listState.isScrollInProgress) { if (!listState.isScrollInProgress) header.settle() }
        Box(
            Modifier.fillMaxWidth().draggable(
                drag, androidx.compose.foundation.gestures.Orientation.Vertical,
                onDragStopped = { velocity ->
                    scope.launch {
                        if (velocity < 0f) header.settle(open = false)
                        listState.scroll { with(fling) { performFling(-velocity) } }
                        // Flung down to the top of the songs: the cover comes back.
                        header.settle(open = if (velocity > 0f && !listState.canScrollBackward) true else null)
                    }
                },
            ),
        ) {
            // The blurred backdrop fades out to transparent so it blends into whatever page background the style draws.
            CoverImage(
                cover, title, RoundedCornerShape(0.dp),
                Modifier.matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0.35f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    }
                    .blur(60.dp),
                sizePx = 200,
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.3f), Color.Transparent)),
                ),
            )
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(bottom = if (short) 6.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(if (short) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    // The folded cover and title fade in here as the big ones leave.
                    Row(
                        Modifier.weight(1f).graphicsLayer { alpha = if (short) 1f else ((header.collapsedFraction - 0.55f) / 0.45f).coerceIn(0f, 1f) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(cover, title, if (circle) metrics.artistShape else RoundedCornerShape(metrics.listCoverRadius), Modifier.size(36.dp), sizePx = 128)
                        Spacer(Modifier.width(10.dp))
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    actions()
                }
                if (!short) Column(
                    Modifier.collapsing(header).graphicsLayer { alpha = 1f - header.collapsedFraction },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CoverImage(cover, title, shape, Modifier.size(220.dp), sizePx = 720)
                    Spacer(Modifier.height(16.dp))
                    Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                }
                val buttons: @Composable () -> Unit = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = onPlay, enabled = playable) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.library_play_all))
                        }
                        FilledTonalButton(onClick = onShuffle, enabled = playable) {
                            Icon(Icons.Rounded.Shuffle, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.library_shuffle))
                        }
                    }
                }
                if (short) {
                    // One line: the info on the left, the buttons on the right.
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        buttons()
                    }
                } else {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
                    Spacer(Modifier.height(8.dp))
                    buttons()
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().nestedScroll(header.connection), state = listState, contentPadding = listPadding, content = content)
            val count by remember { androidx.compose.runtime.derivedStateOf { listState.layoutInfo.totalItemsCount } }
            com.luchangcs.swan.core.designsystem.component.FastScroller(
                listState, remember(count) { com.luchangcs.swan.core.designsystem.component.IndexSections(List(count) { null }) },
                showIndexBar = false, modifier = Modifier.padding(top = 4.dp, bottom = scrollerBottom + 8.dp),
            )
            overlay()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongActionsSheet(
    song: Song,
    viewModel: SongActionsViewModel,
    nav: LibraryNav,
    onDismiss: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    /** Enters multi-select with this song selected; null where the list has no selection mode. */
    onSelect: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val favorite by viewModel.isFavorite(song.id).collectAsState(initial = false)
    var addTo by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val fileActions: DeleteSongViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val snackbar = com.luchangcs.swan.core.designsystem.component.LocalSnackbarHost.current
    val context = LocalContext.current
    if (confirmDelete) {
        DeleteSongDialog(song, onDone = onDismiss)
        return
    }
    var ringtone by remember { mutableStateOf(false) }
    if (ringtone) {
        RingtoneDialog(song, fileActions, onDone = onDismiss)
        return
    }
    var share by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    if (addTo) {
        AddToPlaylistFlow(listOf(song), viewModel, onDismiss)
        return
    }
    if (info) {
        val stats by remember(song.id) { viewModel.songStats(song.id) }.collectAsState(initial = null)
        val lists by remember(song.id) { viewModel.songPlaylists(song.id) }.collectAsState(initial = null)
        com.luchangcs.swan.core.designsystem.component.SongInfoSheet(song, stats, lists, onDismiss = onDismiss)
        return
    }
    if (share) {
        val lines by produceState<List<com.luchangcs.swan.core.designsystem.component.ShareLine>?>(null, song.id) { value = viewModel.shareLines(song) }
        com.luchangcs.swan.core.designsystem.component.SongShareSheet(song, lines, onDismiss = onDismiss)
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
      Column(Modifier.sheetMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(LocalSwanMetrics.current.listCoverRadius), Modifier.size(56.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        @Composable
        fun action(icon: ImageVector, label: Int, dismiss: Boolean = true, onClick: () -> Unit) = ListItem(
            headlineContent = { Text(stringResource(label)) },
            leadingContent = { Icon(icon, null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable { onClick(); if (dismiss) onDismiss() },
        )
        action(Icons.AutoMirrored.Rounded.PlaylistPlay, R.string.action_play_next) { viewModel.playNext(song) }
        action(Icons.AutoMirrored.Rounded.QueueMusic, R.string.action_add_to_queue) { viewModel.addToQueue(song) }
        action(Icons.AutoMirrored.Rounded.PlaylistAdd, R.string.action_add_to_playlist, dismiss = false) { addTo = true }
        onRemoveFromPlaylist?.let { remove -> action(Icons.Rounded.PlaylistRemove, R.string.action_remove_from_playlist) { remove() } }
        onSelect?.let { select -> action(Icons.Rounded.Checklist, R.string.select_start) { select() } }
        action(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (favorite) R.string.action_unfavorite else R.string.action_favorite) {
            viewModel.setFavorite(song, !favorite)
        }
        song.albumId?.let { id -> action(Icons.Rounded.Album, R.string.action_go_album) { nav.openAlbum(id) } }
        action(Icons.Rounded.Info, com.luchangcs.swan.core.designsystem.R.string.ds_song_info, dismiss = false) { info = true }
        action(Icons.Rounded.Share, com.luchangcs.swan.core.designsystem.R.string.ds_share, dismiss = false) { share = true }
        action(Icons.Rounded.Edit, R.string.action_edit_tags) { nav.editTags(song.id) }
        // One entry per artist, so a duet can open either singer's page.
        val artists = remember(song.artist) { song.artist.split(" / ").map { it.trim() }.filter { it.isNotEmpty() && it != "<unknown>" } }
        artists.forEach { name ->
            ListItem(
                headlineContent = { Text(if (artists.size > 1) stringResource(R.string.action_go_artist_named, name) else stringResource(R.string.action_go_artist), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingContent = { Icon(Icons.Rounded.Person, null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable { viewModel.openArtistNamed(name, nav.openArtist); onDismiss() },
            )
        }
        // A CUE track is part of one album file: hiding or deleting it would affect the whole album.
        if (!song.isCueTrack && song.path.isNotEmpty()) {
            action(Icons.Rounded.RingVolume, R.string.action_ringtone, dismiss = false) { ringtone = true }
            action(Icons.Rounded.VisibilityOff, R.string.action_hide) { fileActions.hide(song, snackbar, context) }
            action(Icons.Rounded.Delete, R.string.action_delete_file, dismiss = false) { confirmDelete = true }
        }
        Spacer(Modifier.height(16.dp))
      }
    }
}

/** Playlist picker for one or more songs, with a toast reporting the outcome. */
@Composable
fun AddToPlaylistFlow(songs: List<Song>, viewModel: SongActionsViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val containing by remember(songs) {
        songs.singleOrNull()?.let { viewModel.playlistsContaining(it.id) } ?: kotlinx.coroutines.flow.flowOf(emptySet())
    }.collectAsState(initial = emptySet())
    AddToPlaylistSheet(
        playlists = playlists,
        containing = containing,
        onPick = { p ->
            viewModel.addToPlaylist(p, songs) { added ->
                val msg = if (added == 0) context.getString(DsR.string.ds_already_in, p.name) else context.getString(DsR.string.ds_added_to, added, p.name)
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        },
        onCreate = { name ->
            viewModel.createPlaylist(name, songs) { Toast.makeText(context, context.getString(DsR.string.ds_added_to, songs.size, name), Toast.LENGTH_SHORT).show() }
        },
        onDismiss = onDismiss,
    )
}

@dagger.hilt.android.lifecycle.HiltViewModel
class DeleteSongViewModel @javax.inject.Inject constructor(
    private val files: com.luchangcs.swan.core.data.files.SongFiles,
    private val player: com.luchangcs.swan.core.playback.PlayerController,
) : androidx.lifecycle.ViewModel() {
    fun delete(song: Song, onResult: (com.luchangcs.swan.core.data.files.DeleteResult) -> Unit) = viewModelScope.launch {
        val r = files.delete(song)
        if (r is com.luchangcs.swan.core.data.files.DeleteResult.Deleted) player.removeSong(song.id)
        onResult(r)
    }

    /** Hides the song and offers to undo it (the notice outlives the menu, so it runs in this screen's scope). */
    fun hide(song: Song, snackbar: androidx.compose.material3.SnackbarHostState?, context: android.content.Context) {
        viewModelScope.launch {
            files.hide(song)
            player.removeSong(song.id)
            val msg = context.getString(R.string.hide_done, song.title)
            if (snackbar == null) {
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            } else {
                snackbar.notify(viewModelScope, msg, context.getString(R.string.undo)) { viewModelScope.launch { files.unhide(listOf(song.path)) } }
            }
        }
    }

    fun setRingtone(song: Song, kind: com.luchangcs.swan.core.data.files.Ringtones.Kind, label: String, context: android.content.Context) = viewModelScope.launch {
        val ok = com.luchangcs.swan.core.data.files.Ringtones.set(context.applicationContext, song, kind)
        Toast.makeText(context, if (ok) context.getString(R.string.ringtone_done, label) else context.getString(R.string.ringtone_failed), Toast.LENGTH_SHORT).show()
    }

    /** The system's delete confirmation was approved. */
    fun finish(song: Song, onDone: () -> Unit) = viewModelScope.launch {
        files.finishDelete(song)
        player.removeSong(song.id)
        onDone()
    }
}

/** Picks ringtone / notification / alarm, getting the "Modify system settings" access first when needed. */
@Composable
private fun RingtoneDialog(song: Song, vm: DeleteSongViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val kinds = com.luchangcs.swan.core.data.files.Ringtones.Kind.entries
    val labels = listOf(R.string.ringtone_call, R.string.ringtone_notification, R.string.ringtone_alarm).map { stringResource(it) }
    var kind by remember { mutableStateOf(kinds.first()) }
    var needsAccess by remember { mutableStateOf(false) }
    fun apply() {
        vm.setRingtone(song, kind, labels[kinds.indexOf(kind)], context)
        onDone()
    }
    val settings = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        if (com.luchangcs.swan.core.data.files.Ringtones.canWrite(context)) apply()
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.ringtone_title, song.title), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            if (needsAccess) {
                Text(stringResource(R.string.ringtone_permission))
            } else {
                Column {
                    kinds.forEachIndexed { i, k ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { kind = k }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = kind == k, onClick = { kind = k })
                            Text(labels[i])
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                when {
                    com.luchangcs.swan.core.data.files.Ringtones.canWrite(context) -> apply()
                    needsAccess -> runCatching { settings.launch(com.luchangcs.swan.core.data.files.Ringtones.permissionIntent(context)) }
                    else -> needsAccess = true
                }
            }) { Text(stringResource(if (needsAccess) R.string.ringtone_grant else R.string.ringtone_set)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDone) { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_cancel)) }
        },
    )
}

/** Confirms, then deletes the song's file (going through Android's own confirmation where required). */
@Composable
private fun DeleteSongDialog(song: Song, onDone: () -> Unit) {
    val vm: DeleteSongViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    val context = LocalContext.current
    fun deleted() = Toast.makeText(context, context.getString(R.string.delete_done, song.title), Toast.LENGTH_SHORT).show()
    val system = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) vm.finish(song) { deleted(); onDone() } else onDone()
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.delete_title)) },
        text = { Text(stringResource(R.string.delete_text, song.title, song.path)) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                vm.delete(song) { r ->
                    when (r) {
                        com.luchangcs.swan.core.data.files.DeleteResult.Deleted -> { deleted(); onDone() }
                        is com.luchangcs.swan.core.data.files.DeleteResult.NeedsPermission ->
                            system.launch(androidx.activity.result.IntentSenderRequest.Builder(r.intentSender).build())
                        is com.luchangcs.swan.core.data.files.DeleteResult.Failed -> {
                            Toast.makeText(context, context.getString(R.string.delete_failed, r.message), Toast.LENGTH_LONG).show()
                            onDone()
                        }
                    }
                }
            }) { Text(stringResource(R.string.action_delete_file), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDone) { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_cancel)) } },
    )
}

/** Picks the artist's picture from the gallery, or goes back to a song cover. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ArtistImageSheet(
    hasCustom: Boolean,
    covers: List<Pair<String, ArtworkRef>>,
    onCover: (ArtworkRef) -> Unit,
    onImage: (android.net.Uri) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    // The system photo picker needs no storage permission.
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(onImage) }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(stringResource(R.string.artist_image_change), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            if (covers.isNotEmpty()) {
                Text(
                    stringResource(R.string.artist_image_from_albums), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
                )
                androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(covers) { (title, art) ->
                        Column(Modifier.width(96.dp).clip(RoundedCornerShape(LocalSwanMetrics.current.listCoverRadius)).clickable { onCover(art) }) {
                            CoverImage(art, title, LocalSwanMetrics.current.artistShape, Modifier.size(96.dp), sizePx = 240)
                            Text(
                                title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            androidx.compose.material3.ListItem(
                headlineContent = { Text(stringResource(R.string.playlist_cover_gallery)) },
                leadingContent = { Icon(Icons.Rounded.Image, null) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable {
                    picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            )
            if (hasCustom) {
                androidx.compose.material3.ListItem(
                    headlineContent = { Text(stringResource(R.string.artist_image_reset)) },
                    leadingContent = { Icon(Icons.Rounded.Restore, null) },
                    colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(onClick = onReset),
                )
            }
        }
    }
}

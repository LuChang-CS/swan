package com.luchangcs.swan.feature.library

import androidx.compose.material.icons.rounded.Album
import com.luchangcs.swan.core.designsystem.component.ArtistCard
import com.luchangcs.swan.core.data.settings.ArtistView
import com.luchangcs.swan.core.data.settings.AlbumView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.designsystem.component.AlbumCard
import com.luchangcs.swan.core.designsystem.component.ArtistRow
import com.luchangcs.swan.core.designsystem.component.EmptyState
import com.luchangcs.swan.core.designsystem.component.FastScroller
import com.luchangcs.swan.core.designsystem.component.IndexHeader
import com.luchangcs.swan.core.designsystem.component.IndexSections
import com.luchangcs.swan.core.designsystem.component.locateFlash
import com.luchangcs.swan.core.designsystem.component.SimpleRow
import com.luchangcs.swan.core.designsystem.component.SongRow
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.model.AlbumSort
import com.luchangcs.swan.core.model.AlbumSortField
import com.luchangcs.swan.core.model.ArtistSort
import com.luchangcs.swan.core.model.SongSort
import com.luchangcs.swan.core.model.ArtistSortField
import com.luchangcs.swan.core.model.ScanState
import com.luchangcs.swan.core.model.SongSortField

// The library tabs: songs, albums, artists, genres and folders.

/**
 * The mini player's locate button, for the page on screen: scrolls [listState] to the lazy item [indexOf] finds for
 * the playing song (a third of the way down, so it's easy to spot), or says it isn't in this list.
 */
@Composable
private fun LocateCurrent(viewModel: LibraryViewModel, active: Boolean, listState: LazyListState, indexOf: (com.luchangcs.swan.core.model.Song) -> Pair<Int, Any>?) {
    val flash = com.luchangcs.swan.core.designsystem.component.LocalLocateFlash.current
    val header = com.luchangcs.swan.core.designsystem.component.LocalCollapsingHeader.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val find by androidx.compose.runtime.rememberUpdatedState(indexOf)
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        viewModel.locateRequests.collect {
            val song = viewModel.currentSong() ?: return@collect
            val target = find(song)
            if (target == null) {
                android.widget.Toast.makeText(context, R.string.library_locate_missing, android.widget.Toast.LENGTH_SHORT).show()
            } else {
                val (i, key) = target
                if (i > 0) header?.collapse()
                // Flashes as the item comes into view (it may only be composed during the scroll).
                flash?.flash(key)
                listState.locate(i)
            }
        }
    }
}

/**
 * Scrolls item [i] to a third of the way down. Far away it jumps straight there (an animated scroll over hundreds of
 * rows goes in two visible steps); nearby it glides.
 */
private suspend fun LazyListState.locate(i: Int) {
    val offset = -(layoutInfo.viewportSize.height / 3)
    if (kotlin.math.abs(i - firstVisibleItemIndex) > 40) scrollToItem(i, offset) else animateScrollToItem(i, offset)
}

/**
 * After the user picks another sort (or artist mode), shows the list from its top once the re-sorted items arrive.
 * Left alone, a keyed list keeps its old first item on screen, wherever that item has moved to.
 */
@Composable
private fun ScrollToTopOnSort(sort: Any?, items: Any?, listState: LazyListState) {
    var shownSort by remember { mutableStateOf(sort) }
    val header = com.luchangcs.swan.core.designsystem.component.LocalCollapsingHeader.current
    val revealNavBar = com.luchangcs.swan.core.designsystem.component.LocalRevealNavBar.current
    LaunchedEffect(items) {
        if (shownSort != sort) {
            shownSort = sort
            listState.scrollToItem(0)
            header?.expand()
            revealNavBar()
        }
    }
}

@Composable
internal fun SongsPage(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, active: Boolean = false) {
    val queueReplaced = com.luchangcs.swan.core.designsystem.component.rememberUndoNotice(androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_queue_replaced))
    val items by viewModel.songs.collectAsStateWithLifecycle()
    val sort by viewModel.songSort.collectAsStateWithLifecycle()
    val current by viewModel.currentSongId.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val list = items ?: return
    if (list.isEmpty()) {
        ScanEmptyState(viewModel)
        return
    }
    val songs = remember(list) { list.map { it.song } }
    var actions by remember { mutableStateOf<com.luchangcs.swan.core.model.Song?>(null) }
    val selection = rememberSongSelection()
    val grouped = sort.field in setOf(SongSortField.TITLE, SongSortField.ARTIST, SongSortField.ALBUM, SongSortField.YEAR, SongSortField.DATE_ADDED)
    // Lazy items: (header + songs)…
    val rows = remember(list, grouped) {
        buildList<Any> {
            var last: String? = null
            list.forEachIndexed { i, item ->
                if (grouped && item.song.sortBucket != last) {
                    add(item.song.sortBucket)
                    last = item.song.sortBucket
                }
                add(i)
            }
        }
    }
    val sections = remember(rows) {
        IndexSections(rows.map { if (it is String) it else list[it as Int].song.sortBucket })
    }
    val alphabet = remember(sections, sort) {
        if (sort.field == SongSortField.TITLE || sort.field == SongSortField.ARTIST || sort.field == SongSortField.ALBUM) {
            com.luchangcs.swan.core.designsystem.component.DefaultIndexAlphabet
        } else sections.starts.keys.toList()
    }
    val listState = rememberLazyListState()
    ScrollToTopOnSort(sort, list, listState)
    LocateCurrent(viewModel, active, listState) { song -> rows.indexOfFirst { it is Int && list[it].song.id == song.id }.takeIf { it >= 0 }?.let { it to song.id } }
    val (bubbleShape, bubbleBrush) = bubbleFor(ui.scrollerBubble)
    // The toolbar stays put above the list, so sorting is reachable from anywhere in it.
    Column(Modifier.fillMaxSize()) {
    ListToolbar(
        count = list.size,
        onShuffle = { viewModel.shuffle(songs) },
        onSelect = selection::begin,
        sortLabel = stringResource(sortLabel(sort.field)),
        direction = sort.direction,
    ) { dismiss ->
        SortItems(SongSortField.entries.filter { it != SongSortField.TRACK }.map { it to sortLabel(it) }, sort.field, sort.direction, dismiss) { f, d ->
            viewModel.songSort.value = SongSort(f, d)
        }
        SongViewItems(ui, viewModel::updateUi)
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + if (selection.active) SelectionBarSpace else 16.dp)) {
            rows.forEachIndexed { r, row ->
                if (row is String) {
                    stickyHeader(key = "h_$row") {
                        // Vivid's letter floats without a backdrop, so while pinned it would cover the first row's
                        // cover: pinned, it shows only during scrolling. Only once its own slot has scrolled away — hiding
                        // it while it still (mostly) sits in its place would leave an empty band.
                        val pinned by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex > r } }
                        val hide = LocalSwanMetrics.current.style == SwanStyle.VIVID && pinned && !listState.isScrollInProgress
                        val alpha by androidx.compose.animation.core.animateFloatAsState(
                            if (hide) 0f else 1f, androidx.compose.animation.core.tween(if (hide) 400 else 120, delayMillis = if (hide) 700 else 0), label = "stickyLetter",
                        )
                        IndexHeader(row, Modifier.graphicsLayer { this.alpha = alpha })
                    }
                } else {
                    val i = row as Int
                    val item = list[i]
                    item(key = item.song.id) {
                        SongRow(
                            modifier = Modifier.locateFlash(item.song.id),
                            song = item.song,
                            playing = item.song.id == current,
                            favorite = item.favorite,
                            onClick = { if (selection.active) selection.toggle(item.song.id) else viewModel.playTapped(songs, i) { u -> queueReplaced { u.undo() } } },
                            onMore = { if (selection.active) selection.toggle(item.song.id) else actions = item.song },
                            trailingEndPadding = grouped && ui.showIndexBar,
                            selected = if (selection.active) item.song.id in selection else null,
                        )
                    }
                }
            }
        }
        // Other sorts (duration, date…) still get the draggable thumb, without letters.
        run {
            FastScroller(
                listState = listState,
                sections = if (grouped) sections else sections.withoutLabels(),
                alphabet = alphabet,
                showIndexBar = grouped && ui.showIndexBar && alphabet.size <= 30,
                bubbleShape = bubbleShape,
                bubbleBrush = bubbleBrush,
                modifier = Modifier.padding(top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp),
            )
        }
        SelectionBar(
            selection, allKeys = remember(songs) { songs.map { it.id } }, selected = { songs.filter { it.id in selection } }, viewModel = viewModel,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding()),
        )
    }
    }
    actions?.let { song ->
        SongActionsSheet(song, viewModel, nav, onDismiss = { actions = null }, onSelect = { selection.start(song.id) })
    }
}

private fun sortLabel(f: SongSortField) = when (f) {
    SongSortField.TITLE -> R.string.library_sort_title
    SongSortField.ARTIST -> R.string.library_sort_artist
    SongSortField.ALBUM -> R.string.library_sort_album
    SongSortField.YEAR -> R.string.library_sort_year
    SongSortField.DURATION -> R.string.library_sort_duration
    SongSortField.DATE_ADDED -> R.string.library_sort_date_added
    SongSortField.PLAY_COUNT -> R.string.library_sort_play_count
    SongSortField.LAST_PLAYED -> R.string.library_sort_last_played
    SongSortField.TRACK -> R.string.library_sort_title
}

@Composable
private fun ScanEmptyState(viewModel: LibraryViewModel) {
    val scan by viewModel.scanState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val permission = com.luchangcs.swan.core.data.scan.StorageAccess.audioPermission
    val request = rememberPermissionRequest(context, permission) { viewModel.scan() }
    val noAccess = scan is ScanState.NoPermission
    (scan as? ScanState.Running)?.let { running ->
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            com.luchangcs.swan.core.designsystem.component.ScanProgressCard(running)
        }
        return
    }
    EmptyState(
        Icons.Rounded.LibraryMusic,
        stringResource(if (noAccess) R.string.library_no_access_title else R.string.library_empty_title),
        when {
            noAccess -> stringResource(R.string.library_no_access_message)
            scan is ScanState.Running -> (scan as ScanState.Running).let { stringResource(R.string.library_scanning, it.processed, it.total) }
            else -> stringResource(R.string.library_empty_message)
        },
    ) {
        if (noAccess) {
            Button(onClick = request) { Text(stringResource(R.string.library_grant_access)) }
        } else {
            Button(onClick = { viewModel.scan() }) { Text(stringResource(R.string.library_scan)) }
        }
    }
}

@Composable
internal fun AlbumsPage(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, active: Boolean = false) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val sort by viewModel.albumSort.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val list = albums ?: return
    val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val columns = if (ui.albumView == AlbumView.COMPACT_GRID) (width / 120).coerceIn(3, 10) else (width / 180).coerceIn(2, 8)
    val rows = remember(list, columns) { list.chunked(columns) }
    val grouped = sort.field in setOf(AlbumSortField.TITLE, AlbumSortField.ARTIST, AlbumSortField.YEAR)
    val sections = remember(rows, ui.albumView) {
        // One entry per lazy list item (the sort bar sits above the list, not in it).
        if (ui.albumView == AlbumView.LIST) IndexSections(list.map { it.sortBucket })
        else IndexSections(rows.map { it.first().sortBucket })
    }
    val listState = rememberLazyListState()
    ScrollToTopOnSort(sort, list, listState)
    LocateCurrent(viewModel, active, listState) { song ->
        val id = song.albumId ?: return@LocateCurrent null
        (if (ui.albumView == AlbumView.LIST) list.indexOfFirst { it.id == id } else rows.indexOfFirst { row -> row.any { it.id == id } }).takeIf { it >= 0 }?.let { it to id }
    }
    val (bubbleShape, bubbleBrush) = bubbleFor(ui.scrollerBubble)
    val labels = listOf(
        AlbumSortField.TITLE to R.string.library_sort_title, AlbumSortField.ARTIST to R.string.library_sort_artist,
        AlbumSortField.YEAR to R.string.library_sort_year, AlbumSortField.SONG_COUNT to R.string.library_sort_song_count,
        AlbumSortField.PLAY_COUNT to R.string.library_sort_play_count, AlbumSortField.DATE_ADDED to R.string.library_sort_date_added,
    )
    Column(Modifier.fillMaxSize()) {
    ListToolbar(
        list.sumOf { it.songCount },
        onShuffle = { viewModel.shuffleAlbums(list) },
        sortLabel = stringResource(labels.first { it.first == sort.field }.second),
        direction = sort.direction,
        shuffleLabel = pluralStringResource(R.plurals.library_shuffle_albums, list.size, list.size),
    ) { dismiss ->
        SortItems(labels, sort.field, sort.direction, dismiss) { f, d -> viewModel.albumSort.value = AlbumSort(f, d) }
        com.luchangcs.swan.core.designsystem.component.MenuDivider()
        MenuLabel(R.string.view_layout)
        listOf(AlbumView.GRID to R.string.view_grid, AlbumView.COMPACT_GRID to R.string.view_grid_compact, AlbumView.LIST to R.string.view_list).forEach { (v, l) ->
            DropdownMenuItem(text = { Text(stringResource(l)) }, leadingIcon = { androidx.compose.material3.RadioButton(selected = ui.albumView == v, onClick = null) }, onClick = { viewModel.updateUi { it.copy(albumView = v) }; dismiss() })
        }
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
            if (ui.albumView == AlbumView.LIST) {
                list.forEach { album ->
                    item(key = album.id) {
                        SimpleRow(
                            modifier = Modifier.locateFlash(album.id, end = 26.dp),
                            title = album.title,
                            subtitle = listOfNotNull(album.artist.ifBlank { null }?.let { com.luchangcs.swan.core.designsystem.component.artistDisplayName(it) }, album.year?.toString(), pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, album.songCount, album.songCount)).joinToString(" · "),
                            onClick = { nav.openAlbum(album.id) }, cover = album.cover, icon = Icons.Rounded.Album, onLongClick = collectionLongPress { album.target() },
                        )
                    }
                }
            } else rows.forEach { row ->
                item(key = "row_${row.first().id}") {
                    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = if (ui.showIndexBar && grouped) 26.dp else 10.dp)) {
                        row.forEach { album -> AlbumCard(album, onClick = { nav.openAlbum(album.id) }, modifier = Modifier.weight(1f).locateFlash(album.id, start = 0.dp, end = 0.dp), onLongClick = collectionLongPress { album.target() }) }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        run {
            FastScroller(
                listState, if (grouped) sections else sections.withoutLabels(),
                alphabet = if (sort.field == AlbumSortField.YEAR) sections.starts.keys.toList() else com.luchangcs.swan.core.designsystem.component.DefaultIndexAlphabet,
                showIndexBar = grouped && ui.showIndexBar && sort.field != AlbumSortField.YEAR,
                bubbleShape = bubbleShape, bubbleBrush = bubbleBrush,
                modifier = Modifier.padding(top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp),
            )
        }
    }
    }
}

@Composable
internal fun ArtistsPage(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, active: Boolean = false) {
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val mode by viewModel.artistMode.collectAsStateWithLifecycle()
    val sort by viewModel.artistSort.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val list = artists ?: return
    val grouped = sort.field == ArtistSortField.NAME
    val artistColumns = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / 120).coerceIn(3, 10)
    val sections = remember(list, ui.artistView) {
        if (ui.artistView == ArtistView.GRID) {
            val rows = list.chunked(artistColumns)
            IndexSections(rows.map { it.first().sortBucket })
        } else IndexSections(list.map { it.sortBucket })
    }
    val listState = rememberLazyListState()
    ScrollToTopOnSort(sort to mode, list, listState)
    LocateCurrent(viewModel, active, listState) { song ->
        val names = when (mode) {
            ArtistListMode.ALBUM_ARTISTS -> listOfNotNull(song.albumArtist)
            else -> song.artist.split(" / ")
        }.map { it.trim().lowercase() }.toSet()
        val i = list.indexOfFirst { it.name.lowercase() in names }
        if (i < 0) null else (if (ui.artistView == ArtistView.GRID) i / artistColumns else i) to list[i].id
    }
    val (bubbleShape, bubbleBrush) = bubbleFor(ui.scrollerBubble)
    val sortLabels = listOf(
        ArtistSortField.NAME to R.string.library_sort_name, ArtistSortField.SONG_COUNT to R.string.library_sort_song_count,
        ArtistSortField.ALBUM_COUNT to R.string.library_sort_album_count, ArtistSortField.PLAY_COUNT to R.string.library_sort_play_count,
    )
    // Artists / album artists / composers is picked in the toolbar menu rather than in a third row of buttons.
    val modes = listOf(
        ArtistListMode.ARTISTS to R.string.library_tab_artists,
        ArtistListMode.ALBUM_ARTISTS to R.string.library_tab_album_artists,
        ArtistListMode.COMPOSERS to R.string.library_tab_composers,
    )
    Column(Modifier.fillMaxSize()) {
    ListToolbar(
        list.size, onShuffle = null,
        sortLabel = stringResource(sortLabels.first { it.first == sort.field }.second),
        direction = sort.direction,
        shuffleLabel = "${stringResource(modes.first { it.first == mode }.second)} · ${list.size}",
    ) { dismiss ->
        MenuLabel(R.string.library_artist_show)
        modes.forEach { (m, l) ->
            DropdownMenuItem(
                text = { Text(stringResource(l), fontWeight = if (m == mode) FontWeight.SemiBold else null) },
                leadingIcon = { androidx.compose.material3.RadioButton(selected = m == mode, onClick = null) },
                onClick = { viewModel.artistMode.value = m; dismiss() },
            )
        }
        com.luchangcs.swan.core.designsystem.component.MenuDivider()
        MenuLabel(R.string.library_sort_by)
        SortItems(sortLabels, sort.field, sort.direction, dismiss) { f, d -> viewModel.artistSort.value = ArtistSort(f, d) }
        com.luchangcs.swan.core.designsystem.component.MenuDivider()
        MenuLabel(R.string.view_layout)
        listOf(ArtistView.LIST to R.string.view_list, ArtistView.GRID to R.string.view_grid_plain).forEach { (v, l) ->
            DropdownMenuItem(text = { Text(stringResource(l)) }, leadingIcon = { androidx.compose.material3.RadioButton(selected = ui.artistView == v, onClick = null) }, onClick = { viewModel.updateUi { it.copy(artistView = v) }; dismiss() })
        }
    }
    if (list.isEmpty()) {
        // Composers (or album artists) only exist when the tags name them.
        com.luchangcs.swan.core.designsystem.component.EmptyState(
            Icons.Rounded.Person,
            stringResource(R.string.library_artists_empty, stringResource(modes.first { it.first == mode }.second)),
            stringResource(R.string.library_artists_empty_hint),
            Modifier.weight(1f).padding(bottom = contentPadding.calculateBottomPadding()),
        )
        return@Column
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
            artistItems(
                list, grouped, nav,
                when (mode) {
                    ArtistListMode.ALBUM_ARTISTS -> com.luchangcs.swan.core.model.ArtistRole.ALBUM_ARTIST
                    ArtistListMode.COMPOSERS -> com.luchangcs.swan.core.model.ArtistRole.COMPOSER
                    else -> com.luchangcs.swan.core.model.ArtistRole.ARTIST
                },
                columns = if (ui.artistView == ArtistView.GRID) artistColumns else 0,
                endPadding = if (ui.showIndexBar && grouped) 26.dp else 10.dp,
            )
        }
        run {
            FastScroller(
                listState, if (grouped) sections else sections.withoutLabels(), showIndexBar = grouped && ui.showIndexBar, bubbleShape = bubbleShape, bubbleBrush = bubbleBrush,
                modifier = Modifier.padding(top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp),
            )
        }
    }
    }
}

private fun LazyListScope.artistItems(
    list: List<com.luchangcs.swan.core.model.Artist>,
    grouped: Boolean,
    nav: LibraryNav,
    role: com.luchangcs.swan.core.model.ArtistRole = com.luchangcs.swan.core.model.ArtistRole.ARTIST,
    /** Above 0: a grid with this many columns. */
    columns: Int = 0,
    endPadding: androidx.compose.ui.unit.Dp = 10.dp,
) {
    fun open(artist: com.luchangcs.swan.core.model.Artist) =
        if (role == com.luchangcs.swan.core.model.ArtistRole.ARTIST) nav.openArtist(artist.id) else nav.openArtistAs(artist.id, role)
    if (columns > 0) {
        list.chunked(columns).forEach { row ->
            item(key = "row_${row.first().id}") {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = endPadding)) {
                    row.forEach { artist ->
                        ArtistCard(
                            artist, pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, artist.songCount, artist.songCount),
                            onClick = { open(artist) }, modifier = Modifier.weight(1f).locateFlash(artist.id, start = 0.dp, end = 0.dp), onLongClick = collectionLongPress { artist.target() },
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        return
    }
    list.forEach { artist ->
        item(key = artist.id) {
            ArtistRow(
                artist,
                modifier = Modifier.locateFlash(artist.id, end = 26.dp),
                subtitle = "${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_albums, artist.albumCount, artist.albumCount)} · ${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, artist.songCount, artist.songCount)}",
                onClick = { if (role == com.luchangcs.swan.core.model.ArtistRole.ARTIST) nav.openArtist(artist.id) else nav.openArtistAs(artist.id, role) },
                onLongClick = collectionLongPress { artist.target() },
            )
        }
    }
}

@Composable
internal fun GenresPage(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, active: Boolean = false) {
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val sort by viewModel.genreSort.collectAsStateWithLifecycle()
    val list = remember(genres, sort) { genres.orEmpty().sortedFor(sort, { it.name }, { it.songCount }) }
    val labels = listOf(CollectionSortField.NAME to R.string.library_sort_name, CollectionSortField.SONG_COUNT to R.string.library_sort_song_count)
    val genreState = rememberLazyListState()
    ScrollToTopOnSort(sort, list, genreState)
    LocateCurrent(viewModel, active, genreState) { song -> song.genre?.let { g -> list.indexOfFirst { it.name.equals(g, ignoreCase = true) }.takeIf { it >= 0 }?.let { it to list[it].id } } }
    Column(Modifier.fillMaxSize()) {
    ListToolbar(
        list.size, onShuffle = null,
        sortLabel = stringResource(labels.first { it.first == sort.field }.second),
        direction = sort.direction,
        shuffleLabel = "${stringResource(R.string.library_tab_genres)} · ${list.size}",
    ) { dismiss -> SortItems(labels, sort.field, sort.direction, dismiss) { f, d -> viewModel.genreSort.value = CollectionSort(f, d) } }
    Box(Modifier.weight(1f).fillMaxWidth()) {
    LazyColumn(Modifier.fillMaxSize(), state = genreState, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
        list.forEach { g ->
            item(key = g.id) {
                SimpleRow(g.name, pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, g.songCount, g.songCount), onClick = { nav.openGenre(g.id, g.name) }, modifier = Modifier.locateFlash(g.id, end = 26.dp), cover = g.cover, icon = Icons.Rounded.Category, onLongClick = collectionLongPress { g.target() })
            }
        }
    }
    // Usually a short list: the thumb (with the letter while sorted by name), no A–Z bar.
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val (bubbleShape, bubbleBrush) = bubbleFor(ui.scrollerBubble)
    val sections = remember(list, sort) {
        IndexSections(if (sort.field == CollectionSortField.NAME) list.map { it.sortBucket.ifEmpty { null } } else List(list.size) { null })
    }
    FastScroller(
        genreState, sections, showIndexBar = false, bubbleShape = bubbleShape, bubbleBrush = bubbleBrush,
        modifier = Modifier.padding(top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 8.dp),
    )
    }
    }
}

@Composable
internal fun FoldersPage(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, active: Boolean) {
    val queueReplaced = com.luchangcs.swan.core.designsystem.component.rememberUndoNotice(androidx.compose.ui.res.stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_queue_replaced))
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val list = folders ?: return
    var flat by viewModel.foldersFlat
    val tree = remember(list) { FolderTree(list) }
    val listState = rememberLazyListState()
    val header = com.luchangcs.swan.core.designsystem.component.LocalCollapsingHeader.current
    // The playing song to scroll to once its folder's songs have loaded.
    var pendingLocate by remember { mutableStateOf<Long?>(null) }
    val sort by viewModel.folderSort.collectAsStateWithLifecycle()
    val flatSorted = remember(list, sort) { list.sortedFor(sort, { it.name }, { it.songCount }) }
    val flatNow by androidx.compose.runtime.rememberUpdatedState(flatSorted)
    val requested by viewModel.folderPath.collectAsStateWithLifecycle()
    // A folder that disappeared (rescan) falls back to the top.
    val current = requested?.takeIf { tree.contains(it) } ?: tree.root
    androidx.activity.compose.BackHandler(enabled = active && !flat && current != tree.root) { viewModel.openFolderInTree(tree.parent(current)) }
    // Locate: open the playing song's folder in the tree (the song lights up there).
    val context = androidx.compose.ui.platform.LocalContext.current
    val locateFlash = com.luchangcs.swan.core.designsystem.component.LocalLocateFlash.current
    LaunchedEffect(active, tree) {
        if (!active) return@LaunchedEffect
        viewModel.locateRequests.collect {
            val song = viewModel.currentSong()
            val folder = song?.folder
            when {
                folder == null || !tree.contains(folder) ->
                    android.widget.Toast.makeText(context, R.string.library_locate_missing, android.widget.Toast.LENGTH_SHORT).show()
                // The flat list stays flat: its folder row is the target.
                flat -> flatNow.indexOfFirst { it.path == folder }.takeIf { it >= 0 }?.let { i ->
                    header?.collapse()
                    locateFlash?.flash(folder)
                    listState.locate(i + 1)
                }
                else -> {
                    viewModel.openFolderInTree(folder)
                    pendingLocate = song.id
                }
            }
        }
    }
    val songs by remember(current) { viewModel.folderSongsDirect(current) }.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(songs, pendingLocate) {
        val id = pendingLocate ?: return@LaunchedEffect
        val i = songs.indexOfFirst { it.id == id }
        if (i < 0) return@LaunchedEffect // still the previous folder's songs
        pendingLocate = null
        // Header row, then the subfolders, then the songs.
        val target = 1 + tree.children(current).size + i
        if (target > 1) header?.collapse()
        locateFlash?.flash(id)
        listState.locate(target)
    }
    val playing by viewModel.currentSongId.collectAsStateWithLifecycle()
    var actions by remember { mutableStateOf<com.luchangcs.swan.core.model.Song?>(null) }
    val internal = stringResource(R.string.folder_internal)
    fun name(n: String) = if (n == FolderTree.INTERNAL) internal else n
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!flat) {
                    // Breadcrumb: tap a parent to go back up.
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        tree.trail(current).forEachIndexed { i, p ->
                            if (i > 0) Text(" › ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val label = if (i == 0 && p == tree.root) stringResource(R.string.folder_top) else name(FolderTree.displayName(p))
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (p == current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = p != current) { viewModel.openFolderInTree(p) }.padding(horizontal = 4.dp, vertical = 10.dp),
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.playFolder(current, shuffle = true) }) { Icon(Icons.Rounded.Shuffle, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_shuffle)) }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                var sortOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { sortOpen = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_sort)) }
                    com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                        SortItems(
                            listOf(CollectionSortField.NAME to R.string.library_sort_name, CollectionSortField.SONG_COUNT to R.string.library_sort_song_count),
                            sort.field, sort.direction, { sortOpen = false },
                        ) { f, d -> viewModel.folderSort.value = CollectionSort(f, d) }
                    }
                }
                IconButton(onClick = { flat = !flat }) {
                    Icon(
                        if (flat) Icons.Rounded.AccountTree else Icons.AutoMirrored.Rounded.List,
                        stringResource(if (flat) R.string.folder_view_tree else R.string.folder_view_list),
                    )
                }
            }
        }
        if (flat) {
            flatSorted.forEach { f ->
                item(key = f.path) {
                    SimpleRow(f.name, "${pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, f.songCount, f.songCount)} · ${f.path}", onClick = { nav.openFolder(f.path) }, modifier = Modifier.locateFlash(f.path, end = 26.dp), icon = Icons.Rounded.Folder, onLongClick = collectionLongPress { f.target() })
                }
            }
        } else {
            tree.children(current).sortedFor(sort, { name(it.name) }, { it.songCount }).forEach { n ->
                item(key = "dir:" + n.path) {
                    val subtitle = buildString {
                        append(pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, n.songCount, n.songCount))
                        if (n.folderCount > 0) append(" · ").append(pluralStringResource(R.plurals.folder_subfolders, n.folderCount, n.folderCount))
                    }
                    val folder = com.luchangcs.swan.core.model.Folder(n.path, name(n.name), n.songCount, n.cover)
                    SimpleRow(name(n.name), subtitle, onClick = { viewModel.openFolderInTree(n.path) }, cover = n.cover, icon = Icons.Rounded.Folder, onLongClick = collectionLongPress { folder.target() })
                }
            }
            songs.forEachIndexed { i, song ->
                item(key = "song:" + song.id) {
                    SongRow(
                        song = song,
                        playing = song.id == playing,
                        onClick = { viewModel.playTapped(songs, i) { u -> queueReplaced { u.undo() } } },
                        onMore = { actions = song },
                        modifier = Modifier.locateFlash(song.id),
                    )
                }
            }
        }
    }
    actions?.let { s -> SongActionsSheet(s, viewModel, nav, onDismiss = { actions = null }) }
}

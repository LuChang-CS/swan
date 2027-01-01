package com.luchangcs.swan.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.history.RecentPlaysRepository
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.StatsRange
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.data.scan.LibraryScanner
import com.luchangcs.swan.core.designsystem.component.AlbumCard
import com.luchangcs.swan.core.designsystem.component.AppOverflowMenu
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.ScanProgressCard
import com.luchangcs.swan.core.designsystem.component.SongRow
import com.luchangcs.swan.core.designsystem.component.isShortScreen
import com.luchangcs.swan.core.designsystem.component.rememberUndoNotice
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.model.Album
import com.luchangcs.swan.core.model.AlbumSort
import com.luchangcs.swan.core.model.AlbumSortField
import com.luchangcs.swan.core.model.Artist
import com.luchangcs.swan.core.model.ArtistSort
import com.luchangcs.swan.core.model.ArtistSortField
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.PlayContext
import com.luchangcs.swan.core.model.PlayContextKind
import com.luchangcs.swan.core.model.RecentPlay
import com.luchangcs.swan.core.model.ScanState
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.SortDirection
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.core.playback.PlayerState
import com.luchangcs.swan.core.playback.QueueUndo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.util.Random
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val player: PlayerController,
    stats: StatsRepository,
    private val recents: RecentPlaysRepository,
    scanner: LibraryScanner,
) : ViewModel() {
    val scanState = scanner.state
    init {
        player.connect()
    }

    val playerState: StateFlow<PlayerState> = player.state
    /** Null until the database first answers, so a full library doesn't flash the "empty" card on start. */
    val songCount: StateFlow<Int?> = library.songCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    // The sections below the shortcuts appear together once each has loaded (or after a moment), instead of one by
    // one with everything below jumping down as each arrives.
    private val loaded = MutableStateFlow(emptySet<String>())
    private fun <T> Flow<T>.loadedAs(name: String) = onEach { if (name !in loaded.value) loaded.value = loaded.value + name }
    val sectionsReady: StateFlow<Boolean> = loaded.map { it.size >= SECTIONS }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val newAlbums: StateFlow<List<Album>> = library.albums(AlbumSort(AlbumSortField.DATE_ADDED, SortDirection.DESCENDING))
        .map { it.take(12) }.loadedAs("albums").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val topArtists: StateFlow<List<Artist>> = library.artists(sort = ArtistSort(ArtistSortField.SONG_COUNT, SortDirection.DESCENDING))
        .map { it.filter { a -> a.name != "<unknown>" }.take(12) }.loadedAs("artists").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val mostPlayed: StateFlow<List<Song>> = library.mostPlayed(5).loadedAs("most").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val rediscover: StateFlow<List<Song>> = library.neverPlayed().map { it.shuffled(Random(LocalDate.now().toEpochDay())).take(5) }
        .loadedAs("rediscover").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val todayMs: StateFlow<Long> = stats.summary(StatsRange.WEEK).map { s -> s.daily[LocalDate.now()] ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val currentId = player.state.map { it.current?.id }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    /** Recently played; artists show the same picture as everywhere else (a picked one, else the list's cover). */
    val recentPlays: StateFlow<List<RecentPlay>> = combine(recents.observe(), library.artistCoverLookup) { list, artistCover ->
        list.map { r -> if (r.context.kind == PlayContextKind.ARTIST) artistCover(r.title)?.let { r.copy(cover = it) } ?: r else r }
    }.loadedAs("recent").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun playTapped(songs: List<Song>, index: Int, onReplaced: (QueueUndo) -> Unit) = player.playTapped(songs, index, onReplaced)

    fun shuffleAll() {
        viewModelScope.launch { player.shuffleAll(library.songs().first().map { it.song }) }
    }
}

data class HomeNav(
    val openCollection: (kind: String) -> Unit,
    val openAlbum: (Long) -> Unit,
    val openArtist: (Long) -> Unit,
    val openSettings: () -> Unit,
    val openPlayer: () -> Unit,
    val songActions: (Song) -> Unit = {},
    val openContext: (PlayContext, String) -> Unit = { _, _ -> },
    /** Long-press menu for an album / artist / playlist / … card. */
    val collectionMenu: (PlayContext, String, String?, ArtworkRef?) -> Unit = { _, _, _, _ -> },
    val rescan: () -> Unit = {},
    val openAudioEffects: () -> Unit = {},
    val openHelp: () -> Unit = {},
)

@Composable
fun HomeScreen(viewModel: HomeViewModel, nav: HomeNav, contentPadding: PaddingValues) {
    val queueReplaced = rememberUndoNotice(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_queue_replaced))
    val player by viewModel.playerState.collectAsStateWithLifecycle()
    val loadedCount by viewModel.songCount.collectAsStateWithLifecycle()
    val count = loadedCount ?: -1
    val albums by viewModel.newAlbums.collectAsStateWithLifecycle()
    val artists by viewModel.topArtists.collectAsStateWithLifecycle()
    val most by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val rediscover by viewModel.rediscover.collectAsStateWithLifecycle()
    val today by viewModel.todayMs.collectAsStateWithLifecycle()
    val current by viewModel.currentId.collectAsStateWithLifecycle()
    val recent by viewModel.recentPlays.collectAsStateWithLifecycle()
    val sectionsReady by viewModel.sectionsReady.collectAsStateWithLifecycle()
    var waitedEnough by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SECTIONS_WAIT_MS)
        waitedEnough = true
    }
    val showSections = sectionsReady || waitedEnough
    val scan by viewModel.scanState.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars()),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            val short = isShortScreen()
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = if (short) 0.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val greeting: @Composable () -> Unit = {
                    val hour = LocalTime.now().hour
                    Text(
                        stringResource(
                            when (hour) {
                                in 5..10 -> R.string.home_morning
                                in 11..17 -> R.string.home_afternoon
                                in 18..23 -> R.string.home_evening
                                else -> R.string.home_night
                            },
                        ),
                        style = if (short) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall,
                        maxLines = 1,
                    )
                }
                val summary: @Composable (Modifier) -> Unit = { m ->
                    Text(
                        when {
                            today > 60_000 -> stringResource(R.string.home_today, durationText(today))
                            // Still loading: no "0 songs" flash.
                            count < 0 -> ""
                            else -> pluralStringResource(R.plurals.home_summary, count, count)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = m,
                    )
                }
                // Landscape phones: greeting and summary share one slim row.
                if (short) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        greeting()
                        Spacer(Modifier.width(12.dp))
                        summary(Modifier.weight(1f, fill = false))
                    }
                } else {
                    Column(Modifier.weight(1f)) {
                        greeting()
                        summary(Modifier)
                    }
                }
                AppOverflowMenu(
                    onRescan = nav.rescan, onAudioEffects = nav.openAudioEffects, onSettings = nav.openSettings, onHelp = nav.openHelp,
                )
            }
        }
        // First launch: the library is still empty while the first scan runs, so say what is happening.
        if (count == 0) item {
            val running = scan as? ScanState.Running
            if (running != null) {
                ScanProgressCard(running, Modifier.padding(horizontal = 16.dp))
            } else {
                Surface(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(LocalSwanMetrics.current.cardRadius),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.home_empty_message), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                        Button(onClick = nav.rescan) { Text(stringResource(R.string.home_empty_scan)) }
                    }
                }
            }
        }
        item {
            Shortcuts(
                listOf(
                    Shortcut(Icons.Rounded.Favorite, stringResource(R.string.home_short_favorites)) { nav.openCollection("favorites") },
                    Shortcut(Icons.Rounded.History, stringResource(R.string.home_short_recent)) { nav.openCollection("recent") },
                    Shortcut(Icons.Rounded.LibraryAdd, stringResource(R.string.home_short_added)) { nav.openCollection("added") },
                    Shortcut(Icons.Rounded.Shuffle, stringResource(R.string.home_short_shuffle)) { viewModel.shuffleAll() },
                ),
            )
        }
        if (showSections) {
            if (recent.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.home_recent_plays))
                // A newly played collection is inserted at the front; keep the row scrolled to it instead of to the old first item.
                val rowState = rememberLazyListState()
                LaunchedEffect(recent.first().context) { rowState.scrollToItem(0) }
                LazyRow(state = rowState, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(recent, key = { "${it.context.kind}:${it.context.key}" }) { r ->
                        RecentCard(
                            r,
                            onOpen = { nav.openContext(r.context, r.title) },
                            onLongClick = { nav.collectionMenu(r.context, r.title, r.subtitle, r.cover) },
                        )
                    }
                }
            }
            if (albums.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.home_new_albums))
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(albums, key = { it.id }) { a ->
                        AlbumCard(
                            a, onClick = { nav.openAlbum(a.id) }, modifier = Modifier.width(150.dp),
                            onLongClick = { nav.collectionMenu(PlayContext.album(a.id), a.title, a.artist.ifBlank { null }, a.cover) },
                        )
                    }
                }
            }
            if (artists.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.home_top_artists))
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(artists, key = { it.id }) { a ->
                        Column(
                            Modifier.width(84.dp).combinedClickable(
                                onClick = { nav.openArtist(a.id) },
                                onLongClick = { nav.collectionMenu(PlayContext.artist(a.id), a.name, null, a.cover) },
                            ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CoverImage(a.cover, a.name, LocalSwanMetrics.current.artistShape, Modifier.size(80.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(a.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (most.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.home_most_played))
                Column { most.forEachIndexed { i, s -> SongRow(s, s.id == current, onClick = { viewModel.playTapped(most, i) { u -> queueReplaced { u.undo() } } }, onMore = { nav.songActions(s) }, trailingEndPadding = false) } }
            }
            if (rediscover.isNotEmpty()) item {
                SectionTitle(stringResource(R.string.home_rediscover))
                Column { rediscover.forEachIndexed { i, s -> SongRow(s, s.id == current, onClick = { viewModel.playTapped(rediscover, i) { u -> queueReplaced { u.undo() } } }, onMore = { nav.songActions(s) }, trailingEndPadding = false) } }
            }
        }
    }
}

@Composable
private fun durationText(ms: Long): String {
    val m = (ms / 60_000).toInt()
    return if (m >= 60) stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_hours_minutes, m / 60, m % 60)
    else stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_minutes, m)
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, bottom = 8.dp))
}

/** A recently played album / playlist / … : tap opens it, a long press offers play, shuffle and the rest. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentCard(item: RecentPlay, onOpen: () -> Unit, onLongClick: () -> Unit) {
    val metrics = LocalSwanMetrics.current
    val shape = if (item.context.kind == PlayContextKind.ARTIST) metrics.artistShape else RoundedCornerShape(metrics.cardRadius * 0.6f)
    Column(
        Modifier.width(150.dp).clip(RoundedCornerShape(metrics.cardRadius * 0.6f)).combinedClickable(onClick = onOpen, onLongClick = onLongClick).padding(6.dp),
    ) {
        CoverImage(item.cover, item.title, shape, Modifier.fillMaxWidth().aspectRatio(1f), sizePx = 420)
        Spacer(Modifier.height(8.dp))
        Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val kind = stringResource(
            when (item.context.kind) {
                PlayContextKind.ALBUM -> R.string.home_kind_album
                PlayContextKind.ARTIST -> R.string.home_kind_artist
                PlayContextKind.PLAYLIST -> R.string.home_kind_playlist
                PlayContextKind.GENRE -> R.string.home_kind_genre
                PlayContextKind.FOLDER -> R.string.home_kind_folder
            },
        )
        val detail = item.subtitle ?: pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, item.songCount, item.songCount)
        Text(
            "$kind · $detail", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

private class Shortcut(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** Four equal shortcuts in one row, all in the theme's tonal colors so they sit quietly under the cover-tinted card. */
@Composable
private fun Shortcuts(items: List<Shortcut>) {
    val metrics = LocalSwanMetrics.current
    val style = metrics.style
    val container = when (style) {
        SwanStyle.EXPRESSIVE -> MaterialTheme.colorScheme.secondaryContainer
        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainer
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    }
    val iconTint = if (style == SwanStyle.EXPRESSIVE) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items.forEach { item ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(metrics.cardRadius * 0.7f)).clickable(onClick = item.onClick).padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(metrics.cardRadius * 0.7f)).background(container),
                    contentAlignment = Alignment.Center,
                ) { Icon(item.icon, null, tint = iconTint, modifier = Modifier.size(26.dp)) }
                Spacer(Modifier.height(6.dp))
                Text(item.label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private const val SECTIONS = 5
private const val SECTIONS_WAIT_MS = 2_500L

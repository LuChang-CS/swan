package com.luchangcs.swan.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.StatsRange
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.designsystem.component.AlbumCard
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.SongRow
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.model.Album
import com.luchangcs.swan.core.model.AlbumSort
import com.luchangcs.swan.core.model.AlbumSortField
import com.luchangcs.swan.core.model.Artist
import com.luchangcs.swan.core.model.ArtistSort
import com.luchangcs.swan.core.model.ArtistSortField
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.SortDirection
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.PlayerController
import com.luchangcs.swan.core.playback.PlayerState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val player: PlayerController,
    stats: StatsRepository,
) : ViewModel() {
    init {
        player.connect()
    }

    val playerState: StateFlow<PlayerState> = player.state
    val songCount = library.songCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val newAlbums: StateFlow<List<Album>> = library.albums(AlbumSort(AlbumSortField.DATE_ADDED, SortDirection.DESCENDING))
        .map { it.take(12) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val topArtists: StateFlow<List<Artist>> = library.artists(sort = ArtistSort(ArtistSortField.SONG_COUNT, SortDirection.DESCENDING))
        .map { it.filter { a -> a.name != "<unknown>" }.take(12) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val mostPlayed: StateFlow<List<Song>> = library.mostPlayed(5).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val rediscover: StateFlow<List<Song>> = library.neverPlayed().map { it.shuffled(java.util.Random(LocalDate.now().toEpochDay())).take(5) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favoriteCount = library.favorites().map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val todayMs: StateFlow<Long> = stats.summary(StatsRange.WEEK).map { s -> s.daily[LocalDate.now()] ?: 0L }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0L)
    val currentId = player.state.map { it.current?.id }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun togglePlay() = player.togglePlay()
    fun play(songs: List<Song>, index: Int) = player.play(songs, index)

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
)

@Composable
fun HomeScreen(viewModel: HomeViewModel, nav: HomeNav, contentPadding: PaddingValues) {
    val player by viewModel.playerState.collectAsStateWithLifecycle()
    val count by viewModel.songCount.collectAsStateWithLifecycle()
    val albums by viewModel.newAlbums.collectAsStateWithLifecycle()
    val artists by viewModel.topArtists.collectAsStateWithLifecycle()
    val most by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val rediscover by viewModel.rediscover.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteCount.collectAsStateWithLifecycle()
    val today by viewModel.todayMs.collectAsStateWithLifecycle()
    val current by viewModel.currentId.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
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
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Text(
                        if (today > 60_000) stringResource(R.string.home_today, durationText(today)) else pluralStringResource(R.plurals.home_summary, count, count),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = nav.openSettings) { Icon(Icons.Rounded.Settings, null) }
            }
        }
        player.current?.let { song -> item { ContinueCard(song, player.isPlaying, viewModel::togglePlay, nav.openPlayer) } }
        item {
            QuickTiles(
                listOf(
                    Tile(Icons.Rounded.Favorite, stringResource(R.string.home_favorites), pluralStringResource(com.luchangcs.swan.core.designsystem.R.plurals.ds_songs, favorites, favorites), Color(0xFFE5487D)) { nav.openCollection("favorites") },
                    Tile(Icons.Rounded.History, stringResource(R.string.home_recent), "", Color(0xFF3B82F6)) { nav.openCollection("recent") },
                    Tile(Icons.Rounded.LibraryAdd, stringResource(R.string.home_added), "", Color(0xFF10B981)) { nav.openCollection("added") },
                    Tile(Icons.Rounded.Shuffle, stringResource(R.string.home_shuffle), stringResource(R.string.home_all_songs), Color(0xFFF59E0B)) { viewModel.shuffleAll() },
                ),
            )
        }
        if (albums.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.home_new_albums))
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                items(albums, key = { it.id }) { a -> AlbumCard(a, onClick = { nav.openAlbum(a.id) }, modifier = Modifier.width(150.dp)) }
            }
        }
        if (artists.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.home_top_artists))
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(artists, key = { it.id }) { a ->
                    Column(Modifier.width(84.dp).clickable { nav.openArtist(a.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        CoverImage(a.cover, a.name, CircleShape, Modifier.size(80.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(a.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (most.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.home_most_played))
            Column { most.forEachIndexed { i, s -> SongRow(s, s.id == current, onClick = { viewModel.play(most, i) }, onMore = {}, trailingEndPadding = false) } }
        }
        if (rediscover.isNotEmpty()) item {
            SectionTitle(stringResource(R.string.home_rediscover))
            Column { rediscover.forEachIndexed { i, s -> SongRow(s, s.id == current, onClick = { viewModel.play(rediscover, i) }, onMore = {}, trailingEndPadding = false) } }
        }
        if (count == 0) item {
            Text(stringResource(R.string.home_empty), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
        }
    }
}

private fun durationText(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, bottom = 8.dp))
}

@Composable
private fun ContinueCard(song: Song, playing: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    val metrics = LocalSwanMetrics.current
    val colors = LocalCoverColors.current
    val style = metrics.style
    val vivid = style == SwanStyle.VIVID
    val bg: Brush = when (style) {
        SwanStyle.EXPRESSIVE -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer))
        SwanStyle.MINIMAL -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.surfaceContainer))
        SwanStyle.VIVID -> {
            val a = colors?.darkMuted ?: Color(0xFF2A2440)
            Brush.linearGradient(listOf(a, lerp(a, colors?.vibrant ?: Color(0xFF6750F5), 0.6f)))
        }
    }
    val content = if (vivid) Color.White else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(metrics.cardRadius)).background(bg).clickable(onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(song.artwork, song.album ?: song.title, RoundedCornerShape(metrics.cardRadius - 8.dp), Modifier.size(112.dp), sizePx = 400)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.home_continue), style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.7f))
            Spacer(Modifier.height(4.dp))
            Text(song.title, style = MaterialTheme.typography.titleLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.75f), maxLines = 1)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(44.dp).clip(if (style == SwanStyle.MINIMAL) CircleShape else RoundedCornerShape(16.dp))
                        .background(if (vivid) Color.White else MaterialTheme.colorScheme.primary).clickable(onClick = onToggle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = if (vivid) Color.Black else MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

private class Tile(val icon: ImageVector, val title: String, val sub: String, val accent: Color, val onClick: () -> Unit)

@Composable
private fun QuickTiles(tiles: List<Tile>) {
    val metrics = LocalSwanMetrics.current
    val style = metrics.style
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    val bg = when (style) {
                        SwanStyle.EXPRESSIVE -> t.accent.copy(alpha = 0.14f)
                        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainer
                        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                    }
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(metrics.cardRadius * 0.7f)).background(bg).clickable(onClick = t.onClick).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(38.dp).clip(if (style == SwanStyle.EXPRESSIVE) RoundedCornerShape(12.dp) else CircleShape)
                                .background(if (style == SwanStyle.MINIMAL) Color.Transparent else t.accent),
                            contentAlignment = Alignment.Center,
                        ) { Icon(t.icon, null, tint = if (style == SwanStyle.MINIMAL) t.accent else Color.White, modifier = Modifier.size(22.dp)) }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(t.title, style = MaterialTheme.typography.titleSmall)
                            if (t.sub.isNotEmpty()) Text(t.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

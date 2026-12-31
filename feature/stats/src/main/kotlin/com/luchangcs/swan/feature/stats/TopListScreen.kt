package com.luchangcs.swan.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.repository.RankedItem
import com.luchangcs.swan.core.designsystem.component.EmptyState
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork

/** What a top list ranks. */
enum class TopKind { SONGS, ARTISTS, ALBUMS }

private val Limits = listOf(10, 100, 500, 1000, Int.MAX_VALUE)

/** The full ranking behind a Stats "most played" card, for the selected range. */
@Composable
fun TopListScreen(
    viewModel: StatsViewModel,
    initialKind: TopKind,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (Long) -> Unit,
) {
    val range by viewModel.range.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val songs by viewModel.songIndex.collectAsStateWithLifecycle()
    val artistImage by viewModel.artistImage.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    var limit by rememberSaveable { mutableStateOf(100) }
    var infoFor by remember { mutableStateOf<Song?>(null) }
    infoFor?.let { song ->
        val songStats by remember(song.id) { viewModel.songStats(song.id) }.collectAsStateWithLifecycle(null)
        val lists by remember(song.id) { viewModel.songPlaylists(song.id) }.collectAsStateWithLifecycle(null)
        com.luchangcs.swan.core.designsystem.component.SongInfoSheet(song, songStats, lists, onDismiss = { infoFor = null })
    }
    val all: List<RankedItem> = when (kind) {
        TopKind.SONGS -> summary?.topSongs
        TopKind.ARTISTS -> summary?.topArtists
        TopKind.ALBUMS -> summary?.topAlbums
    }.orEmpty()
    val shown = all.take(limit)
    val max = all.firstOrNull()?.plays?.coerceAtLeast(1) ?: 1

    Column(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_back)) }
            Text(
                stringResource(
                    when (kind) {
                        TopKind.SONGS -> R.string.stats_top_songs
                        TopKind.ARTISTS -> R.string.stats_top_artists
                        TopKind.ALBUMS -> R.string.stats_top_albums
                    },
                ),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            val playable = if (kind == TopKind.SONGS) shown.mapNotNull { it.songId?.let(songs::get) } else emptyList()
            if (playable.isNotEmpty()) {
                FilledTonalButton(onClick = { viewModel.play(playable) }) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                    Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_play), Modifier.padding(start = 4.dp))
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                    RangeSelector(range) { viewModel.range.value = it }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TopKind.entries.forEach { k ->
                            FilterChip(
                                selected = k == kind, onClick = { kind = k },
                                label = {
                                    Text(
                                        stringResource(
                                            when (k) {
                                                TopKind.SONGS -> R.string.stats_kind_songs
                                                TopKind.ARTISTS -> R.string.stats_kind_artists
                                                TopKind.ALBUMS -> R.string.stats_kind_albums
                                            },
                                        ),
                                    )
                                },
                            )
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Limits.forEach { n ->
                            FilterChip(
                                selected = n == limit, onClick = { limit = n },
                                label = { Text(if (n == Int.MAX_VALUE) stringResource(R.string.stats_top_full) else "Top $n") },
                            )
                        }
                    }
                    if (all.isNotEmpty()) {
                        Text(
                            stringResource(R.string.stats_top_count, shown.size, all.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (summary != null && all.isEmpty()) {
                item(key = "empty") {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(top = 48.dp)) {
                        EmptyState(androidx.compose.material.icons.Icons.Rounded.PlayArrow, stringResource(R.string.stats_empty_title), stringResource(R.string.stats_empty_message))
                    }
                }
            }
            val rankWidth = (shown.size.toString().length * 10 + 4).dp
            itemsIndexed(shown, key = { _, it -> it.key }) { i, t ->
                val song = t.songId?.let(songs::get)
                val cover = (if (kind == TopKind.ARTISTS) artistImage(t.title) else null) ?: song?.artwork
                RankRow(i + 1, t.title, if (kind == TopKind.ARTISTS) null else t.subtitle, cover, t.plays, max, circle = kind == TopKind.ARTISTS, rankWidth = rankWidth) {
                    when (kind) {
                        TopKind.SONGS -> song?.let { infoFor = it }
                        TopKind.ARTISTS -> onOpenArtist(t.title)
                        TopKind.ALBUMS -> song?.albumId?.let(onOpenAlbum)
                    }
                }
            }
        }
    }
}

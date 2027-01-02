package com.luchangcs.swan.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.playlist.PlaylistRepository
import com.luchangcs.swan.core.data.repository.Achievement
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.RankedItem
import com.luchangcs.swan.core.data.repository.StatsRange
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.data.repository.StatsSummary
import com.luchangcs.swan.core.data.repository.WrappedPeriod
import com.luchangcs.swan.core.data.repository.WrappedPeriods
import com.luchangcs.swan.core.data.settings.SettingsRepository
import com.luchangcs.swan.core.data.settings.StatsModule
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.EmptyState
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.SongInfoSheet
import com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu
import com.luchangcs.swan.core.designsystem.component.SwanMenuItem
import com.luchangcs.swan.core.designsystem.component.TabTitle
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.flatColor
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import com.luchangcs.swan.core.playback.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlin.math.roundToInt

data class LibraryProfile(
    val songs: Int = 0,
    val albums: Int = 0,
    val totalMs: Long = 0,
    val formats: List<Pair<String, Int>> = emptyList(),
    val hiRes: Int = 0,
    val lossless: Int = 0,
    val lossy: Int = 0,
    val decades: List<Pair<String, Int>> = emptyList(),
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    private val stats: StatsRepository,
    library: LibraryRepository,
    private val player: PlayerController,
    savedState: SavedStateHandle,
    private val playlists: PlaylistRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val ui: StateFlow<UiSettings> = settings.uiState(viewModelScope)

    fun setStatsLayout(order: List<StatsModule>, hidden: Set<StatsModule>) =
        viewModelScope.launch { settings.updateUi { it.copy(statsOrder = order, statsHidden = hidden) } }

    fun songStats(songId: Long) = stats.songStats(songId)
    fun songPlaylists(songId: Long) = playlists.playlistNamesContaining(songId)

    val achievements: StateFlow<List<Achievement>> = stats.achievements()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // A top list opens on the range the Stats page was showing.
    val range = MutableStateFlow(savedState.get<String>("range")?.let { r -> StatsRange.entries.firstOrNull { it.name == r } } ?: StatsRange.MONTH)

    fun play(songs: List<Song>) = player.play(songs, 0)

    fun clearHistory(range: StatsRange) = viewModelScope.launch { stats.clearHistory(range) }
    val wrappedPeriods: StateFlow<WrappedPeriods> = stats.wrappedPeriods().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WrappedPeriods())
    val summary: StateFlow<StatsSummary?> = range.flatMapLatest { stats.summary(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val songs = library.songs().map { list -> list.map { it.song } }
    val songIndex: StateFlow<Map<Long, Song>> = songs.map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The picture each artist shows elsewhere in the app, by name. */
    val artistImage: StateFlow<(String) -> ArtworkRef?> = library.artistCoverLookup
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000)) { _ -> null }

    val profile: StateFlow<LibraryProfile> = combine(songs, library.albums()) { list, albums ->
        LibraryProfile(
            songs = list.size,
            albums = albums.size,
            totalMs = list.sumOf { it.durationMs },
            formats = list.groupingBy { it.format }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
            hiRes = list.count { it.lossless && ((it.sampleRate ?: 0) > 48_000 || (it.bitDepth ?: 0) > 16) },
            lossless = list.count { it.lossless && (it.sampleRate ?: 0) <= 48_000 && (it.bitDepth ?: 16) <= 16 },
            lossy = list.count { !it.lossless },
            decades = list.mapNotNull { it.year }.filter { it in 1900..2100 }.groupingBy { "${it / 10 * 10}s" }.eachCount().entries.sortedBy { it.key }.map { it.key to it.value },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryProfile())
}

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    contentPadding: PaddingValues,
    onOpenArtist: (String) -> Unit = {},
    /** A year or month in review, [Int] periods back from the current one. */
    onOpenWrapped: (WrappedPeriod, Int) -> Unit = { _, _ -> },
    /** Every year and month in review there is. */
    onOpenWrappedArchive: () -> Unit = {},
    onOpenAchievements: () -> Unit = {},
    onOpenTop: (TopKind, StatsRange) -> Unit = { _, _ -> },
    onOpenAlbum: (Long) -> Unit = {},
) {
    val achievements by viewModel.achievements.collectAsStateWithLifecycle()
    val range by viewModel.range.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val songs by viewModel.songIndex.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val artistImage by viewModel.artistImage.collectAsStateWithLifecycle()
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val wrappedPeriods by viewModel.wrappedPeriods.collectAsStateWithLifecycle()
    val modules = ui.statsModules.filter { it !in ui.statsHidden }
    var editing by remember { mutableStateOf(false) }
    if (editing) StatsLayoutSheet(ui.statsModules, ui.statsHidden, onChange = viewModel::setStatsLayout, onDismiss = { editing = false })
    val style = LocalSwanMetrics.current.style
    fun cover(item: RankedItem): ArtworkRef? = item.songId?.let { songs[it] }?.artwork
    // Tapping a top song shows its own listening history.
    var infoFor by remember { mutableStateOf<Song?>(null) }
    infoFor?.let { song ->
        val songStats by remember(song.id) { viewModel.songStats(song.id) }.collectAsStateWithLifecycle(null)
        val lists by remember(song.id) { viewModel.songPlaylists(song.id) }.collectAsStateWithLifecycle(null)
        SongInfoSheet(song, songStats, lists, onDismiss = { infoFor = null })
    }

    LazyColumn(
        Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars()),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                // The title of every tab, reaching over the list's side padding so its menu sits where theirs does.
                TabTitle(stringResource(R.string.stats_title), Modifier.acrossListPadding(16.dp)) {
                    StatsMenu(range, onClear = viewModel::clearHistory, onCustomize = { editing = true })
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.padding(start = 4.dp)) { RangeSelector(range) { viewModel.range.value = it } }
            }
        }
        val s = summary
        if (s == null || s.isEmpty) {
            item { Box(Modifier.height(320.dp)) { EmptyState(Icons.Rounded.BarChart, stringResource(R.string.stats_empty_title), stringResource(R.string.stats_empty_message)) } }
            if (StatsModule.LIBRARY in modules) item { LibraryCard(profile, style) }
            return@LazyColumn
        }
        // The cards in the order (and selection) the user chose.
        modules.forEach { module ->
            when (module) {
                StatsModule.OVERVIEW -> {
                    item(key = "overview") { HeroCard(s, style) }
                    item(key = "overview-plays") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MiniStat(Icons.Rounded.Headphones, "%,d".format(s.playCount), stringResource(R.string.stats_plays), Color(0xFF3B82F6), style, Modifier.weight(1f)) { onOpenTop(TopKind.SONGS, range) }
                            MiniStat(Icons.Rounded.LocalFireDepartment, "${s.currentStreakDays}", stringResource(R.string.stats_streak), Color(0xFFF97316), style, Modifier.weight(1f))
                        }
                    }
                    item(key = "overview-counts") {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MiniStat(Icons.Rounded.Album, "${s.distinctSongs}", stringResource(R.string.stats_songs), Color(0xFF10B981), style, Modifier.weight(1f)) { onOpenTop(TopKind.SONGS, range) }
                            MiniStat(Icons.Rounded.Person, "${s.distinctArtists}", stringResource(R.string.stats_artists), Color(0xFFE5487D), style, Modifier.weight(1f)) { onOpenTop(TopKind.ARTISTS, range) }
                        }
                    }
                }
                StatsModule.WRAPPED -> item(key = "wrapped") { WrappedCards(wrappedPeriods, style, onOpenWrapped, onOpenWrappedArchive) }
                StatsModule.ACHIEVEMENTS -> if (achievements.isNotEmpty()) item(key = "achievements") { AchievementsPreview(achievements, style, onOpenAchievements) }
                StatsModule.INSIGHTS -> item(key = "insights") { InsightsCard(s.insights, style) }
                StatsModule.CALENDAR -> item(key = "calendar") { Card(style, stringResource(R.string.stats_calendar), stringResource(R.string.stats_calendar_sub)) { Heatmap(s.daily) } }
                StatsModule.TOP_ARTISTS -> if (s.topArtists.isNotEmpty()) item(key = "artists") {
                    Card(style, stringResource(R.string.stats_top_artists), null, onMore = { onOpenTop(TopKind.ARTISTS, range) }) {
                        val max = s.topArtists.first().plays.coerceAtLeast(1)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            s.topArtists.take(5).forEachIndexed { i, a -> RankRow(i + 1, a.title, null, artistImage(a.title) ?: cover(a), a.plays, max, circle = true) { onOpenArtist(a.title) } }
                        }
                    }
                }
                StatsModule.TOP_SONGS -> if (s.topSongs.isNotEmpty()) item(key = "songs") {
                    Card(style, stringResource(R.string.stats_top_songs), null, onMore = { onOpenTop(TopKind.SONGS, range) }) {
                        val max = s.topSongs.first().plays.coerceAtLeast(1)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            s.topSongs.take(5).forEachIndexed { i, t ->
                                RankRow(i + 1, t.title, t.subtitle, cover(t), t.plays, max, circle = false) { t.songId?.let { songs[it] }?.let { infoFor = it } }
                            }
                        }
                    }
                }
                StatsModule.TOP_ALBUMS -> if (s.topAlbums.isNotEmpty()) item(key = "albums") {
                    Card(style, stringResource(R.string.stats_top_albums), null, onMore = { onOpenTop(TopKind.ALBUMS, range) }) {
                        val max = s.topAlbums.first().plays.coerceAtLeast(1)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            s.topAlbums.take(5).forEachIndexed { i, t -> RankRow(i + 1, t.title, t.subtitle, cover(t), t.plays, max, circle = false) { t.songId?.let { songs[it] }?.albumId?.let(onOpenAlbum) } }
                        }
                    }
                }
                StatsModule.HOURS -> item(key = "hours") {
                    val peak = s.hourly.indices.maxByOrNull { s.hourly[it] } ?: 21
                    Card(style, stringResource(R.string.stats_hours), stringResource(R.string.stats_peak_hour, peak)) { HourBars(s.hourly, peak) }
                }
                StatsModule.LIBRARY -> item(key = "library") { LibraryCard(profile, style) }
            }
        }
        if (modules.isEmpty()) item {
            TextButton(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.stats_customize)) }
        }
    }
}

@Composable
internal fun RangeSelector(selected: StatsRange, onSelect: (StatsRange) -> Unit) {
    val ranges = listOf(StatsRange.WEEK to R.string.stats_week, StatsRange.MONTH to R.string.stats_month, StatsRange.YEAR to R.string.stats_year, StatsRange.ALL to R.string.stats_all)
    // Scrolls instead of squeezing a label away on narrow screens or with large fonts.
    Row(Modifier.horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp)) {
        ranges.forEach { (r, label) ->
            val sel = r == selected
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable { onSelect(r) }.padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun HeroCard(s: StatsSummary, style: SwanStyle) {
    val metrics = LocalSwanMetrics.current
    val colors = LocalCoverColors.current
    val stops = when (style) {
        SwanStyle.MINIMAL -> listOf(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.surfaceContainer)
        SwanStyle.EXPRESSIVE -> listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
        SwanStyle.VIVID -> listOf(colors?.darkDeep ?: Color(0xFF2A2440), colors?.vibrantDeep ?: Color(0xFF6750F5))
    }
    val bg = if (metrics.gradients) Brush.linearGradient(stops) else SolidColor(flatColor(stops, if (style == SwanStyle.EXPRESSIVE) 0f else 0.5f))
    val content = if (style == SwanStyle.MINIMAL) MaterialTheme.colorScheme.onSurface else Color.White
    val minutes = s.totalPlayedMs / 60_000
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(metrics.cardRadius)).background(bg).padding(20.dp)) {
        Text(stringResource(R.string.stats_listening_time), style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.75f))
        Text(stringResource(R.string.stats_hours_minutes, (minutes / 60).toInt(), (minutes % 60).toInt()), style = MaterialTheme.typography.displaySmall, color = content)
        if (s.previousPeriodPlayedMs > 0) {
            val pct = ((s.totalPlayedMs - s.previousPeriodPlayedMs) * 100 / s.previousPeriodPlayedMs).toInt()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (pct >= 0) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown, null, tint = content, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (pct >= 0) stringResource(R.string.stats_vs_previous_up, pct) else stringResource(R.string.stats_vs_previous_down, -pct),
                    style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.85f),
                )
            }
        }
        Text(stringResource(R.string.stats_skip_rate, (s.skipRate * 100).roundToInt()), style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.7f))
    }
}

@Composable
private fun MiniStat(icon: ImageVector, value: String, label: String, accent: Color, style: SwanStyle, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val metrics = LocalSwanMetrics.current
    val bg = when (style) {
        SwanStyle.EXPRESSIVE -> accent.copy(alpha = 0.13f)
        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainer
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    }
    Column(
        modifier.clip(RoundedCornerShape(metrics.cardRadius * 0.75f)).background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = accent)
            Spacer(Modifier.weight(1f))
            // Cards that open a top list show it like the "Top …" headers do.
            if (onClick != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Card(style: SwanStyle, title: String, subtitle: String?, onMore: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val metrics = LocalSwanMetrics.current
    val bg = when (style) {
        SwanStyle.EXPRESSIVE -> MaterialTheme.colorScheme.surfaceContainerLow
        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainerLow
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(metrics.cardRadius)).background(bg).padding(18.dp)) {
        Row(
            if (onMore != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onMore) else Modifier,
            verticalAlignment = if (onMore != null) Alignment.CenterVertically else Alignment.Bottom,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (onMore != null) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.stats_top_more),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun Heatmap(daily: Map<LocalDate, Long>) {
    val primary = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val weeks = 26
    val today = remember { LocalDate.now() }
    val start = remember(today) { today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong()) }
    val max = (daily.values.maxOrNull() ?: 1L).coerceAtLeast(1L)
    Canvas(Modifier.fillMaxWidth().height(118.dp)) {
        val gap = 3.dp.toPx()
        val cell = minOf((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
        for (w in 0 until weeks) for (d in 0 until 7) {
            val date = start.plusDays((w * 7 + d).toLong())
            if (date.isAfter(today)) continue
            val v = daily[date] ?: 0L
            val intensity = if (v == 0L) 0f else 0.25f + 0.75f * (v.toFloat() / max)
            drawRoundRect(
                color = if (v == 0L) empty else primary.copy(alpha = intensity.coerceIn(0.25f, 1f)),
                topLeft = Offset(w * (cell + gap), d * (cell + gap)),
                size = Size(cell, cell),
                cornerRadius = CornerRadius(cell * 0.28f),
            )
        }
    }
}

@Composable
private fun HourBars(hourly: LongArray, peak: Int) {
    val primary = MaterialTheme.colorScheme.primary
    val muted = primary.copy(alpha = 0.28f)
    val max = (hourly.maxOrNull() ?: 1L).coerceAtLeast(1L)
    Column {
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val gap = 4.dp.toPx()
            val w = (size.width - gap * 23) / 24
            for (h in 0 until 24) {
                val bh = (size.height * hourly[h] / max).coerceAtLeast(4.dp.toPx())
                drawRoundRect(if (h == peak) primary else muted, Offset(h * (w + gap), size.height - bh), Size(w, bh), CornerRadius(w / 2))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0", "6", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
internal fun RankRow(
    rank: Int, title: String, subtitle: String?, cover: ArtworkRef?, plays: Int, max: Int, circle: Boolean,
    rankWidth: Dp = 22.dp, onClick: () -> Unit,
) {
    val metrics = LocalSwanMetrics.current
    Row(Modifier.clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false, modifier = Modifier.width(rankWidth))
        CoverImage(cover, title, if (circle) CircleShape else RoundedCornerShape(metrics.listCoverRadius), Modifier.size(44.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                Box(Modifier.fillMaxWidth(plays.toFloat() / max).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(pluralStringResource(R.plurals.stats_plays_count, plays, plays), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LibraryCard(p: LibraryProfile, style: SwanStyle) {
    val hours = p.totalMs / 3_600_000
    Card(style, stringResource(R.string.stats_library), stringResource(R.string.stats_library_summary, p.songs, p.albums, "${hours}h")) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.stats_quality), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StackedBar(
                listOf(
                    Triple(stringResource(R.string.stats_hires), p.hiRes, Color(0xFFF59E0B)),
                    Triple(stringResource(R.string.stats_lossless), p.lossless, MaterialTheme.colorScheme.primary),
                    Triple(stringResource(R.string.stats_lossy), p.lossy, MaterialTheme.colorScheme.outline),
                ),
            )
            Text(stringResource(R.string.stats_formats), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val palette = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, Color(0xFF10B981), Color(0xFF3B82F6), Color(0xFFF97316))
            StackedBar(p.formats.take(5).mapIndexed { i, (f, n) -> Triple(f, n, palette[i % palette.size]) })
            if (p.decades.isNotEmpty()) {
                Text(stringResource(R.string.stats_decades), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val maxDecade = p.decades.maxOf { it.second }.coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(90.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    p.decades.forEach { (d, n) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.fillMaxWidth().height((60f * n / maxDecade).dp.coerceAtLeast(4.dp)).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)))
                            Text(d.removeSuffix("s").takeLast(2) + "s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StackedBar(parts: List<Triple<String, Int, Color>>) {
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    Column {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape)) {
            parts.filter { it.second > 0 }.forEach { (_, n, c) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(c)) }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            parts.filter { it.second > 0 }.forEach { (label, n, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                    Spacer(Modifier.width(4.dp))
                    Text("$label ${n * 100 / total}%", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

/** ⋮ menu of the Stats title: forget the listening history of the range on screen, after confirming. */
@Composable
private fun StatsMenu(range: StatsRange, onClear: (StatsRange) -> Unit, onCustomize: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val period = stringResource(
        when (range) {
            StatsRange.WEEK -> R.string.stats_range_week_name
            StatsRange.MONTH -> R.string.stats_range_month_name
            StatsRange.YEAR -> R.string.stats_range_year_name
            StatsRange.ALL -> R.string.stats_range_all_name
        },
    )
    Box {
        IconButton(onClick = { menu = true }) {
            Icon(Icons.Rounded.MoreVert, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_more))
        }
        SwanDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            SwanMenuItem(
                text = { Text(stringResource(R.string.stats_customize)) },
                leadingIcon = { Icon(Icons.Rounded.Tune, null) },
                onClick = { menu = false; onCustomize() },
            )
            SwanMenuItem(
                text = { Text(stringResource(R.string.stats_clear_menu, period)) },
                leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) },
                onClick = { menu = false; confirm = true },
            )
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.stats_clear_title, period)) },
            text = { Text(stringResource(R.string.stats_clear_message)) },
            confirmButton = {
                TextButton(onClick = { confirm = false; onClear(range) }) {
                    Text(stringResource(R.string.stats_clear_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_cancel)) } },
        )
    }
}

/** Which Stats cards show, and in what order: a switch and up / down buttons per card. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatsLayoutSheet(modules: List<StatsModule>, hidden: Set<StatsModule>, onChange: (List<StatsModule>, Set<StatsModule>) -> Unit, onDismiss: () -> Unit) {
    var order by remember { mutableStateOf(modules) }
    var off by remember { mutableStateOf(hidden) }
    fun save() = onChange(order, off)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.stats_customize), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { order = StatsModule.entries; off = emptySet(); save() }) { Text(stringResource(R.string.stats_customize_reset)) }
            }
            order.forEachIndexed { i, m ->
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = m !in off, onCheckedChange = { on -> off = if (on) off - m else off + m; save() })
                    Text(stringResource(statsModuleLabel(m)), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 16.dp))
                    IconButton(enabled = i > 0, onClick = { order = order.toMutableList().also { it.add(i - 1, it.removeAt(i)) }; save() }) {
                        Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.stats_move_up))
                    }
                    IconButton(enabled = i < order.lastIndex, onClick = { order = order.toMutableList().also { it.add(i + 1, it.removeAt(i)) }; save() }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.stats_move_down))
                    }
                }
            }
        }
    }
}

private fun statsModuleLabel(m: StatsModule): Int = when (m) {
    StatsModule.OVERVIEW -> R.string.stats_module_overview
    StatsModule.WRAPPED -> R.string.stats_module_wrapped
    StatsModule.ACHIEVEMENTS -> R.string.stats_module_achievements
    StatsModule.INSIGHTS -> R.string.stats_insights
    StatsModule.CALENDAR -> R.string.stats_calendar
    StatsModule.TOP_ARTISTS -> R.string.stats_top_artists
    StatsModule.TOP_SONGS -> R.string.stats_top_songs
    StatsModule.TOP_ALBUMS -> R.string.stats_top_albums
    StatsModule.HOURS -> R.string.stats_hours
    StatsModule.LIBRARY -> R.string.stats_library
}

/**
 * The year and month in review, and the way to every earlier one. Early in a year (or a month) the one just over is
 * offered, as the new one has hardly begun.
 */
@Composable
private fun WrappedCards(periods: WrappedPeriods, style: SwanStyle, onOpen: (WrappedPeriod, Int) -> Unit, onArchive: () -> Unit) {
    val today = LocalDate.now()
    val yearOffset = periods.featuredOffset(WrappedPeriod.YEAR, today)
    val monthOffset = periods.featuredOffset(WrappedPeriod.MONTH, today)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // As tall as each other, whichever title wraps.
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WrappedBanner(
                stringResource(R.string.stats_wrapped_year, (today.year - yearOffset).toString()), stringResource(R.string.stats_wrapped_sub),
                listOf(Color(0xFF6750F5), Color(0xFFE5487D)), onClick = { onOpen(WrappedPeriod.YEAR, yearOffset) }, modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            WrappedBanner(
                stringResource(if (monthOffset == 1) R.string.stats_wrapped_last_month else R.string.stats_wrapped_month), stringResource(R.string.stats_wrapped_sub),
                listOf(Color(0xFF0EA5E9), Color(0xFF10B981)), onClick = { onOpen(WrappedPeriod.MONTH, monthOffset) }, modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        if (periods.months.isNotEmpty()) {
            MiniStatRow(Icons.Rounded.History, stringResource(R.string.stats_wrapped_past), stringResource(R.string.stats_wrapped_past_sub), style, onArchive)
        }
    }
}

/** A one-line card that opens a page, in the look of the small stat cards. */
@Composable
private fun MiniStatRow(icon: ImageVector, title: String, subtitle: String, style: SwanStyle, onClick: () -> Unit) {
    val bg = when (style) {
        SwanStyle.EXPRESSIVE, SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainerLow
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(LocalSwanMetrics.current.cardRadius * 0.75f)).background(bg).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Lays this out [padding] wider on both sides, over the side padding of the list it's in. */
private fun Modifier.acrossListPadding(padding: Dp): Modifier = layout { measurable, constraints ->
    val extra = (padding * 2).roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}

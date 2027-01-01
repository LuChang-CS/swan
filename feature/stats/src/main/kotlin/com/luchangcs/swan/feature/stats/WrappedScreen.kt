package com.luchangcs.swan.feature.stats

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.luchangcs.swan.core.data.repository.LibraryRepository
import com.luchangcs.swan.core.data.repository.ListenerType
import com.luchangcs.swan.core.data.repository.RankedItem
import com.luchangcs.swan.core.data.repository.StatsRepository
import com.luchangcs.swan.core.data.repository.Wrapped
import com.luchangcs.swan.core.data.repository.WrappedPeriod
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.captureInto
import com.luchangcs.swan.core.designsystem.component.rememberCaptureLayer
import com.luchangcs.swan.core.designsystem.component.rememberCoverColors
import com.luchangcs.swan.core.designsystem.component.shareImage
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.model.ArtworkRef
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class WrappedViewModel @Inject constructor(stats: StatsRepository, library: LibraryRepository, savedState: SavedStateHandle) : ViewModel() {
    val period: WrappedPeriod = runCatching { WrappedPeriod.valueOf(savedState.get<String>("period") ?: "YEAR") }.getOrDefault(WrappedPeriod.YEAR)
    /** How many years or months back from the current one. */
    private val offset: Int = savedState.get<Int>("offset") ?: 0
    val wrapped: StateFlow<Wrapped?> = stats.wrapped(period, offset).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val songs: StateFlow<Map<Long, Song>> = library.songs().map { l -> l.associate { it.song.id to it.song } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    private val library = library

    suspend fun artistCover(name: String): ArtworkRef? = library.artistCoverLookup.first()(name)
}

/** Story-style year / month in review: tap or swipe through the pages, share the summary card. */
@Composable
fun WrappedScreen(viewModel: WrappedViewModel, onClose: () -> Unit) {
    val wrapped by viewModel.wrapped.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    // Dark story background: light status bar icons while this screen is shown.
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val before = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) controller.isAppearanceLightStatusBars = before }
    }
    val w = wrapped
    if (w == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFF14121C)))
        return
    }
    fun cover(item: RankedItem?): ArtworkRef? = item?.songId?.let { songs[it] }?.artwork
    val heroCover = cover(w.topSongs.firstOrNull())
    val coverColors = rememberCoverColors(heroCover)
    val c1 = coverColors?.vibrantDeep ?: Color(0xFF6750F5)
    val c2 = coverColors?.darkDeep ?: Color(0xFF1B1430)
    val title = periodTitle(w)
    if (w.isEmpty) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c2, Color.Black))).windowInsetsPadding(stableStatusBars()), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.wrapped_empty), color = Color.White, style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd)) { Icon(Icons.Rounded.Close, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_close), tint = Color.White) }
        }
        return
    }
    val pages = 6
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()
    val shift = pager.currentPage + pager.currentPageOffsetFraction
    val bgTop = lerp(c1, c2, (shift / (pages - 1)).coerceIn(0f, 1f))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bgTop, c2, Color.Black)))) {
        HorizontalPager(pager, modifier = Modifier.fillMaxSize()) { page ->
            Box(
                Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars()).navigationBarsPadding().padding(top = 56.dp, start = 28.dp, end = 28.dp, bottom = 28.dp)
                    .pointerInput(page) {
                        detectTapGestures { o ->
                            scope.launch {
                                if (o.x > size.width / 3) pager.animateScrollToPage((page + 1).coerceAtMost(pages - 1))
                                else pager.animateScrollToPage((page - 1).coerceAtLeast(0))
                            }
                        }
                    },
            ) {
                when (page) {
                    0 -> IntroPage(w, title)
                    1 -> TopArtistPage(w, viewModel)
                    2 -> TopSongsPage(w, ::cover)
                    3 -> HabitPage(w)
                    4 -> TimelinePage(w)
                    else -> SummaryPage(w, title, heroCover, c1, c2)
                }
            }
        }
        // Story progress segments.
        Row(
            Modifier.windowInsetsPadding(stableStatusBars())
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pages) { i ->
                val fill = (shift - i + 1).coerceIn(0f, 1f)
                Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                    Box(Modifier.fillMaxWidth(fill).height(3.dp).background(Color.White))
                }
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_close), tint = Color.White) }
        }
    }
}

@Composable
private fun periodTitle(w: Wrapped): String = when (w.period) {
    WrappedPeriod.YEAR -> stringResource(R.string.wrapped_year_title, w.label)
    WrappedPeriod.MONTH -> {
        val ym = runCatching { YearMonth.parse(w.label) }.getOrNull()
        val label = ym?.format(DateTimeFormatter.ofPattern(if (Locale.getDefault().language == "zh") "yyyy年M月" else "MMMM yyyy")) ?: w.label
        stringResource(R.string.wrapped_month_title, label)
    }
}

@Composable
private fun CountUp(target: Long, style: TextStyle, format: (Long) -> String = { "%,d".format(it) }) {
    val anim = remember(target) { Animatable(0f) }
    LaunchedEffect(target) { anim.animateTo(1f, tween(1_400)) }
    Text(format((target * anim.value).toLong()), style = style, color = Color.White, fontWeight = FontWeight.Black)
}

@Composable
private fun BoxScope.IntroPage(w: Wrapped, title: String) {
    Column(Modifier.align(Alignment.CenterStart)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.height(24.dp))
        CountUp(w.totalMs / 60_000, MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp))
        Text(stringResource(R.string.wrapped_top_minutes), style = MaterialTheme.typography.titleLarge, color = Color.White)
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.wrapped_intro_sub, w.plays, w.distinctSongs, w.distinctArtists), style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.8f))
        w.firstSong?.let {
            Spacer(Modifier.height(40.dp))
            Text(stringResource(R.string.wrapped_first_song), style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.7f))
            Text("${it.title} · ${it.subtitle.orEmpty()}", style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BoxScope.TopArtistPage(w: Wrapped, viewModel: WrappedViewModel) {
    val artist = w.topArtists.firstOrNull() ?: return
    val cover by produceState<ArtworkRef?>(null, artist.title) { value = viewModel.artistCover(artist.title) }
    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.wrapped_top_artist), style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.height(28.dp))
        CoverImage(cover, artist.title, CircleShape, Modifier.size(220.dp), sizePx = 640)
        Spacer(Modifier.height(24.dp))
        Text(artist.title, style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.wrapped_top_artist_sub, artist.plays, durationText(artist.playedMs)), style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.8f))
        Spacer(Modifier.height(28.dp))
        w.topArtists.drop(1).take(4).forEachIndexed { i, a ->
            Text("${i + 2}. ${a.title}", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BoxScope.TopSongsPage(w: Wrapped, cover: (RankedItem?) -> ArtworkRef?) {
    Column(Modifier.align(Alignment.CenterStart).fillMaxWidth()) {
        Text(stringResource(R.string.wrapped_top_songs), style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        w.topSongs.forEachIndexed { i, s ->
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Black, modifier = Modifier.width(40.dp))
                CoverImage(cover(s), s.title, RoundedCornerShape(12.dp), Modifier.size(if (i == 0) 72.dp else 56.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.subtitle.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("×${s.plays}", style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun listenerType(t: ListenerType) = when (t) {
    ListenerType.NIGHT_OWL -> Triple(Icons.Rounded.Bedtime, R.string.wrapped_type_night, R.string.wrapped_type_night_desc)
    ListenerType.EARLY_BIRD -> Triple(Icons.Rounded.WbSunny, R.string.wrapped_type_morning, R.string.wrapped_type_morning_desc)
    ListenerType.DAYTIME -> Triple(Icons.Rounded.LightMode, R.string.wrapped_type_day, R.string.wrapped_type_day_desc)
    ListenerType.EVENING -> Triple(Icons.Rounded.Nightlight, R.string.wrapped_type_evening, R.string.wrapped_type_evening_desc)
}

@Composable
private fun BoxScope.HabitPage(w: Wrapped) {
    val (icon, title, desc) = listenerType(w.listenerType)
    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(160.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(88.dp))
        }
        Spacer(Modifier.height(28.dp))
        Text(stringResource(title), style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(desc), style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.wrapped_peak, w.peakHour), style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.75f))
        Spacer(Modifier.height(36.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            BigStat(w.activeDays.toString(), stringResource(R.string.wrapped_active_days))
            BigStat(w.longestStreak.toString(), stringResource(R.string.wrapped_streak))
            BigStat(w.newArtists.toString(), stringResource(R.string.wrapped_new_artists))
        }
    }
}

@Composable
private fun BigStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineLarge, color = Color.White, fontWeight = FontWeight.Black)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun BoxScope.TimelinePage(w: Wrapped) {
    Column(Modifier.align(Alignment.CenterStart).fillMaxWidth()) {
        Text(stringResource(R.string.wrapped_timeline), style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(28.dp))
        val max = (w.timeline.maxOrNull() ?: 1L).coerceAtLeast(1L)
        val anim = remember { Animatable(0f) }
        LaunchedEffect(Unit) { anim.animateTo(1f, tween(1_000)) }
        Canvas(Modifier.fillMaxWidth().height(220.dp)) {
            val n = w.timeline.size.coerceAtLeast(1)
            val gap = size.width / n * 0.25f
            val bar = size.width / n - gap
            w.timeline.forEachIndexed { i, v ->
                val h = size.height * (v.toFloat() / max) * anim.value
                drawRoundRect(
                    Color.White.copy(alpha = if (v == max) 1f else 0.55f),
                    topLeft = Offset(i * (bar + gap), size.height - h), size = Size(bar, h.coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(bar / 3, bar / 3),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Text(if (w.period == WrappedPeriod.YEAR) "1" else "1", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            Text(w.timeline.size.toString(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
        }
        w.busiestDay?.let { d ->
            Spacer(Modifier.height(28.dp))
            Text(
                stringResource(R.string.wrapped_busiest, d.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), durationText(w.busiestDayMs)),
                style = MaterialTheme.typography.titleMedium, color = Color.White,
            )
        }
    }
}

@Composable
private fun BoxScope.SummaryPage(w: Wrapped, title: String, cover: ArtworkRef?, c1: Color, c2: Color) {
    val layer = rememberCaptureLayer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shareLabel = stringResource(R.string.wrapped_share)
    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.captureInto(layer).fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(c1, c2))).padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(cover, title, RoundedCornerShape(16.dp), Modifier.size(96.dp), sizePx = 400)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(stringResource(R.string.wrapped_brand), style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f))
                    Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            SummaryLine(stringResource(R.string.wrapped_top_minutes), "%,d".format(w.totalMs / 60_000))
            SummaryLine(stringResource(R.string.wrapped_top_artist_short), w.topArtists.firstOrNull()?.title ?: "—")
            SummaryLine(stringResource(R.string.wrapped_top_song_short), w.topSongs.firstOrNull()?.title ?: "—")
            SummaryLine(stringResource(R.string.wrapped_listener), stringResource(listenerType(w.listenerType).second))
            SummaryLine(stringResource(R.string.wrapped_songs_label), w.distinctSongs.toString())
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { scope.launch { shareImage(context, layer.toImageBitmap(), "swan-wrapped-${w.label}.png", shareLabel) } },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
        ) {
            Icon(Icons.Rounded.Share, null)
            Spacer(Modifier.width(8.dp))
            Text(shareLabel)
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
        Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

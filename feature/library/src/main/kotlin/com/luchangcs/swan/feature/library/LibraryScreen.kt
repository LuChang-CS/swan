package com.luchangcs.swan.feature.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.data.settings.ScrollerBubble
import com.luchangcs.swan.core.data.settings.SongRowStyle
import com.luchangcs.swan.core.data.settings.UiSettings
import com.luchangcs.swan.core.designsystem.component.AppOverflowMenu
import com.luchangcs.swan.core.designsystem.component.BubbleShape
import com.luchangcs.swan.core.designsystem.component.LocalCollapsingHeader
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.component.LocalLocateFlash
import com.luchangcs.swan.core.designsystem.component.LocalRevealBottomBar
import com.luchangcs.swan.core.designsystem.component.LocalSnackbarHost
import com.luchangcs.swan.core.designsystem.component.LocateFlash
import com.luchangcs.swan.core.designsystem.component.MenuDivider
import com.luchangcs.swan.core.designsystem.component.ScanProgressBar
import com.luchangcs.swan.core.designsystem.component.SwanDropdownMenu
import com.luchangcs.swan.core.designsystem.component.SwanMenuItem
import com.luchangcs.swan.core.designsystem.component.TabTitle
import com.luchangcs.swan.core.designsystem.component.collapsing
import com.luchangcs.swan.core.designsystem.component.locateFlash
import com.luchangcs.swan.core.designsystem.component.rememberCollapsingHeaderState
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.flatColor
import com.luchangcs.swan.core.model.ArtistRole
import com.luchangcs.swan.core.model.ScanState
import com.luchangcs.swan.core.model.SortDirection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.round
data class LibraryNav(
    val openAlbum: (Long) -> Unit,
    val openArtist: (Long) -> Unit,
    val openGenre: (Long, String) -> Unit,
    val openFolder: (String) -> Unit,
    val openSearch: () -> Unit,
    val openSettings: () -> Unit,
    val openPlaylist: (Long) -> Unit = {},
    val openCollection: (String) -> Unit = {},
    val editTags: (Long) -> Unit = {},
    /** Opens an artist page listing their songs in a role (album artist, composer) rather than as performer. */
    val openArtistAs: (Long, ArtistRole) -> Unit = { id, _ -> openArtist(id) },
    val openAudioEffects: () -> Unit = {},
    val openHelp: () -> Unit = {},
)

@Composable
fun LibraryScreen(viewModel: LibraryViewModel, nav: LibraryNav, contentPadding: PaddingValues, initialTab: Int? = null) {
    val tabs = listOf(
        R.string.library_tab_songs, R.string.library_tab_albums, R.string.library_tab_artists,
        R.string.library_tab_genres, R.string.library_tab_folders,
    )
    val pager = rememberPagerState(initialPage = (initialTab ?: viewModel.selectedTab).coerceIn(0, tabs.lastIndex)) { tabs.size }
    val scope = rememberCoroutineScope()
    val revealBottomBar = LocalRevealBottomBar.current
    LaunchedEffect(pager.currentPage) {
        viewModel.selectedTab = pager.currentPage
        // The bar may have tucked away on a long list; a short one (folders) couldn't scroll it back.
        revealBottomBar()
    }
    val scan by viewModel.scanState.collectAsStateWithLifecycle()

    ProvideCollectionMenu(viewModel, nav) {
    // The title is the same as on the other tabs and folds away while a list scrolls down; all five tabs fit in one
    // fixed row under it, so none hides off screen.
    val header = rememberCollapsingHeaderState()
    // Landscape and large screens: the sections stand in a column beside the list, which then gets the full height.
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val actions: @Composable RowScope.() -> Unit = {
        IconButton(onClick = nav.openSearch) { Icon(Icons.Rounded.Search, stringResource(com.luchangcs.swan.core.designsystem.R.string.ds_search)) }
        AppOverflowMenu(
            onRescan = { viewModel.scan() }, onAudioEffects = nav.openAudioEffects, onSettings = nav.openSettings, onHelp = nav.openHelp,
        )
    }
    val select: (Int) -> Unit = { scope.launch { pager.animateScrollToPage(it) } }
    val locateFlash = remember { LocateFlash() }
    Row(Modifier.fillMaxSize().windowInsetsPadding(stableStatusBars())) {
    if (wide) LibrarySideRail(stringResource(R.string.library_title), tabs.map { stringResource(it) }, pager, contentPadding.calculateBottomPadding(), actions, select)
    Column(Modifier.weight(1f).fillMaxHeight()) {
        if (!wide) {
            val folded = header.collapsedFraction > 0.6f
            TabTitle(stringResource(R.string.library_title), Modifier.collapsing(header)) {
                if (!folded) actions()
            }
            LibraryTabs(tabs.map { stringResource(it) }, pager, showActions = folded, actions = actions, onSelect = select)
        }
        (scan as? ScanState.Running)?.let { s ->
            ScanProgressBar(s, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
        }
        // Pull down on any list to rescan (new downloads also appear by themselves after a few seconds).
        var pulledAt by remember { mutableStateOf<ScanState?>(null) }
        val snackbar = LocalSnackbarHost.current
        val context = LocalContext.current
        LaunchedEffect(scan) {
            val from = pulledAt ?: return@LaunchedEffect
            if (scan !== from && scan !is ScanState.Running) {
                pulledAt = null
                // Say what the pull found, also when nothing changed (otherwise it looks like it did nothing).
                (scan as? ScanState.Finished)?.let { f ->
                    val msg = if (f.added + f.updated + f.removed == 0) context.getString(R.string.library_scan_up_to_date)
                    else context.getString(R.string.library_scan_summary, f.added, f.updated, f.removed)
                    snackbar?.showSnackbar(msg, duration = SnackbarDuration.Short)
                }
            }
        }
        LaunchedEffect(pulledAt) {
            if (pulledAt != null) {
                delay(PULL_TIMEOUT_MS)
                pulledAt = null
            }
        }
        PullToRefreshBox(
            isRefreshing = pulledAt != null,
            onRefresh = {
                pulledAt = scan
                viewModel.scan()
            },
            modifier = Modifier.weight(1f),
        ) {
        HorizontalPager(pager, modifier = Modifier.fillMaxSize().then(if (wide) Modifier else Modifier.nestedScroll(header.connection)), beyondViewportPageCount = 0) { page ->
            CompositionLocalProvider(
                LocalCollapsingHeader provides header.takeUnless { wide },
                LocalLocateFlash provides locateFlash,
            ) {
            when (page) {
                0 -> SongsPage(viewModel, nav, contentPadding, active = pager.currentPage == page)
                1 -> AlbumsPage(viewModel, nav, contentPadding, active = pager.currentPage == page)
                2 -> ArtistsPage(viewModel, nav, contentPadding, active = pager.currentPage == page)
                3 -> GenresPage(viewModel, nav, contentPadding, active = pager.currentPage == page)
                else -> FoldersPage(viewModel, nav, contentPadding, active = pager.currentPage == page)
            }
            }
        }
        }
    }
    }
    }
}

/**
 * [LibraryTabs] for wide screens: the title, its buttons and the sections one under another, the selected section
 * marked by a short bar at its side that slides along as pages change.
 */
@Composable
private fun LibrarySideRail(
    title: String,
    titles: List<String>,
    pager: PagerState,
    bottomPadding: Dp,
    actions: @Composable RowScope.() -> Unit,
    onSelect: (Int) -> Unit,
) {
    val selected by remember { derivedStateOf { round(pager.currentPage + pager.currentPageOffsetFraction).toInt() } }
    val accent = MaterialTheme.colorScheme.primary
    val itemHeight = 44.dp
    Row(Modifier.fillMaxHeight()) {
        // Scrolls above the mini player when the screen is too short for every section.
        Column(Modifier.width(184.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = bottomPadding + 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, style = MaterialTheme.typography.headlineSmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 20.dp),
                )
                actions()
            }
            Box(Modifier.padding(top = 4.dp)) {
                Box(
                    Modifier
                        .offset {
                            val y = (pager.currentPage + pager.currentPageOffsetFraction) * itemHeight.toPx() + (itemHeight - 20.dp).toPx() / 2
                            IntOffset(10.dp.roundToPx(), y.toInt())
                        }
                        .size(width = 3.dp, height = 20.dp).clip(RoundedCornerShape(50)).background(accent),
                )
                Column {
                    titles.forEachIndexed { i, t ->
                        Box(
                            Modifier.fillMaxWidth().height(itemHeight).padding(start = 16.dp, end = 8.dp).clip(RoundedCornerShape(12.dp)).clickable { onSelect(i) },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                t, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (i == selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
            }
        }
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

/**
 * The library's sections in one fixed row of equal width: the selected one is in the accent color with a short bar
 * under it that slides along as pages are swiped. Once the big title has folded away, its search and ⋮ buttons
 * ([actions]) move to the end of this row, so they stay reachable while scrolling.
 */
@Composable
private fun LibraryTabs(
    titles: List<String>,
    pager: PagerState,
    showActions: Boolean,
    actions: @Composable RowScope.() -> Unit,
    onSelect: (Int) -> Unit,
) {
    val style = LocalSwanMetrics.current.style
    val selected by remember { derivedStateOf { (pager.currentPage + pager.currentPageOffsetFraction).let { round(it).toInt() } } }
    val accent = MaterialTheme.colorScheme.primary
    Column {
        Row(Modifier.fillMaxWidth().height(44.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val itemWidth = maxWidth / titles.size
                val bar = 20.dp
                Box(
                    Modifier.align(Alignment.BottomStart)
                        .offset {
                            val x = (pager.currentPage + pager.currentPageOffsetFraction) * itemWidth.toPx() + (itemWidth - bar).toPx() / 2
                            IntOffset(x.toInt(), -4.dp.roundToPx())
                        }
                        .size(width = bar, height = 3.dp).clip(RoundedCornerShape(50)).background(accent),
                )
                Row(Modifier.fillMaxSize()) {
                    titles.forEachIndexed { i, t ->
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).clickable { onSelect(i) }, contentAlignment = Alignment.Center) {
                            Text(
                                t, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (i == selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 2.dp),
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                showActions,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) { Row(verticalAlignment = Alignment.CenterVertically, content = actions) }
            if (!showActions) Spacer(Modifier.width(8.dp))
        }
        if (style == SwanStyle.MINIMAL) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
internal fun bubbleFor(setting: ScrollerBubble): Pair<BubbleShape, Brush?> {
    val style = LocalSwanMetrics.current.style
    val colors = LocalCoverColors.current
    val shape = when (setting) {
        ScrollerBubble.TEARDROP -> BubbleShape.TEARDROP
        ScrollerBubble.CIRCLE -> BubbleShape.CIRCLE
        ScrollerBubble.SQUIRCLE -> BubbleShape.SQUIRCLE
        ScrollerBubble.FOLLOW_STYLE -> when (style) {
            SwanStyle.EXPRESSIVE -> BubbleShape.TEARDROP
            SwanStyle.MINIMAL -> BubbleShape.CIRCLE
            SwanStyle.VIVID -> BubbleShape.SQUIRCLE
        }
    }
    val brush = if (style == SwanStyle.VIVID) {
        val stops = listOf(colors?.vibrantDeep ?: MaterialTheme.colorScheme.primary, colors?.darkDeep ?: MaterialTheme.colorScheme.tertiary)
        if (LocalSwanMetrics.current.gradients) Brush.linearGradient(stops) else SolidColor(flatColor(stops, 0.3f))
    } else null
    return shape to brush
}

/** Extra list padding so the last rows can scroll above the selection bar. */
internal val SelectionBarSpace = 150.dp

@Composable
internal fun ListToolbar(
    count: Int,
    /** Null: the left side just shows [shuffleLabel] as a count. */
    onShuffle: (() -> Unit)?,
    sortLabel: String,
    direction: SortDirection,
    shuffleLabel: String = pluralStringResource(R.plurals.library_shuffle_count, count, count),
    onSelect: (() -> Unit)? = null,
    menu: @Composable (dismiss: () -> Unit) -> Unit,
) {
    val style = LocalSwanMetrics.current.style
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(44.dp).padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The shuffle chip gives way (ellipsis) before the sort button does, e.g. with large fonts.
        if (onShuffle == null) {
            Text(
                shuffleLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 4.dp, vertical = 8.dp),
            )
        } else Row(
            // Text and icon only (no filled chip): the page keeps to the list, one accent color and few shapes.
            Modifier.weight(1f, fill = false).clip(RoundedCornerShape(50))
                .clickable(onClick = onShuffle)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text(shuffleLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        onSelect?.let { IconButton(onClick = it) { Icon(Icons.Rounded.Checklist, stringResource(R.string.select_start), tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
        Box {
            Row(Modifier.clip(RoundedCornerShape(50)).clickable { open = true }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(sortLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                Icon(direction.icon, stringResource(if (direction == SortDirection.DESCENDING) R.string.library_sort_descending else R.string.library_sort_ascending), Modifier.padding(start = 2.dp).size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SwanDropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
        }
        }
    }
}

private const val PULL_TIMEOUT_MS = 60_000L

@Composable
internal fun MenuLabel(label: Int) {
    Text(
        stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/** Row style and the details song rows show; applies to every song list. */
@Composable
internal fun SongViewItems(ui: UiSettings, update: ((UiSettings) -> UiSettings) -> Unit) {
    MenuDivider()
    MenuLabel(R.string.view_rows)
    listOf(SongRowStyle.STANDARD to R.string.view_row_standard, SongRowStyle.COMPACT to R.string.view_row_compact, SongRowStyle.NO_COVER to R.string.view_row_text).forEach { (v, l) ->
        SwanMenuItem(text = { Text(stringResource(l)) }, leadingIcon = { RadioButton(selected = ui.songRowStyle == v, onClick = null) }, onClick = { update { it.copy(songRowStyle = v) } })
    }
    MenuDivider()
    MenuLabel(R.string.view_show)
    @Composable
    fun check(label: Int, on: Boolean, flip: (UiSettings) -> UiSettings) = SwanMenuItem(
        text = { Text(stringResource(label)) },
        trailingIcon = { Checkbox(checked = on, onCheckedChange = null) },
        onClick = { update(flip) },
    )
    check(R.string.view_show_album, ui.songRowAlbum) { it.copy(songRowAlbum = !it.songRowAlbum) }
    check(R.string.view_show_quality, ui.songRowQuality) { it.copy(songRowQuality = !it.songRowQuality) }
    check(R.string.view_show_format, ui.songRowFormat) { it.copy(songRowFormat = !it.songRowFormat) }
    check(R.string.view_show_duration, ui.songRowDuration) { it.copy(songRowDuration = !it.songRowDuration) }
}

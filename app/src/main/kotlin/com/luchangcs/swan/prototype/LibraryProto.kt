package com.luchangcs.swan.prototype

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.BubbleShape
import com.luchangcs.swan.core.designsystem.component.CoverArt
import com.luchangcs.swan.core.designsystem.component.FastScroller
import com.luchangcs.swan.core.designsystem.component.IndexSections
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle

private val LibraryTabs = listOf("歌曲", "专辑", "歌手", "专辑艺术家", "流派", "文件夹", "歌单")

private sealed interface Row_ {
    data class Header(val label: String) : Row_
    data class Song(val song: ProtoSong) : Row_
}

@Composable
fun LibraryScreen(songs: List<ProtoSong>, current: ProtoSong?, style: SwanStyle, padding: PaddingValues, bubble: String?) {
    val rows = remember(songs) {
        buildList {
            var last: String? = null
            songs.forEach { s ->
                if (s.sort.bucket != last) { add(Row_.Header(s.sort.bucket)); last = s.sort.bucket }
                add(Row_.Song(s))
            }
        }
    }
    val headerCount = 3
    val sections = remember(rows) {
        val first = (rows.firstOrNull() as? Row_.Header)?.label
        IndexSections(List(headerCount) { first } + rows.map { if (it is Row_.Header) it.label else (it as Row_.Song).song.sort.bucket })
    }
    val listState = rememberLazyListState()
    LaunchedEffect(bubble, sections) {
        if (bubble != null) sections.targetFor(bubble, com.luchangcs.swan.core.designsystem.component.DefaultIndexAlphabet)?.let { listState.scrollToItem(it) }
    }
    val colors = LocalCoverColors.current

    Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { LibraryTopBar(style) }
            item { LibraryTabsRow(style) }
            item { ShuffleRow(songs.size, style) }
            rows.forEach { row ->
                when (row) {
                    is Row_.Header -> stickyHeader(key = "h_${row.label}") { SectionHeader(row.label, style) }
                    is Row_.Song -> item(key = row.song.id) { SongRow(row.song, row.song.id == current?.id, style) }
                }
            }
        }
        FastScroller(
            listState = listState,
            sections = sections,
            modifier = Modifier.padding(top = 160.dp, bottom = 8.dp),
            bubbleShape = when (style) {
                SwanStyle.EXPRESSIVE -> BubbleShape.TEARDROP
                SwanStyle.MINIMAL -> BubbleShape.CIRCLE
                SwanStyle.VIVID -> BubbleShape.SQUIRCLE
            },
            bubbleBrush = if (style == SwanStyle.VIVID) {
                Brush.linearGradient(listOf(colors?.vibrant ?: MaterialTheme.colorScheme.primary, colors?.darkMuted ?: MaterialTheme.colorScheme.tertiary))
            } else null,
            forcedBubble = bubble,
        )
    }
}

@Composable
private fun LibraryTopBar(style: SwanStyle) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "曲库",
            style = if (style == SwanStyle.MINIMAL) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = {}) { Icon(Icons.Rounded.Search, null) }
        IconButton(onClick = {}) { Icon(Icons.Rounded.Settings, null) }
    }
}

@Composable
private fun LibraryTabsRow(style: SwanStyle) {
    when (style) {
        SwanStyle.MINIMAL -> SecondaryScrollableTabRow(
            selectedTabIndex = 0,
            edgePadding = 12.dp,
            containerColor = Color.Transparent,
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
        ) {
            LibraryTabs.forEachIndexed { i, t ->
                Tab(selected = i == 0, onClick = {}, text = { Text(t, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal) })
            }
        }
        else -> Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibraryTabs.forEachIndexed { i, t ->
                val selected = i == 0
                val bg = when {
                    selected -> MaterialTheme.colorScheme.primary
                    style == SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        t,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShuffleRow(count: Int, style: SwanStyle) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 36.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val bg = if (style == SwanStyle.MINIMAL) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = if (style == SwanStyle.MINIMAL) 4.dp else 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Shuffle, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("随机播放 · $count 首", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text("标题 A–Z", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionHeader(label: String, style: SwanStyle) {
    val bg = when (style) {
        SwanStyle.VIVID -> Color.Transparent
        else -> MaterialTheme.colorScheme.surface
    }
    Box(Modifier.fillMaxWidth().background(bg).padding(start = 20.dp, top = 10.dp, bottom = 4.dp)) {
        if (style == SwanStyle.EXPRESSIVE) {
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        } else {
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                color = if (style == SwanStyle.MINIMAL) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun SongRow(song: ProtoSong, playing: Boolean, style: SwanStyle) {
    val metrics = LocalSwanMetrics.current
    val cover = rememberCover(song)
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(metrics.listRowHeight)
                .padding(start = 16.dp, end = 30.dp)
                .then(
                    if (playing && style != SwanStyle.MINIMAL) {
                        Modifier.clip(RoundedCornerShape(metrics.cardRadius / 1.5f)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                    } else Modifier,
                )
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(cover, song.album, RoundedCornerShape(metrics.listCoverRadius), Modifier.size(metrics.listCoverSize))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (song.mime.contains("flac") && style != SwanStyle.MINIMAL) {
                        Text(
                            "HQ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (playing) {
                Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            } else if (style == SwanStyle.MINIMAL) {
                Text(formatDuration(song.durationMs), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Icon(Icons.Rounded.MoreVert, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
        if (metrics.useDividers) {
            HorizontalDivider(Modifier.padding(start = 16.dp + metrics.listCoverSize + 18.dp, end = 30.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

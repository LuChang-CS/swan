package com.luchangcs.swan.prototype

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.CoverArt
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle

@Composable
fun HomeScreen(songs: List<ProtoSong>, current: ProtoSong?, style: SwanStyle, padding: PaddingValues) {
    val albums = remember(songs) { songs.distinctBy { it.albumId }.shuffled(java.util.Random(4)).take(10) }
    val artists = remember(songs) {
        songs.flatMap { s -> s.artists.map { it to s } }.groupBy({ it.first }, { it.second })
            .entries.sortedByDescending { it.value.size }.take(10)
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("晚上好", style = MaterialTheme.typography.displaySmall)
                    Text("今天已听 1 小时 12 分 · 连续 23 天", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {}) { Icon(Icons.Rounded.Settings, null) }
            }
        }
        item { ContinueCard(current, style) }
        item { QuickTiles(style) }
        item {
            SectionTitle("最近添加")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(albums) { s -> AlbumCard(s) }
            }
        }
        item {
            SectionTitle("常听歌手")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(artists) { (name, list) -> ArtistBubble(name, list.first()) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, bottom = 10.dp))
}

@Composable
private fun ContinueCard(song: ProtoSong?, style: SwanStyle) {
    song ?: return
    val cover = rememberCover(song, large = true)
    val colors = LocalCoverColors.current
    val metrics = LocalSwanMetrics.current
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
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(metrics.cardRadius)).background(bg).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(cover, song.album, RoundedCornerShape(metrics.cardRadius - 8.dp), Modifier.size(112.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text("继续播放", style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.7f))
            Spacer(Modifier.height(4.dp))
            Text(song.title, style = MaterialTheme.typography.titleLarge, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.75f), maxLines = 1)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(
                    progress = { 0.36f },
                    modifier = Modifier.weight(1f),
                    color = if (vivid) Color.White else MaterialTheme.colorScheme.primary,
                    trackColor = content.copy(alpha = 0.2f),
                    drawStopIndicator = {},
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier.size(44.dp).clip(if (style == SwanStyle.MINIMAL) CircleShape else RoundedCornerShape(16.dp))
                        .background(if (vivid) Color.White else MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = if (vivid) Color.Black else MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun QuickTiles(style: SwanStyle) {
    val tiles = listOf(
        Triple(Icons.Rounded.Favorite, "我的收藏", "23 首"),
        Triple(Icons.Rounded.History, "最近播放", "128 首"),
        Triple(Icons.Rounded.NewReleases, "最近添加", "78 首"),
        Triple(Icons.Rounded.Shuffle, "随机播放", "全部歌曲"),
    )
    val accents = listOf(Color(0xFFE5487D), Color(0xFF3B82F6), Color(0xFF10B981), Color(0xFFF59E0B))
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEachIndexed { r, rowTiles ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowTiles.forEachIndexed { c, (icon, title, sub) ->
                    Tile(icon, title, sub, accents[r * 2 + c], style, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Tile(icon: ImageVector, title: String, sub: String, accent: Color, style: SwanStyle, modifier: Modifier) {
    val metrics = LocalSwanMetrics.current
    val bg = when (style) {
        SwanStyle.EXPRESSIVE -> accent.copy(alpha = 0.14f)
        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainer
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
    }
    Row(
        modifier.clip(RoundedCornerShape(metrics.cardRadius * 0.7f)).background(bg).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(if (style == SwanStyle.EXPRESSIVE) RoundedCornerShape(12.dp) else CircleShape)
                .background(if (style == SwanStyle.MINIMAL) Color.Transparent else accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (style == SwanStyle.MINIMAL) accent else Color.White, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AlbumCard(song: ProtoSong) {
    val metrics = LocalSwanMetrics.current
    val cover = rememberCover(song, large = true)
    Column(Modifier.width(140.dp)) {
        CoverArt(cover, song.album, RoundedCornerShape(metrics.cardRadius * 0.7f), Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(8.dp))
        Text(song.album.ifBlank { song.title }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ArtistBubble(name: String, song: ProtoSong) {
    val cover = rememberCover(song)
    Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CoverArt(cover, name, CircleShape, Modifier.size(80.dp))
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

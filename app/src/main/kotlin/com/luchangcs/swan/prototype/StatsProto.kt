package com.luchangcs.swan.prototype

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.CoverArt
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

@Composable
fun StatsScreen(songs: List<ProtoSong>, style: SwanStyle, padding: PaddingValues) {
    val topArtists = remember(songs) {
        songs.flatMap { s -> s.artists.map { it to s } }.groupBy({ it.first }, { it.second })
            .entries.sortedByDescending { it.value.size }.take(5)
            .mapIndexed { i, e -> Triple(e.key, e.value.first(), 86 - i * 13) }
    }
    val topSongs = remember(songs) { songs.shuffled(java.util.Random(9)).take(3) }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(Modifier.padding(start = 4.dp, top = 12.dp)) {
                Text("统计", style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(12.dp))
                RangeSelector(style)
            }
        }
        item { HeroCard(style) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat(Icons.Rounded.Headphones, "1,284", "播放次数", Color(0xFF3B82F6), style, Modifier.weight(1f))
                MiniStat(Icons.Rounded.LocalFireDepartment, "23 天", "连续听歌", Color(0xFFF97316), style, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MiniStat(Icons.Rounded.Album, "312", "听过的歌曲", Color(0xFF10B981), style, Modifier.weight(1f))
                MiniStat(Icons.Rounded.Person, "96", "听过的歌手", Color(0xFFE5487D), style, Modifier.weight(1f))
            }
        }
        item { Card(style, "听歌日历", "近 26 周") { Heatmap() } }
        item {
            Card(style, "最常听的歌手", "本月") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    topArtists.forEachIndexed { i, (name, song, plays) -> ArtistRankRow(i + 1, name, song, plays) }
                }
            }
        }
        item { Card(style, "一天中的时段", "晚上 21–23 点最常听") { HourBars() } }
        item {
            Card(style, "最常听的歌曲", "本月") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    topSongs.forEachIndexed { i, s -> SongRankRow(i + 1, s, 42 - i * 9) }
                }
            }
        }
    }
}

@Composable
private fun RangeSelector(style: SwanStyle) {
    val ranges = listOf("本周", "本月", "今年", "全部")
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp),
    ) {
        ranges.forEachIndexed { i, r ->
            val selected = i == 1
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text(r, style = MaterialTheme.typography.labelLarge, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HeroCard(style: SwanStyle) {
    val metrics = LocalSwanMetrics.current
    val colors = LocalCoverColors.current
    val bg = when (style) {
        SwanStyle.MINIMAL -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.surfaceContainer))
        SwanStyle.EXPRESSIVE -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))
        SwanStyle.VIVID -> Brush.linearGradient(listOf(colors?.darkMuted ?: Color(0xFF2A2440), colors?.vibrant ?: Color(0xFF6750F5)))
    }
    val content = if (style == SwanStyle.MINIMAL) MaterialTheme.colorScheme.onSurface else Color.White
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(metrics.cardRadius)).background(bg).padding(20.dp)) {
        Text("本月听歌时长", style = MaterialTheme.typography.labelLarge, color = content.copy(alpha = 0.75f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text("38", style = MaterialTheme.typography.displayMedium, color = content)
            Text(" 小时 ", style = MaterialTheme.typography.titleMedium, color = content, modifier = Modifier.padding(bottom = 8.dp))
            Text("12", style = MaterialTheme.typography.displayMedium, color = content)
            Text(" 分", style = MaterialTheme.typography.titleMedium, color = content, modifier = Modifier.padding(bottom = 8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.TrendingUp, null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("比上月多 12%", style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.85f))
        }
        Spacer(Modifier.height(12.dp))
        Sparkline(content)
    }
}

@Composable
private fun Sparkline(color: Color) {
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        val n = 30
        val values = List(n) { i -> 0.45f + 0.3f * sin(i * 0.55f).toFloat() + 0.18f * sin(i * 1.7f + 1).toFloat() }
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (n - 1)
            val y = size.height * (1 - v)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        val fill = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.3f), Color.Transparent)))
    }
}

@Composable
private fun MiniStat(icon: ImageVector, value: String, label: String, accent: Color, style: SwanStyle, modifier: Modifier) {
    val metrics = LocalSwanMetrics.current
    val bg = when (style) {
        SwanStyle.EXPRESSIVE -> accent.copy(alpha = 0.13f)
        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surfaceContainer
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
    }
    Column(modifier.clip(RoundedCornerShape(metrics.cardRadius * 0.75f)).background(bg).padding(16.dp)) {
        Icon(icon, null, tint = accent)
        Spacer(Modifier.height(10.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Card(style: SwanStyle, title: String, subtitle: String, content: @Composable () -> Unit) {
    val metrics = LocalSwanMetrics.current
    val bg = when (style) {
        SwanStyle.EXPRESSIVE -> MaterialTheme.colorScheme.surfaceContainerLow
        SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surface
        SwanStyle.VIVID -> MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(metrics.cardRadius)).background(bg)
            .then(if (style == SwanStyle.MINIMAL) Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow) else Modifier)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun Heatmap() {
    val primary = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(Modifier.fillMaxWidth().height(118.dp)) {
        val weeks = 26
        val gap = 3.dp.toPx()
        val cell = minOf((size.width - gap * (weeks - 1)) / weeks, (size.height - gap * 6) / 7)
        for (w in 0 until weeks) for (d in 0 until 7) {
            val seed = sin(w * 12.9898 + d * 78.233) * 43758.5453
            val v = (seed - kotlin.math.floor(seed)).toFloat()
            val intensity = if (v < 0.22f) 0f else v * (0.5f + 0.5f * w / weeks)
            drawRoundRect(
                color = if (intensity == 0f) empty else primary.copy(alpha = 0.2f + 0.8f * intensity),
                topLeft = Offset(w * (cell + gap), d * (cell + gap)),
                size = Size(cell, cell),
                cornerRadius = CornerRadius(cell * 0.28f),
            )
        }
    }
}

@Composable
private fun HourBars() {
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    Column {
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val gap = 4.dp.toPx()
            val w = (size.width - gap * 23) / 24
            for (h in 0 until 24) {
                val v = max(0.06, 0.5 + 0.45 * sin((h - 15) / 24.0 * 2 * PI)).toFloat() * if (h in 21..22) 1.15f else 1f
                val bh = size.height * v.coerceAtMost(1f)
                drawRoundRect(
                    color = if (h in 21..22) primary else muted,
                    topLeft = Offset(h * (w + gap), size.height - bh),
                    size = Size(w, bh),
                    cornerRadius = CornerRadius(w / 2),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("0", "6", "12", "18", "24").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun ArtistRankRow(rank: Int, name: String, song: ProtoSong, plays: Int) {
    val cover = rememberCover(song)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(22.dp))
        CoverArt(cover, name, CircleShape, Modifier.size(42.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                Box(Modifier.fillMaxWidth(plays / 100f).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        }
        Spacer(Modifier.width(12.dp))
        Text("$plays 次", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SongRankRow(rank: Int, song: ProtoSong, plays: Int) {
    val metrics = LocalSwanMetrics.current
    val cover = rememberCover(song)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(22.dp))
        CoverArt(cover, song.album, RoundedCornerShape(metrics.listCoverRadius), Modifier.size(46.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Text("$plays 次", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

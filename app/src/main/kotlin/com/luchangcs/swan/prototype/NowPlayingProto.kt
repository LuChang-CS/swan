package com.luchangcs.swan.prototype

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luchangcs.swan.core.designsystem.component.CoverArt
import com.luchangcs.swan.core.designsystem.component.WaveformSeekBar

@Composable
fun NowPlayingScreen(song: ProtoSong?, style: NpStyle) {
    song ?: return
    val cover = rememberCover(song, large = true)
    val colors = LocalCoverColors.current
    if (style == NpStyle.FULLBLEED) {
        FullBleed(cover, song, colors?.darkMuted ?: Color(0xFF1B1B21))
        return
    }
    Box(Modifier.fillMaxSize().background(colors?.darkMuted ?: Color(0xFF1B1B21))) {
        if (cover != null) {
            Image(
                cover, null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(80.dp),
                alpha = 0.85f,
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.55f)))))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            NpTopBar()
            when (style) {
                NpStyle.CARD -> {
                    Spacer(Modifier.weight(0.6f))
                    CoverArt(cover, song.album, RoundedCornerShape(28.dp), Modifier.fillMaxWidth().aspectRatio(1f).shadow(24.dp, RoundedCornerShape(28.dp)))
                    Spacer(Modifier.weight(0.7f))
                    NpInfo(song)
                    NpSeek(song)
                    NpControls()
                    Spacer(Modifier.weight(0.4f))
                    NpBottomRow(song)
                }
                NpStyle.VINYL -> {
                    Spacer(Modifier.weight(0.4f))
                    Vinyl(cover, song)
                    Spacer(Modifier.weight(0.6f))
                    NpInfo(song)
                    NpSeek(song)
                    NpControls()
                    Spacer(Modifier.weight(0.4f))
                    NpBottomRow(song)
                }
                NpStyle.FULLBLEED -> Unit
                NpStyle.VISUALIZER -> {
                    Spacer(Modifier.weight(0.5f))
                    RingVisualizer(cover, song)
                    Spacer(Modifier.weight(0.5f))
                    NpInfo(song)
                    SpectrumBars(Modifier.fillMaxWidth().height(56.dp).padding(top = 10.dp))
                    NpSeek(song)
                    NpControls()
                    Spacer(Modifier.weight(0.3f))
                    NpBottomRow(song)
                }
                NpStyle.LYRICS -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                        CoverArt(cover, song.album, RoundedCornerShape(12.dp), Modifier.size(56.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1)
                            Text(song.artist, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                        }
                        IconButton(onClick = {}) { Icon(Icons.Rounded.FavoriteBorder, null, tint = Color.White) }
                    }
                    LyricsList(song, Modifier.weight(1f))
                    NpSeek(song)
                    NpControls()
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun NpTopBar() {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {}) { Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(32.dp)) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("正在播放", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
            Text("曲库 · 全部歌曲", style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        IconButton(onClick = {}) { Icon(Icons.Rounded.MoreVert, null, tint = Color.White) }
    }
}

@Composable
private fun NpInfo(song: ProtoSong) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(song.artist, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = {}) { Icon(Icons.Rounded.FavoriteBorder, null, tint = Color.White, modifier = Modifier.size(28.dp)) }
    }
}

@Composable
private fun NpSeek(song: ProtoSong) {
    Column(Modifier.padding(top = 14.dp)) {
        WaveformSeekBar(
            amplitudes = ProtoRepository.fakeWaveform(song.id),
            progress = 0.36f,
            onSeek = {},
            height = 40.dp,
            playedColor = Color.White,
            remainingColor = Color.White.copy(alpha = 0.28f),
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(formatDuration((song.durationMs * 0.36).toLong()), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text("FLAC · 16 bit · 44.1 kHz", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.55f))
            Spacer(Modifier.weight(1f))
            Text(formatDuration(song.durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun NpControls() {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = {}) { Icon(Icons.Rounded.Shuffle, null, tint = Color.White.copy(alpha = 0.75f)) }
        IconButton(onClick = {}, modifier = Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
        Box(
            Modifier.size(80.dp).clip(RoundedCornerShape(28.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Pause, null, tint = Color.Black, modifier = Modifier.size(44.dp))
        }
        IconButton(onClick = {}, modifier = Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
        IconButton(onClick = {}) { Icon(Icons.Rounded.Repeat, null, tint = Color.White.copy(alpha = 0.75f)) }
    }
}

@Composable
private fun NpBottomRow(song: ProtoSong) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {}) { Icon(Icons.Rounded.Lyrics, null, tint = Color.White.copy(alpha = 0.8f)) }
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Speaker, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("手机扬声器", style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        IconButton(onClick = {}) { Icon(Icons.Rounded.Timer, null, tint = Color.White.copy(alpha = 0.8f)) }
        IconButton(onClick = {}) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = Color.White.copy(alpha = 0.8f)) }
    }
}

@Composable
private fun Vinyl(cover: ImageBitmap?, song: ProtoSong) {
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val d = maxWidth * 0.9f
        Box(Modifier.align(Alignment.Center).size(d).rotate(18f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().shadow(30.dp, CircleShape)) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFF2A2A2E), Color(0xFF0B0B0D))))
                val r = size.minDimension / 2
                var rr = r * 0.97f
                while (rr > r * 0.42f) {
                    drawCircle(Color.White.copy(alpha = 0.035f), radius = rr, style = Stroke(width = 1f))
                    rr -= r * 0.022f
                }
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent, Color.White.copy(alpha = 0.08f), Color.Transparent)),
                    0f, 360f, true,
                )
            }
            CoverArt(cover, song.album, CircleShape, Modifier.size(d * 0.62f))
            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF111111)))
        }
        // Tonearm
        Canvas(Modifier.align(Alignment.TopEnd).offset(x = (-8).dp, y = 0.dp).size(width = 90.dp, height = 200.dp)) {
            val pivot = Offset(size.width * 0.72f, size.height * 0.08f)
            val tip = Offset(size.width * 0.18f, size.height * 0.9f)
            drawLine(Color(0xFFDADADF), pivot, tip, strokeWidth = 7.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(Color(0xFFEDEDF2), radius = 16.dp.toPx(), center = pivot)
            drawCircle(Color(0xFF9A9AA2), radius = 7.dp.toPx(), center = pivot)
            drawRoundRect(Color(0xFFBDBDC4), topLeft = Offset(tip.x - 12.dp.toPx(), tip.y - 6.dp.toPx()), size = androidx.compose.ui.geometry.Size(24.dp.toPx(), 26.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        }
    }
}

@Composable
private fun LyricsList(song: ProtoSong, modifier: Modifier) {
    val lines by produceState(emptyList<LyricLine>(), song.id) { value = ProtoRepository.loadLyrics(song) }
    val state = rememberLazyListState()
    val currentIndex = lines.indexOfLast { it.timeMs <= song.durationMs * 0.36 }.coerceAtLeast(0)
    LaunchedEffect(lines.size) { if (lines.isNotEmpty()) state.scrollToItem((currentIndex - 2).coerceAtLeast(0)) }
    if (lines.isEmpty()) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text("暂无歌词", color = Color.White.copy(alpha = 0.6f))
        }
        return
    }
    LazyColumn(state = state, modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        itemsIndexed(lines) { i, line ->
            val active = i == currentIndex
            val distance = kotlin.math.abs(i - currentIndex)
            Column(Modifier.then(if (!active && distance > 0) Modifier.blur((distance.coerceAtMost(3) * 0.8f).dp) else Modifier)) {
                Text(
                    line.text,
                    fontSize = if (active) 30.sp else 26.sp,
                    lineHeight = 36.sp,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                    color = Color.White.copy(alpha = if (active) 1f else 0.38f),
                    textAlign = TextAlign.Start,
                )
                line.translation?.let {
                    Text(it, fontSize = 17.sp, color = Color.White.copy(alpha = if (active) 0.8f else 0.3f))
                }
            }
        }
    }
}

@Composable
private fun FullBleed(cover: ImageBitmap?, song: ProtoSong, base: Color) {
    Box(Modifier.fillMaxSize().background(base)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().aspectRatio(0.86f)) {
                CoverArt(cover, song.album, RoundedCornerShape(0.dp), Modifier.fillMaxSize())
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.25f to Color.Transparent, 0.7f to Color.Transparent, 1f to base),
                    ),
                )
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            NpTopBar()
            Spacer(Modifier.weight(1f))
            Text(song.title, style = MaterialTheme.typography.displaySmall, color = Color.White, maxLines = 2)
            Text(song.artist, style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
            NpSeek(song)
            NpControls()
            Spacer(Modifier.height(16.dp))
            NpBottomRow(song)
        }
    }
}

private fun fakeSpectrum(n: Int, phase: Float = 0f) = FloatArray(n) { i ->
    val x = i.toFloat() / n
    val base = 0.25f + 0.75f * kotlin.math.exp(-x * 2.6f)
    val wobble = 0.55f + 0.45f * kotlin.math.sin(i * 1.37f + phase) * kotlin.math.cos(i * 0.61f + phase * 2)
    (base * wobble).coerceIn(0.05f, 1f)
}

@Composable
private fun RingVisualizer(cover: ImageBitmap?, song: ProtoSong) {
    val accent = LocalCoverColors.current?.vibrant ?: Color(0xFFB9A8FF)
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        val d = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val bars = 96
            val values = fakeSpectrum(bars / 2, 1.3f).let { half -> FloatArray(bars) { half[if (it < bars / 2) it else bars - 1 - it] } }
            val c = center
            val r0 = size.minDimension * 0.33f
            val maxLen = size.minDimension * 0.15f
            values.forEachIndexed { i, v ->
                val angle = (i.toFloat() / bars) * 2 * Math.PI - Math.PI / 2
                val cos = kotlin.math.cos(angle).toFloat()
                val sin = kotlin.math.sin(angle).toFloat()
                val start = Offset(c.x + cos * r0, c.y + sin * r0)
                val end = Offset(c.x + cos * (r0 + maxLen * v), c.y + sin * (r0 + maxLen * v))
                drawLine(
                    Brush.linearGradient(listOf(accent, Color.White), start, end),
                    start, end, strokeWidth = size.minDimension / bars * 1.4f, cap = StrokeCap.Round,
                )
            }
            drawCircle(accent.copy(alpha = 0.25f), radius = r0 * 1.02f, style = Stroke(width = 10f))
        }
        CoverArt(cover, song.album, CircleShape, Modifier.size(d * 0.6f).shadow(20.dp, CircleShape))
    }
}

@Composable
private fun SpectrumBars(modifier: Modifier) {
    val accent = LocalCoverColors.current?.vibrant ?: Color(0xFFB9A8FF)
    Canvas(modifier) {
        val n = 48
        val values = fakeSpectrum(n, 0.4f)
        val gap = 3.dp.toPx()
        val w = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val h = size.height * v
            drawRoundRect(
                Brush.verticalGradient(listOf(Color.White, accent), startY = size.height - h, endY = size.height),
                topLeft = Offset(i * (w + gap), size.height - h),
                size = androidx.compose.ui.geometry.Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2),
            )
        }
    }
}

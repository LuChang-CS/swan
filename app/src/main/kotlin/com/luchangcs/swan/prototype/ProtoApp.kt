package com.luchangcs.swan.prototype

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.CoverArt
import com.luchangcs.swan.core.designsystem.theme.DarkMode
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.designsystem.theme.SwanTheme

enum class ProtoScreen { HOME, LIBRARY, SEARCH, STATS, NOW_PLAYING }
enum class NpStyle { CARD, VINYL, FULLBLEED, VISUALIZER, LYRICS }

data class ProtoConfig(
    val style: SwanStyle = SwanStyle.EXPRESSIVE,
    val screen: ProtoScreen = ProtoScreen.LIBRARY,
    val np: NpStyle = NpStyle.CARD,
    val dark: Boolean = false,
    /** Fast-scroller bubble to keep visible for screenshots. */
    val bubble: String? = null,
)

/** Cover colors of the current song, used by the VIVID style for app-wide tinting. */
val LocalCoverColors = staticCompositionLocalOf<CoverColors?> { null }

@Composable
fun ProtoApp(config: ProtoConfig) {
    val context = LocalContext.current
    val songs by produceState(emptyList<ProtoSong>()) { value = ProtoRepository.loadSongs(context) }
    val current = songs.firstOrNull { it.title.startsWith("挥着翅膀") } ?: songs.getOrNull(songs.size / 3)
    val coverColors = rememberCoverColors(current)

    SwanTheme(style = config.style, darkMode = if (config.dark) DarkMode.DARK else DarkMode.LIGHT) {
        CompositionLocalProvider(
            LocalCoverColors provides coverColors,
            androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        ) {
            if (config.screen == ProtoScreen.NOW_PLAYING) {
                NowPlayingScreen(current, config.np)
                return@CompositionLocalProvider
            }
            val vivid = config.style == SwanStyle.VIVID
            val bg = MaterialTheme.colorScheme.surface
            val tint = coverColors?.vibrant ?: MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (vivid) Brush.verticalGradient(0f to lerp(bg, tint, 0.38f), 0.45f to lerp(bg, tint, 0.10f), 1f to bg)
                        else Brush.verticalGradient(listOf(bg, bg)),
                    ),
            ) {
                Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        Column(
                            Modifier.background(
                                when (config.style) {
                                    SwanStyle.EXPRESSIVE -> MaterialTheme.colorScheme.surfaceContainer
                                    SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surface
                                    SwanStyle.VIVID -> MaterialTheme.colorScheme.surfaceContainerLow
                                },
                            ),
                        ) {
                            MiniPlayer(current, config.style)
                            SwanNavBar(config.screen, config.style)
                        }
                    },
                ) { padding ->
                    when (config.screen) {
                        ProtoScreen.HOME -> HomeScreen(songs, current, config.style, padding)
                        ProtoScreen.STATS -> StatsScreen(songs, config.style, padding)
                        else -> LibraryScreen(songs, current, config.style, padding, config.bubble)
                    }
                }
            }
        }
    }
}

@Composable
private fun SwanNavBar(selected: ProtoScreen, style: SwanStyle) {
    val items = listOf(
        Triple(ProtoScreen.HOME, Icons.Rounded.Home, "首页"),
        Triple(ProtoScreen.LIBRARY, Icons.Rounded.LibraryMusic, "曲库"),
        Triple(ProtoScreen.SEARCH, Icons.Rounded.Search, "搜索"),
        Triple(ProtoScreen.STATS, Icons.Rounded.BarChart, "统计"),
    )
    NavigationBar(
        containerColor = when (style) {
            SwanStyle.EXPRESSIVE -> MaterialTheme.colorScheme.surfaceContainer
            SwanStyle.MINIMAL -> MaterialTheme.colorScheme.surface
            SwanStyle.VIVID -> Color.Transparent
        },
        tonalElevation = 0.dp,
    ) {
        items.forEach { (screen, icon, label) ->
            NavigationBarItem(
                selected = selected == screen,
                onClick = {},
                icon = { Icon(icon, null) },
                label = { Text(label) },
                colors = if (style == SwanStyle.MINIMAL) {
                    NavigationBarItemDefaults.colors(
                        indicatorColor = Color.Transparent,
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    NavigationBarItemDefaults.colors()
                },
            )
        }
    }
}

@Composable
fun MiniPlayer(song: ProtoSong?, style: SwanStyle) {
    song ?: return
    val metrics = LocalSwanMetrics.current
    val colors = LocalCoverColors.current
    val cover = rememberCover(song)
    val progress by animateFloatAsState(0.36f, label = "p")
    when (style) {
        SwanStyle.MINIMAL -> Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                )
                MiniPlayerRow(song, cover, RoundedCornerShape(metrics.listCoverRadius), MaterialTheme.colorScheme.onSurface, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
        SwanStyle.EXPRESSIVE -> Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Box {
                MiniPlayerRow(song, cover, RoundedCornerShape(14.dp), MaterialTheme.colorScheme.onPrimaryContainer, Modifier.padding(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp).fillMaxWidth().height(3.dp),
                    drawStopIndicator = {},
                )
            }
        }
        SwanStyle.VIVID -> {
            val a = colors?.darkMuted ?: Color(0xFF2A2440)
            val b = colors?.vibrant ?: Color(0xFF6750F5)
            Box(
                Modifier
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.horizontalGradient(listOf(a, lerp(a, b, 0.55f)))),
            ) {
                MiniPlayerRow(song, cover, RoundedCornerShape(16.dp), Color.White, Modifier.padding(8.dp))
                Box(
                    Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 3.dp)
                        .fillMaxWidth(progress).height(2.dp).background(Color.White.copy(alpha = 0.9f), CircleShape),
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerRow(song: ProtoSong, cover: androidx.compose.ui.graphics.ImageBitmap?, shape: androidx.compose.ui.graphics.Shape, content: Color, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CoverArt(cover, song.album, shape, Modifier.size(46.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleSmall, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = {}) { Icon(Icons.Rounded.Pause, null, tint = content, modifier = Modifier.size(30.dp)) }
        IconButton(onClick = {}) { Icon(Icons.Rounded.SkipNext, null, tint = content, modifier = Modifier.size(28.dp)) }
    }
}

val ScreenPadding = PaddingValues(horizontal = 16.dp)

package com.luchangcs.swan.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.LocalCoverColors
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.model.artwork
import kotlin.math.abs

/** Docked mini player: tap or swipe up to expand, swipe left / right to change songs. */
@Composable
fun MiniPlayer(
    viewModel: PlayerViewModel,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    /** Shown on the library: scrolls the list on screen to the playing song. */
    onLocate: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val position by viewModel.collectPosition()
    val song = state.current ?: return
    val progress = if (state.durationMs > 0) (position.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    val style = LocalSwanMetrics.current.style
    val colors = LocalCoverColors.current
    val gestures = Modifier.pointerInput(Unit) {
        var dx = 0f
        var dy = 0f
        var fired = false
        detectDragGestures(
            onDragStart = { dx = 0f; dy = 0f; fired = false },
            onDrag = { change, amount ->
                change.consume()
                dx += amount.x
                dy += amount.y
                if (!fired) {
                    when {
                        dy < -60 && abs(dy) > abs(dx) -> { fired = true; onExpand() }
                        dx > 140 -> { fired = true; viewModel.previous() }
                        dx < -140 -> { fired = true; viewModel.next() }
                    }
                }
            },
        )
    }

    val neighbours = androidx.compose.runtime.remember(state.currentIndex, state.queue) {
        listOf(state.currentIndex + 1, state.currentIndex - 1).mapNotNull { state.queue.getOrNull(it)?.song?.takeIf { s -> s.hasArt }?.artwork }
    }
    com.luchangcs.swan.core.designsystem.component.PrefetchCovers(neighbours, listOf(256))
    val metrics = LocalSwanMetrics.current
    val outer = RoundedCornerShape(metrics.miniPlayerRadius)
    // The cover keeps the same curve as the card around it (outer radius minus the 6dp gap), short of a circle.
    val inner = RoundedCornerShape((metrics.miniPlayerRadius - 6.dp).coerceIn(0.dp, 13.dp))
    val content: @Composable (Color, Shape, Boolean) -> Unit = { fg, coverShape, ring ->
        MiniRow(song, state.isPlaying, if (ring) { { progress } } else null, fg, coverShape, viewModel::togglePlay, viewModel::next, onLocate)
    }

    when (style) {
        SwanStyle.MINIMAL -> Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.then(gestures).clickable(onClick = onExpand)) {
            Column {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.dp), drawStopIndicator = {}, gapSize = 0.dp)
                Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) { content(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(metrics.listCoverRadius), false) }
            }
        }
        // Floating styles show progress as a ring around play / pause, so it is never cut by the card's corners.
        SwanStyle.EXPRESSIVE -> Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = outer,
            modifier = modifier.padding(horizontal = 10.dp, vertical = 4.dp).then(gestures).clip(outer).clickable(onClick = onExpand),
        ) {
            Box(Modifier.padding(6.dp)) { content(MaterialTheme.colorScheme.onPrimaryContainer, inner, true) }
        }
        SwanStyle.VIVID -> {
            val a = colors?.darkDeep ?: Color(0xFF2A2440)
            val b = colors?.vibrantDeep ?: Color(0xFF6750F5)
            Box(
                modifier.padding(horizontal = 10.dp, vertical = 4.dp).then(gestures)
                    .clip(outer)
                    .background(
                        if (LocalSwanMetrics.current.gradients) Brush.horizontalGradient(listOf(a, lerp(a, b, 0.55f)))
                        else androidx.compose.ui.graphics.SolidColor(lerp(a, b, 0.28f)),
                    )
                    .clickable(onClick = onExpand),
            ) {
                Box(Modifier.padding(6.dp)) { content(Color.White, inner, true) }
            }
        }
    }
}

@Composable
private fun MiniRow(song: Song, playing: Boolean, progress: (() -> Float)?, fg: Color, coverShape: Shape, onToggle: () -> Unit, onNext: () -> Unit, onLocate: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CoverImage(song.artwork, song.album ?: song.title, coverShape, Modifier.size(44.dp), keepPrevious = true)
        Spacer(Modifier.width(12.dp))
        AnimatedContent(
            targetState = song,
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut()) },
            contentKey = { it.id },
            modifier = Modifier.weight(1f),
            label = "miniTitle",
        ) { s ->
            Column {
                Text(s.title, style = MaterialTheme.typography.titleSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    s.artist.ifBlank { stringResource(R.string.player_unknown_artist) },
                    style = MaterialTheme.typography.bodySmall, color = fg.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Locate and next are as wide as each other around the 48 dp play button, so their centres sit the same
        // distance (46 dp) either side of it.
        androidx.compose.animation.AnimatedVisibility(onLocate != null, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
            IconButton(onClick = { onLocate?.invoke() }, modifier = Modifier.size(width = SIDE_BUTTON_WIDTH, height = 48.dp)) {
                Icon(Icons.Rounded.MyLocation, stringResource(R.string.player_locate), tint = fg.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
            }
        }
        IconButton(
            onClick = onToggle,
            modifier = Modifier.size(48.dp).then(if (progress == null) Modifier else Modifier.drawBehind {
                val stroke = 2.5.dp.toPx()
                val d = 40.dp.toPx()
                val topLeft = Offset((size.width - d) / 2 + stroke / 2, (size.height - d) / 2 + stroke / 2)
                val arc = Size(d - stroke, d - stroke)
                drawArc(fg.copy(alpha = 0.22f), 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
                drawArc(fg, -90f, 360f * progress(), false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
            }),
        ) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                stringResource(if (playing) R.string.player_pause else R.string.player_play),
                tint = fg, modifier = Modifier.size(if (progress == null) 30.dp else 24.dp),
            )
        }
        IconButton(onClick = onNext, modifier = Modifier.size(width = SIDE_BUTTON_WIDTH, height = 48.dp)) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.player_next), tint = fg, modifier = Modifier.size(28.dp)) }
    }
}

private val SIDE_BUTTON_WIDTH = 44.dp

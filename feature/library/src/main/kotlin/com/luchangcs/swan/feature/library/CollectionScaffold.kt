package com.luchangcs.swan.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.component.CoverImage
import com.luchangcs.swan.core.designsystem.component.FastScroller
import com.luchangcs.swan.core.designsystem.component.IndexSections
import com.luchangcs.swan.core.designsystem.component.LocalRevealNavBar
import com.luchangcs.swan.core.designsystem.component.collapsing
import com.luchangcs.swan.core.designsystem.component.isShortScreen
import com.luchangcs.swan.core.designsystem.component.rememberCollapsingHeaderState
import com.luchangcs.swan.core.designsystem.component.stableStatusBars
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.model.ArtworkRef
import kotlinx.coroutines.launch

/**
 * An album / artist / playlist page: a big cover, title and play buttons above its songs. Scrolling into the songs
 * folds the cover away (it moves up next to the back button, small) while the info line and the play buttons stay
 * pinned, so only the songs scroll — like the library's own lists. A short (landscape) screen shows only the folded form.
 */
@Composable
internal fun CollectionScaffold(
    title: String,
    subtitle: String,
    cover: ArtworkRef?,
    circle: Boolean,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    listState: LazyListState,
    listPadding: PaddingValues,
    /** Space under the list (mini player, bottom bar) that the scroll thumb keeps clear of. */
    scrollerBottom: Dp,
    actions: @Composable () -> Unit = {},
    /** False for an empty collection: the play buttons are shown disabled instead of doing nothing. */
    playable: Boolean = true,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val header = rememberCollapsingHeaderState()
    // A landscape phone has no room for the big cover: the page shows its folded form from the start.
    val short = isShortScreen()
    val metrics = LocalSwanMetrics.current
    val shape = if (circle) metrics.artistShape else RoundedCornerShape(metrics.cardRadius)
    // Dragging the header itself scrolls too: first folding the cover, then the songs (and the reverse downwards),
    // flinging on like the list, and bringing back the bottom bar when pulled down.
    val revealNavBar = LocalRevealNavBar.current
    val fling = ScrollableDefaults.flingBehavior()
    val scope = rememberCoroutineScope()
    val drag = rememberDraggableState { d ->
        val source = NestedScrollSource.UserInput
        if (d > 8f) revealNavBar()
        if (d < 0f) {
            val used = header.connection.onPreScroll(Offset(0f, d), source).y
            listState.dispatchRawDelta(-(d - used))
        } else {
            val scrolled = listState.dispatchRawDelta(-d)
            header.connection.onPostScroll(Offset.Zero, Offset(0f, d + scrolled), source)
        }
    }
    Column(Modifier.fillMaxSize()) {
        // A header left half-folded settles to folded or unfolded once scrolling stops.
        LaunchedEffect(listState.isScrollInProgress) { if (!listState.isScrollInProgress) header.settle() }
        Box(
            Modifier.fillMaxWidth().draggable(
                drag, Orientation.Vertical,
                onDragStopped = { velocity ->
                    scope.launch {
                        if (velocity < 0f) header.settle(open = false)
                        listState.scroll { with(fling) { performFling(-velocity) } }
                        // Flung down to the top of the songs: the cover comes back.
                        header.settle(open = if (velocity > 0f && !listState.canScrollBackward) true else null)
                    }
                },
            ),
        ) {
            // The blurred backdrop fades out to transparent so it blends into whatever page background the style draws.
            CoverImage(
                cover, title, RoundedCornerShape(0.dp),
                Modifier.matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0.35f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    }
                    .blur(60.dp),
                sizePx = 200,
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0.3f), Color.Transparent)),
                ),
            )
            Column(Modifier.fillMaxWidth().windowInsetsPadding(stableStatusBars()).padding(bottom = if (short) 6.dp else 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(if (short) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    // The folded cover and title fade in here as the big ones leave.
                    Row(
                        Modifier.weight(1f).graphicsLayer { alpha = if (short) 1f else ((header.collapsedFraction - 0.55f) / 0.45f).coerceIn(0f, 1f) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(cover, title, if (circle) metrics.artistShape else RoundedCornerShape(metrics.listCoverRadius), Modifier.size(36.dp), sizePx = 128)
                        Spacer(Modifier.width(10.dp))
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    actions()
                }
                if (!short) Column(
                    Modifier.collapsing(header).graphicsLayer { alpha = 1f - header.collapsedFraction },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CoverImage(cover, title, shape, Modifier.size(220.dp), sizePx = 720)
                    Spacer(Modifier.height(16.dp))
                    Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                }
                val buttons: @Composable () -> Unit = {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = onPlay, enabled = playable) {
                            Icon(Icons.Rounded.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.library_play_all))
                        }
                        FilledTonalButton(onClick = onShuffle, enabled = playable) {
                            Icon(Icons.Rounded.Shuffle, null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.library_shuffle))
                        }
                    }
                }
                if (short) {
                    // One line: the info on the left, the buttons on the right.
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        buttons()
                    }
                } else {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
                    Spacer(Modifier.height(8.dp))
                    buttons()
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize().nestedScroll(header.connection), state = listState, contentPadding = listPadding, content = content)
            val count by remember { derivedStateOf { listState.layoutInfo.totalItemsCount } }
            FastScroller(
                listState, remember(count) { IndexSections(List(count) { null }) },
                showIndexBar = false, modifier = Modifier.padding(top = 4.dp, bottom = scrollerBottom + 8.dp),
            )
            overlay()
        }
    }
}

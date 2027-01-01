package com.luchangcs.swan.core.designsystem.component

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.theme.LocalSwanMetrics
import com.luchangcs.swan.core.designsystem.theme.Motion
import com.luchangcs.swan.core.designsystem.theme.SwanStyle
import kotlin.math.roundToInt

/**
 * The big title of a bottom-bar tab (Library, Playlists, Stats…), the same on every tab, with its actions on the
 * right.
 */
@Composable
fun TabTitle(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    // Landscape phones: one slim row, so lists keep the little height there is.
    val short = isShortScreen()
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = if (short) 0.dp else 12.dp, bottom = if (short) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = when {
                short -> MaterialTheme.typography.headlineSmall
                LocalSwanMetrics.current.style == SwanStyle.MINIMAL -> MaterialTheme.typography.headlineMedium
                else -> MaterialTheme.typography.displaySmall
            },
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/**
 * A header that folds away while the list under it scrolls down and unfolds when the list is back at its top (or
 * can't scroll), like a title that scrolls with the content. Attach [connection] between the list and anything
 * else that reacts to over-scrolling (pull to refresh), so the header unfolds first.
 */
@Stable
class CollapsingHeaderState {
    internal var heightPx by mutableFloatStateOf(0f)
    /** 0 (shown) down to -[heightPx] (folded away). */
    internal var offsetPx by mutableFloatStateOf(0f)

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y >= 0f) return Offset.Zero
            val current = offsetPx.coerceIn(-heightPx, 0f)
            val next = (current + available.y).coerceIn(-heightPx, 0f)
            offsetPx = next
            return Offset(0f, next - current)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (available.y <= 0f) return Offset.Zero
            val current = offsetPx.coerceIn(-heightPx, 0f)
            val next = (current + available.y).coerceIn(-heightPx, 0f)
            offsetPx = next
            return Offset(0f, next - current)
        }
    }

    /** Shows the header fully again (for a list that was moved back to its top without scrolling). */
    fun expand() {
        offsetPx = 0f
    }

    /** Folds the header away (the list jumped into its middle, e.g. from the A–Z bar). */
    fun collapse() {
        offsetPx = -heightPx
    }

    /**
     * Glides a half-folded header to whichever end is nearer (or to [open] / folded when given), so it never rests in
     * between.
     */
    suspend fun settle(open: Boolean? = null) {
        if (heightPx <= 0f) return
        val from = offsetPx.coerceIn(-heightPx, 0f)
        val to = when (open) {
            true -> 0f
            false -> -heightPx
            null -> if (-from / heightPx < 0.5f) 0f else -heightPx
        }
        if (from == to) return
        animate(from, to, animationSpec = tween(Motion.SHORT_MS)) { v, _ -> offsetPx = v }
    }

    /** Whether the header is (partly) folded away. */
    val collapsed: Boolean get() = offsetPx < 0f

    /** 0 = fully shown, 1 = folded away. */
    val collapsedFraction: Float get() = if (heightPx > 0f) (-offsetPx / heightPx).coerceIn(0f, 1f) else 0f
}

/** Saved, so coming back to a list that is still scrolled down (from search, an album…) keeps the title folded. */
@Composable
fun rememberCollapsingHeaderState(): CollapsingHeaderState = rememberSaveable(
    saver = Saver(save = { it.offsetPx }, restore = { CollapsingHeaderState().apply { offsetPx = it } }),
) { CollapsingHeaderState() }

/** True on short screens (a phone in landscape), where big titles start folded or shrink to one line. */
@Composable
fun isShortScreen(): Boolean = LocalConfiguration.current.screenHeightDp < 480

/** The collapsing header above the current page, if any. */
val LocalCollapsingHeader = staticCompositionLocalOf<CollapsingHeaderState?> { null }

/** Brings back the bottom bar hidden while scrolling, after a list jumps to its top without a scroll gesture. */
val LocalRevealNavBar = staticCompositionLocalOf<() -> Unit> { {} }

/** Lays [content] out at its full height, then shows only what [state] leaves of it (sliding up as it folds). */
fun Modifier.collapsing(state: CollapsingHeaderState): Modifier = this.clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0))
    state.heightPx = placeable.height.toFloat()
    val offset = state.offsetPx.coerceIn(-placeable.height.toFloat(), 0f).roundToInt()
    layout(placeable.width, placeable.height + offset) { placeable.place(0, offset) }
}

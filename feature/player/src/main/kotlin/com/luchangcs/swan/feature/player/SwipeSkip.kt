package com.luchangcs.swan.feature.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luchangcs.swan.core.model.Song
import com.luchangcs.swan.core.playback.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sign

/**
 * Swiping the art on Now Playing sideways skips songs (a setting, on by default). The art follows the finger while the
 * song it leads to (the next one when swiped to the left, the previous one to the right) grows in from behind it, its
 * title and artist sliding in as the old ones go ([SongSwap]'s `follow`). Let go a quarter of the way across, or flick
 * it, and the art goes on out of the way and the new song is left in its place; otherwise it springs back. A light tick
 * says when letting go will skip. At either end of the queue it springs back too, with the usual word about it.
 */
@Stable
internal class SwipeSkipState(private val scope: CoroutineScope) {
    val offset = Animatable(0f)
    /** What the swipe is measured against: the width of the art's box. */
    internal var width by mutableFloatStateOf(0f)
        private set
    internal var enabled = false
    internal var song by mutableStateOf<String?>(null)
    internal var next by mutableStateOf<Song?>(null)
    internal var previous by mutableStateOf<Song?>(null)
    /** The song being swiped to: 1 the next one, -1 the previous one, 0 none. */
    private var side by mutableIntStateOf(0)
    /** Let go to skip: the song it leads to, kept while the queue moves on under it. */
    private var committed by mutableStateOf<Song?>(null)
    /** The song shown coming in, if any. */
    internal val peek: Song? get() = committed ?: when (side) { 1 -> next; -1 -> previous; else -> null }
    /** How far the swipe has come: 0 at rest, 1 once the art is out of the way. */
    internal val progress: Float get() = if (width > 0f) (abs(offset.value) / (width * OUT_DISTANCE)).coerceIn(0f, 1f) else 0f
    /** The song swiped away (its [songKey]) until the next one is in: [SongSwap] swaps them at once. */
    internal var swipedFrom: String? = null
        private set
    /** Skipping, once let go: another swipe waits for it. */
    internal val skipping: Boolean get() = committing
    private var committing = false
    internal var canSkip: (Int) -> Boolean = { false }
    internal var onSkip: (Int) -> Unit = {}
    internal var onPastThreshold: () -> Unit = {}
    private var settling: Job? = null

    internal fun start(width: Float) {
        settling?.cancel()
        this.width = width
    }

    internal fun drag(x: Float) {
        side = when {
            x < 0f -> 1
            x > 0f -> -1
            else -> 0
        }
        scope.launch { offset.snapTo(x) }
    }

    /** Let go: [direction] 1 skips to the next song, -1 to the previous one, 0 springs back. */
    internal fun release(direction: Int) {
        if (direction == 0 || !canSkip(direction)) {
            if (direction != 0) onSkip(direction)
            settling = scope.launch {
                offset.animateTo(0f, spring(stiffness = 500f, visibilityThreshold = 0.5f))
                side = 0
            }
            return
        }
        val from = song
        val target = if (direction > 0) next else previous
        committed = target
        committing = true
        settling = scope.launch {
            try {
                // The art goes on out of the way as the song coming settles in its place.
                offset.animateTo(-direction * width * OUT_DISTANCE, tween(OUT_MS, easing = if (target != null) FastOutSlowInEasing else FastOutLinearInEasing))
                swipedFrom = from
                onSkip(direction)
                val changed = withTimeoutOrNull(SONG_WAIT_MS) { snapshotFlow { song }.first { it != from } } != null
                side = 0
                when {
                    // Playing now, the new song is drawn where it already was.
                    changed && target != null -> offset.snapTo(0f)
                    // Not known in advance (still loading): it slides in once it's there.
                    changed -> {
                        offset.snapTo(direction * width * IN_DISTANCE)
                        offset.animateTo(0f, tween(IN_MS, easing = LinearOutSlowInEasing))
                    }
                    else -> offset.animateTo(0f, spring(stiffness = 500f, visibilityThreshold = 0.5f))
                }
            } finally {
                committed = null
                swipedFrom = null
                committing = false
            }
        }
    }
}

/** Now Playing's [SwipeSkipState], for the art of whichever layout is showing and for [SongSwap]. */
internal val LocalSwipeSkip = staticCompositionLocalOf<SwipeSkipState?> { null }

@Composable
internal fun rememberSwipeSkip(c: NpCommon): SwipeSkipState {
    val ui by c.viewModel.ui.collectAsStateWithLifecycle()
    val player by c.viewModel.state.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = remember(scope) { SwipeSkipState(scope) }
    val key = songKey(c.song)
    SideEffect {
        state.enabled = ui.npSwipeSkip && !c.editing
        state.song = key
        val queue = player.queue
        val i = player.currentIndex
        val wraps = player.repeat == RepeatMode.ALL && queue.size > 1
        state.canSkip = { d -> queue.size > 1 && (wraps || if (d > 0) i < queue.lastIndex else i > 0) }
        state.next = (queue.getOrNull(i + 1) ?: queue.firstOrNull()?.takeIf { wraps })?.song
        state.previous = (queue.getOrNull(i - 1) ?: queue.lastOrNull()?.takeIf { wraps })?.song
        state.onSkip = { d -> if (d > 0) c.viewModel.next() else c.viewModel.previousSong() }
        state.onPastThreshold = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
    return state
}

/**
 * Lets the art be swiped sideways to skip (see [SwipeSkipState]); what moves is the art's [SongSwap] (and the title's),
 * which follow the swipe. Only a clearly sideways swipe counts, so that a slanted drag down still closes Now Playing,
 * and taps, scrolling and the rest are left alone.
 */
internal fun Modifier.swipeToSkip(state: SwipeSkipState?): Modifier = if (state == null) this else this
    .pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!state.enabled || state.skipping) return@awaitEachGesture
            var moved = Offset.Zero
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                // Lifted, or taken by another gesture (dragging the page down) first.
                if (!change.pressed || change.isConsumed) return@awaitEachGesture
                moved += change.positionChange()
                if (moved.getDistance() > viewConfiguration.touchSlop) {
                    if (abs(moved.x) > abs(moved.y) * SIDEWAYS) {
                        change.consume()
                        break
                    }
                    return@awaitEachGesture
                }
            }
            val tracker = VelocityTracker()
            val threshold = size.width * COMMIT_FRACTION
            state.start(size.width.toFloat())
            // From where the swipe was recognised, so the art doesn't jump by the slop.
            var dx = 0f
            var past = false
            val lifted = horizontalDrag(down.id) { change ->
                dx += change.positionChange().x
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                state.drag(dx)
                val nowPast = abs(dx) > threshold
                if (nowPast && !past) state.onPastThreshold()
                past = nowPast
            }
            val velocity = tracker.calculateVelocity().x
            val flung = abs(velocity) > FLING_VELOCITY && sign(velocity) == sign(dx) && abs(dx) > viewConfiguration.touchSlop
            state.release(if (lifted && (past || flung)) (if (dx < 0) 1 else -1) else 0)
        }
    }

/** How much more sideways than up or down a swipe has to start. */
private const val SIDEWAYS = 2f
/** How far across (of the art's width) letting go skips. */
private const val COMMIT_FRACTION = 0.25f
/** A flick this fast (px/s) skips however short. */
private const val FLING_VELOCITY = 1200f
/**
 * Skipping: the art goes on out of the way (in this long, this far across), the new song is waited for (at most this
 * long); one not known in advance then comes in from this far across, in this long.
 */
private const val OUT_MS = 260
private const val OUT_DISTANCE = 1.15f
private const val SONG_WAIT_MS = 800L
private const val IN_DISTANCE = 0.5f
private const val IN_MS = 380

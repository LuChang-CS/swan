package com.luchangcs.swan.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.luchangcs.swan.core.designsystem.theme.Motion
import com.luchangcs.swan.core.model.Song
import kotlin.math.roundToInt
import kotlin.math.sign

/** Length of the change from one song to the next on Now Playing. */
internal const val SWAP_MS = 450

/** Tells songs apart: files opened from outside the library share an id. */
internal fun songKey(song: Song): String = "${song.id}:${song.path}"

private class SkipTracker {
    var key: String? = null
    var index = -1
    var direction = 1
}

/**
 * Which way the queue moved to reach [song]: 1 forwards (next, also from the last song back to the first), -1
 * backwards. Worked out as the song changes, so it is ready for the transition that change starts.
 */
@Composable
internal fun rememberSkipDirection(song: Song, index: Int, queueSize: Int): Int {
    val last = remember { SkipTracker() }
    val key = songKey(song)
    if (key != last.key) {
        if (last.key != null) {
            last.direction = when {
                last.index == queueSize - 1 && index == 0 -> 1
                last.index == 0 && index == queueSize - 1 && queueSize > 2 -> -1
                index < last.index -> -1
                else -> 1
            }
        }
        last.key = key
        last.index = index
    }
    return last.direction
}

/** How a [SongSwap] goes along with a swipe on the art (see [SwipeSkipState]). */
internal enum class SwipeFollow {
    /** Moves with the finger, uncovering the song coming, which grows in from behind it. */
    ART,
    /** Moves a little way and fades; the song coming fades in, from a little way to the other side. */
    TEXT,
}

/**
 * Shows [song] through [content]. When the song changes, the old one moves out and the new one comes in from the side
 * the queue moved to ([direction]), so skipping reads as moving along the queue.
 *
 * @param shift how far they slide, as a share of the width (0 cross-fades in place).
 * @param enterScale the size the new song starts from; [exitScale] the size the old one shrinks to.
 * @param keepExiting the old song stays fully drawn under the new one until that has faded in (pictures that fill
 *   the screen, which would otherwise show the page through both halfway).
 * @param shadowed the content casts a shadow past its edges (a cover, the record): it fades by dimming each thing it
 *   draws, since fading it as one picture cuts its shadow off square at its edges for the length of the fade.
 * @param follow goes along with a swipe on the art, showing the song it leads to as it comes (null: stays put).
 */
@Composable
internal fun SongSwap(
    song: Song,
    direction: Int,
    modifier: Modifier = Modifier,
    shift: Float = 0.3f,
    enterScale: Float = 0.9f,
    exitScale: Float = 0.9f,
    keepExiting: Boolean = false,
    contentAlignment: Alignment = Alignment.Center,
    shadowed: Boolean = false,
    follow: SwipeFollow? = null,
    content: @Composable (Song) -> Unit,
) {
    val swipe = LocalSwipeSkip.current?.takeIf { follow != null }
    if (swipe == null) {
        Swap(song, direction, modifier, shift, enterScale, exitScale, keepExiting, contentAlignment, shadowed, null, content)
        return
    }
    val art = follow == SwipeFollow.ART
    val peek by remember(swipe) { derivedStateOf { swipe.peek } }
    Box(modifier, contentAlignment = contentAlignment, propagateMinConstraints = true) {
        // The song the swipe leads to, drawn just as it will be once it's playing, so that it simply stays when it is.
        // Art isn't faded on the way (neither this nor the art going): seen through, a cover's or the record's shadow
        // would show its outline.
        peek?.let { next ->
            key(songKey(next)) {
                Box(
                    Modifier.graphicsLayer {
                        val p = swipe.progress
                        if (art) {
                            scaleX = enterScale + (1f - enterScale) * p
                            scaleY = scaleX
                        } else {
                            // Only a little way, so that it is seen all along however the text lines up.
                            alpha = p
                            translationX = -sign(swipe.offset.value) * (1f - p) * TEXT_PEEK_SHIFT.toPx()
                        }
                    },
                    contentAlignment = contentAlignment, propagateMinConstraints = true,
                ) {
                    CompositionLocalProvider(LocalSwipePeek provides true) { content(next) }
                }
            }
        }
        // Text going goes at its own sides (it would otherwise run over the art beside it), not at its top and bottom
        // (where a glow may reach past it).
        val sides = if (art) Modifier else Modifier.drawWithContent { clipRect(top = -size.height, bottom = size.height * 2) { this@drawWithContent.drawContent() } }
        Box(
            sides.graphicsLayer {
                if (art) {
                    translationX = swipe.offset.value
                } else {
                    translationX = swipe.offset.value * TEXT_FOLLOW
                    // Gone before the text coming is half in: the two don't blur into each other for long.
                    alpha = (1f - TEXT_FADE * swipe.progress).coerceAtLeast(0f)
                }
            },
            contentAlignment = contentAlignment, propagateMinConstraints = true,
        ) {
            Swap(song, direction, Modifier, shift, enterScale, exitScale, keepExiting, contentAlignment, shadowed, swipe, content)
        }
    }
}

/** True while drawing the song a swipe on the art leads to (it isn't playing yet: the record doesn't turn). */
internal val LocalSwipePeek = staticCompositionLocalOf { false }

@Composable
private fun Swap(
    song: Song,
    direction: Int,
    modifier: Modifier,
    shift: Float,
    enterScale: Float,
    exitScale: Float,
    keepExiting: Boolean,
    contentAlignment: Alignment,
    shadowed: Boolean,
    swipe: SwipeSkipState?,
    content: @Composable (Song) -> Unit,
) {
    AnimatedContent(
        targetState = song,
        modifier = modifier,
        contentKey = ::songKey,
        contentAlignment = contentAlignment,
        transitionSpec = {
            val d = direction
            // Swiped to: the song it led to is already showing where it goes, so the songs swap at once.
            val swiped = swipe?.swipedFrom == songKey(initialState)
            val enter = if (swiped) {
                EnterTransition.None
            } else {
                slideInHorizontally(tween(SWAP_MS, easing = Motion.PageEasing)) { (it * shift * d).roundToInt() } +
                    (if (shadowed) EnterTransition.None else fadeIn(tween(ENTER_FADE_MS, delayMillis = ENTER_FADE_DELAY_MS))) +
                    scaleIn(tween(SWAP_MS, easing = Motion.PageEasing), initialScale = enterScale)
            }
            val exit = if (swiped) {
                fadeOut(snap())
            } else if (keepExiting) {
                ExitTransition.KeepUntilTransitionsFinished
            } else {
                slideOutHorizontally(tween(SWAP_MS * 2 / 3, easing = FastOutLinearInEasing)) { (-it * shift * d).roundToInt() } +
                    (if (shadowed) ExitTransition.None else fadeOut(tween(EXIT_FADE_MS))) +
                    scaleOut(tween(SWAP_MS * 2 / 3, easing = FastOutLinearInEasing), targetScale = exitScale)
            }
            // The covers' shadows and the sliding reach past the box: nothing is clipped on the way.
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "songSwap",
    ) { s ->
        if (shadowed) {
            val alpha by transition.animateFloat(
                transitionSpec = {
                    val swipedIn = swipe?.swipedFrom.let { it != null && it != songKey(s) }
                    when {
                        !(EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible) -> tween(EXIT_FADE_MS)
                        swipedIn -> snap()
                        else -> tween(ENTER_FADE_MS, delayMillis = ENTER_FADE_DELAY_MS)
                    }
                },
                label = "songSwapAlpha",
            ) { if (it == EnterExitState.Visible) 1f else 0f }
            Box(Modifier.graphicsLayer { this.alpha = alpha; compositingStrategy = CompositingStrategy.ModulateAlpha }, propagateMinConstraints = true) { content(s) }
        } else {
            content(s)
        }
    }
}

/** How far text goes along with a swipe on the art (of the art's way), and how far the song coming's text comes from. */
private const val TEXT_FOLLOW = 0.35f
private val TEXT_PEEK_SHIFT = 24.dp
private const val TEXT_FADE = 1.8f
private const val ENTER_FADE_MS = SWAP_MS * 2 / 3
private const val ENTER_FADE_DELAY_MS = SWAP_MS / 6
private const val EXIT_FADE_MS = SWAP_MS / 2

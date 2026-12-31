package com.luchangcs.swan.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.luchangcs.swan.core.designsystem.theme.Motion
import com.luchangcs.swan.core.model.Song
import kotlin.math.roundToInt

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
    content: @Composable (Song) -> Unit,
) {
    AnimatedContent(
        targetState = song,
        modifier = modifier,
        contentKey = ::songKey,
        contentAlignment = contentAlignment,
        transitionSpec = {
            val d = direction
            val enter = slideInHorizontally(tween(SWAP_MS, easing = Motion.PageEasing)) { (it * shift * d).roundToInt() } +
                (if (shadowed) EnterTransition.None else fadeIn(tween(ENTER_FADE_MS, delayMillis = ENTER_FADE_DELAY_MS))) +
                scaleIn(tween(SWAP_MS, easing = Motion.PageEasing), initialScale = enterScale)
            val exit = if (keepExiting) {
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
                    if (EnterExitState.PreEnter isTransitioningTo EnterExitState.Visible) tween(ENTER_FADE_MS, delayMillis = ENTER_FADE_DELAY_MS) else tween(EXIT_FADE_MS)
                },
                label = "songSwapAlpha",
            ) { if (it == EnterExitState.Visible) 1f else 0f }
            Box(Modifier.graphicsLayer { this.alpha = alpha; compositingStrategy = CompositingStrategy.ModulateAlpha }, propagateMinConstraints = true) { content(s) }
        } else {
            content(s)
        }
    }
}

private const val ENTER_FADE_MS = SWAP_MS * 2 / 3
private const val ENTER_FADE_DELAY_MS = SWAP_MS / 6
private const val EXIT_FADE_MS = SWAP_MS / 2

package com.luchangcs.swan.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/**
 * Shared motion: the durations and curves that pages, the player and recurring state changes use, so the whole app
 * moves alike. One-off effects (counters on the Wrapped page, the locate flash, visualizer cycles) keep their own.
 */
object Motion {
    /**
     * Material's "emphasized decelerate": pages start moving at full speed and settle gently, so a tap or a back press
     * gets an immediate response (an ease-in-out curve felt slow at the start).
     */
    val PageEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** A page sliding in over the current one. */
    const val PAGE_PUSH_MS = 320

    /**
     * A page sliding away. A little quicker than opening: the page being uncovered also has to be rebuilt, and a long
     * tail on top of that reads as sluggish.
     */
    const val PAGE_POP_MS = 260

    /** Remaining slide after a back swipe is let go (the page followed the finger until then). */
    const val PREDICTIVE_MS = 300

    /** Cross-fade between bottom bar tabs. */
    const val TAB_FADE_MS = 120

    /** Now Playing sliding up / down. */
    const val PLAYER_OPEN_MS = 380
    const val PLAYER_CLOSE_MS = 320

    /** Colors taken from a new song's cover blending in (backdrops, accents, the app tint). */
    const val COLOR_BLEND_MS = 700

    /** Things that react to play / pause: covers shrinking, waves flattening, bars settling. */
    const val PLAYBACK_STATE_MS = 400

    /** Small direct responses: a bar or header settling, a control lighting up under the finger. */
    const val SHORT_MS = 180
}

package com.luchangcs.swan.core.playback

import androidx.media3.common.Player

/**
 * The main player's volume, made of the fades that can run at the same time: pausing / resuming, the sleep timer
 * and a crossfade. They multiply instead of overwriting each other, so the sleep timer keeps lowering the music
 * through a crossfade and a pause fades both songs of a crossfade out.
 */
internal class VolumeMixer(private val player: Player) {
    var pauseFade = 1f
        set(value) { field = value; apply() }
    var sleepFade = 1f
        set(value) { field = value; apply() }
    /** The outgoing song's side of a crossfade. */
    var crossfade = 1f
        set(value) { field = value; apply() }

    /** Everything but the crossfade: the incoming player of a crossfade is scaled by it too. */
    val shared: Float get() = pauseFade * sleepFade

    private fun apply() {
        player.volume = shared * crossfade
    }
}

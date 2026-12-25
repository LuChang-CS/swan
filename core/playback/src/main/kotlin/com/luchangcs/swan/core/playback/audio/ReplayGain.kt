package com.luchangcs.swan.core.playback.audio

import com.luchangcs.swan.core.data.repository.ReplayGainInfo
import com.luchangcs.swan.core.data.settings.AudioSettings
import com.luchangcs.swan.core.data.settings.ReplayGainMode
import kotlin.math.log10

object ReplayGain {
    /**
     * Gain in dB for a song. [sameAlbumAsNeighbour] drives [ReplayGainMode.SMART]: album gain while an album plays in
     * order, track gain for mixes and shuffle.
     */
    fun gainDb(settings: AudioSettings, info: ReplayGainInfo?, sameAlbumAsNeighbour: Boolean): Float {
        if (settings.replayGain == ReplayGainMode.OFF) return 0f
        val useAlbum = when (settings.replayGain) {
            ReplayGainMode.ALBUM -> true
            ReplayGainMode.SMART -> sameAlbumAsNeighbour
            else -> false
        }
        val gain = (if (useAlbum) info?.albumGain ?: info?.trackGain else info?.trackGain ?: info?.albumGain)
            ?: return settings.noRgPreampDb
        val peak = if (useAlbum) info?.albumPeak ?: info?.trackPeak else info?.trackPeak ?: info?.albumPeak
        var total = gain + settings.rgPreampDb
        if (settings.preventClipping && peak != null && peak > 0f) {
            val maxGain = -20f * log10(peak)
            if (total > maxGain) total = maxGain
        }
        return total
    }
}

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
    private const val MIN_GAIN = -30f
    private const val MAX_GAIN = 20f

    fun gainDb(settings: AudioSettings, info: ReplayGainInfo?, sameAlbumAsNeighbour: Boolean): Float {
        if (settings.replayGain == ReplayGainMode.OFF) return 0f
        val useAlbum = when (settings.replayGain) {
            ReplayGainMode.ALBUM -> true
            ReplayGainMode.SMART -> sameAlbumAsNeighbour
            else -> false
        }
        // Garbage tags ("+999 dB", NaN) are ignored; real ReplayGain values stay well inside this range.
        fun sane(g: Float?) = g?.takeIf { it.isFinite() && it in MIN_GAIN..MAX_GAIN }
        fun sanePeak(p: Float?) = p?.takeIf { it.isFinite() && it > 0f && it < 100f }
        val gain = (if (useAlbum) sane(info?.albumGain) ?: sane(info?.trackGain) else sane(info?.trackGain) ?: sane(info?.albumGain))
            ?: return settings.noRgPreampDb
        val peak = if (useAlbum) sanePeak(info?.albumPeak) ?: sanePeak(info?.trackPeak) else sanePeak(info?.trackPeak) ?: sanePeak(info?.albumPeak)
        var total = gain + settings.rgPreampDb
        if (settings.preventClipping && peak != null) {
            val maxGain = -20f * log10(peak)
            if (total > maxGain) total = maxGain
        }
        return total.coerceIn(MIN_GAIN, MAX_GAIN)
    }
}

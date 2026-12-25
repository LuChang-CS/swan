package com.luchangcs.swan.core.data.scan

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds

/** Stream info from an outside decoder for files Swan's own tag reader can't measure. */
data class ProbedAudio(val durationMs: Long, val sampleRate: Int?)

/**
 * Optional source of duration / sample rate during scanning (the decoder pack contributes one). Contributed with
 * Hilt `@IntoSet` so core:data doesn't depend on who provides it.
 */
interface AudioProber {
    /** Blocking; null when this prober doesn't handle the file. */
    fun probe(path: String): ProbedAudio?
}

/** Optional PCM source for the waveform of files Android's MediaCodec can't decode (the decoder pack). */
interface LevelSampler {
    /** RMS level (unnormalized) of a short window at each of [points] evenly spaced positions, or null. Blocking. */
    fun levels(path: String, durationMs: Long, points: Int): FloatArray?
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AudioProberModule {
    @Multibinds
    abstract fun probers(): Set<AudioProber>

    @Multibinds
    abstract fun samplers(): Set<LevelSampler>
}

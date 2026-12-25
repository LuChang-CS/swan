package com.luchangcs.swan.core.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

/** Swan's own DSP in the ExoPlayer pipeline, so EQ and ReplayGain behave the same on every phone and output. */
@Singleton
@UnstableApi
class AudioEffects @Inject constructor() {
    private val engine = EffectsEngine()

    var params: EffectsParams
        get() = engine.params
        set(value) { engine.params = value }

    val processor: AudioProcessor = Processor()

    private inner class Processor : BaseAudioProcessor() {
        private var encoding = C.ENCODING_PCM_16BIT
        private var channels = 2
        private var scratch = FloatArray(0)

        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
                return AudioProcessor.AudioFormat.NOT_SET
            }
            encoding = inputAudioFormat.encoding
            channels = inputAudioFormat.channelCount.coerceAtLeast(1)
            engine.configure(inputAudioFormat.sampleRate, channels)
            return inputAudioFormat
        }

        override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
            engine.reset()
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val size = inputBuffer.remaining()
            if (size == 0) return
            val out = replaceOutputBuffer(size)
            if (engine.isNeutral) {
                out.put(inputBuffer).flip()
                return
            }
            val input = inputBuffer.order(ByteOrder.nativeOrder())
            val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
            val samples = size / bytesPerSample
            if (scratch.size < samples) scratch = FloatArray(samples)
            if (encoding == C.ENCODING_PCM_FLOAT) {
                for (i in 0 until samples) scratch[i] = input.float
            } else {
                for (i in 0 until samples) scratch[i] = input.short / 32768f
            }
            engine.process(scratch, samples / channels)
            if (encoding == C.ENCODING_PCM_FLOAT) {
                for (i in 0 until samples) out.putFloat(scratch[i])
            } else {
                for (i in 0 until samples) out.putShort((scratch[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
            out.flip()
        }
    }
}

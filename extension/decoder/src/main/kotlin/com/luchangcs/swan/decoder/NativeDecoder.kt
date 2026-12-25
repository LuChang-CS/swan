package com.luchangcs.swan.decoder

/** JNI bridge to the FFmpeg based decoder in libswandecoder.so. */
internal object NativeDecoder {
    init {
        System.loadLibrary("swandecoder")
    }

    /**
     * Returns [sampleRate, channels, durationUs] of the PCM that [decode] will produce for this file
     * (already capped to what Android can play), or throws IllegalStateException with FFmpeg's message.
     */
    external fun probe(fd: Int): LongArray

    /** FFmpeg codec name of the first audio stream, for display. */
    external fun codecName(fd: Int): String

    /**
     * Decodes interleaved float PCM from [startUs] and writes it to [outFd] until the end of the file or until the
     * reader goes away (or [cancel] is set). Blocking; returns 0 on success or a negative AVERROR.
     */
    external fun decode(inFd: Int, startUs: Long, outFd: Int, outRate: Int, outChannels: Int, cancel: Cancel): Int

    /** Polled by native code between packets. */
    class Cancel {
        @Volatile @JvmField var cancelled: Boolean = false
    }

    /** FFmpeg version string, e.g. "7.1.1". */
    external fun ffmpegVersion(): String
}

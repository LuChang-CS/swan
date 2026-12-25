package com.luchangcs.swan.decoder.api

/** Constants shared by Swan and the decoder pack. */
object DecoderContract {
    const val API_VERSION = 1
    const val ACTION_BIND = "com.luchangcs.swan.decoder.BIND"
    const val PACK_PACKAGE = "com.luchangcs.swan.decoder"

    const val KEY_SAMPLE_RATE = "sample_rate"
    const val KEY_CHANNELS = "channels"
    const val KEY_DURATION_US = "duration_us"
    const val KEY_CODEC = "codec"
    const val KEY_ERROR = "error"

    /** Formats ExoPlayer can't play on its own; songs with these extensions are routed through the pack. */
    val PACK_EXTENSIONS = setOf("ape", "wma", "wv", "dsf", "dff", "tak", "tta", "mpc", "aif", "aiff", "aifc")
}

package com.luchangcs.swan.decoder.api;

/**
 * Decoder pack service: Swan hands over a read-only file descriptor and gets interleaved 32-bit float PCM back
 * through a pipe. No code is loaded across apps, only audio samples cross the process boundary.
 */
interface IDecoderService {
    int apiVersion();

    /** Lower-case file extensions (without the dot) this pack can decode. */
    String[] extensions();

    /**
     * Opens the file and returns its output format: KEY_SAMPLE_RATE, KEY_CHANNELS, KEY_DURATION_US, KEY_CODEC
     * or KEY_ERROR when the file can't be decoded.
     */
    Bundle probe(in ParcelFileDescriptor file);

    /**
     * Decodes from startUs into output (the write end of a pipe) on a background thread, in the format probe()
     * reported. Decoding stops at the end of the file or when the reader closes its end. Returns a session id.
     */
    int start(in ParcelFileDescriptor file, long startUs, in ParcelFileDescriptor output);

    void stop(int session);
}

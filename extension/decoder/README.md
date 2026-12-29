# Swan Decoder Pack (天歌解码扩展包)

An optional companion app that lets Swan play formats Android can't decode on its own:
APE, WMA, WavPack, DSD (DSF / DFF), TAK, TTA, Musepack and AIFF.

## How it works

Swan binds to `DecoderService` (action `com.luchangcs.swan.decoder.BIND`, AIDL in `extension/api`), passes a read-only
file descriptor and the start position, and reads interleaved 32-bit float PCM back through a pipe. Swan wraps that
stream as a WAV file so Media3's own WAV extractor handles duration and seeking. No code is loaded across apps; only
audio samples cross the process boundary.

Output is capped at 192 kHz (DSD is decimated by FFmpeg and halved until it fits) and down-mixed to stereo.

## Building

FFmpeg is not checked in. Build it once with the NDK, then build the APK:

```bash
# FFmpeg 7.1.1 source, e.g. https://github.com/FFmpeg/FFmpeg/archive/refs/tags/n7.1.1.tar.gz
./build_ffmpeg.sh /path/to/FFmpeg-n7.1.1 $ANDROID_HOME/ndk/29.0.14206865   # all ABIs, or list some: arm64-v8a x86_64
cd ../.. && ./gradlew :extension:decoder:assembleRelease
```

The script enables only audio demuxers, audio decoders and libswresample (no GPL or nonfree parts) and writes static
libraries to `src/main/jni/ffmpeg/<abi>`, which `Android.mk` links into `libswandecoder.so`.

## License

The pack's own code is MIT like the rest of Swan. It includes FFmpeg, licensed under the
[LGPL 2.1 or later](https://ffmpeg.org/legal.html); the exact source and build script are in this directory.

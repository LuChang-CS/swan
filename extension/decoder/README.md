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

Use the FFmpeg 7.1.1 source from this decoder's release source bundle, or the
[upstream FFmpeg 7.1.1 archive](https://ffmpeg.org/releases/ffmpeg-7.1.1.tar.xz) for the initial build.
Extract the archive and run these commands from the Swan repository root on Linux, macOS, or WSL.
Install JDK 21, Android SDK Platform 37.1, and NDK 29.0.14206865 for the host running the build.

```bash
bash extension/decoder/build_ffmpeg.sh /path/to/ffmpeg-7.1.1 "$ANDROID_HOME/ndk/29.0.14206865"
bash gradlew :extension:decoder:assembleDebug
```

The script enables audio demuxers, audio decoders and libswresample with GPL and nonfree components disabled.
It writes static libraries for arm64-v8a, armeabi-v7a and x86_64 to `src/main/jni/ffmpeg/<abi>`.
`Android.mk` links them into `libswandecoder.so`. To test a modification, edit the FFmpeg source, then
rerun both commands. The debug APK uses your local debug key, so you can build and test with your own key.
For an upgrade of a locally installed copy, sign with the same key as that copy.

## License

The pack's own code is MIT like the rest of Swan. It includes FFmpeg under
[LGPL 2.1 or later](https://ffmpeg.org/legal.html). The pack's information screen links to the exact
source bundle and displays the license. See the [release guide](../../docs/RELEASING.md#the-decoder-pack)
for what to include when distributing the APK.

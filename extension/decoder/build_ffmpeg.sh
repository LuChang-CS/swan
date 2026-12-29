#!/usr/bin/env bash
# Builds a minimal LGPL FFmpeg (audio demuxers, audio decoders, swresample) as static libraries for the decoder pack.
#
#   ./build_ffmpeg.sh <ffmpeg-source-dir> <android-ndk-dir> [abi ...]
#
# Output goes to src/main/jni/ffmpeg/<abi>/{include,lib}. No GPL or nonfree components are enabled.
set -euo pipefail

FFMPEG_SRC=$(cd "$1" && pwd)
NDK=$(cd "$2" && pwd)
if [ ! -f "$FFMPEG_SRC/RELEASE" ] || [ "$(cat "$FFMPEG_SRC/RELEASE")" != "7.1.1" ]; then
  echo "Expected FFmpeg 7.1.1 source (see extension/decoder/README.md)" >&2
  exit 1
fi
shift 2
ABIS=("$@")
[ ${#ABIS[@]} -eq 0 ] && ABIS=(arm64-v8a armeabi-v7a x86_64)

API=29
HERE=$(cd "$(dirname "$0")" && pwd)
OUT_ROOT="$HERE/src/main/jni/ffmpeg"
case "$(uname -s)" in
  Darwin) HOST=darwin-x86_64 ;;
  Linux) HOST=linux-x86_64 ;;
  *) echo "Unsupported host $(uname -s)"; exit 1 ;;
esac
TOOLCHAIN="$NDK/toolchains/llvm/prebuilt/$HOST"
JOBS=$(getconf _NPROCESSORS_ONLN 2>/dev/null || echo 4)

DEMUXERS="ape,asf,dsf,iff,wv,tak,tta,aiff,mpc,mpc8,wav,w64,caf,mov,matroska,ogg,flac,mp3,aac"
DECODERS="ape,wmav1,wmav2,wmapro,wmalossless,dsd_lsbf,dsd_msbf,dsd_lsbf_planar,dsd_msbf_planar,wavpack,tak,tta,alac,mpc7,mpc8,\
flac,mp3,mp3float,aac,opus,vorbis,ac3,eac3,dca,pcm_s8,pcm_u8,pcm_s16le,pcm_s16be,pcm_s24le,pcm_s24be,pcm_s32le,pcm_s32be,\
pcm_f32le,pcm_f32be,pcm_f64le,pcm_f64be,pcm_alaw,pcm_mulaw"
PARSERS="aac,ac3,dca,flac,mpegaudio,opus,vorbis,tak"

for ABI in "${ABIS[@]}"; do
  case "$ABI" in
    arm64-v8a)   ARCH=aarch64; CPU=armv8-a;  TRIPLE=aarch64-linux-android;     EXTRA=(--enable-neon) ;;
    armeabi-v7a) ARCH=arm;     CPU=armv7-a;  TRIPLE=armv7a-linux-androideabi;  EXTRA=(--enable-neon --enable-thumb) ;;
    x86_64)      ARCH=x86_64;  CPU=x86-64;   TRIPLE=x86_64-linux-android;      EXTRA=(--disable-x86asm) ;;
    *) echo "Unknown ABI $ABI"; exit 1 ;;
  esac
  BUILD="$HERE/build/ffmpeg/$ABI"
  rm -rf "$BUILD" "$OUT_ROOT/$ABI"
  mkdir -p "$BUILD"
  (
    cd "$BUILD"
    "$FFMPEG_SRC/configure" \
      --prefix="$OUT_ROOT/$ABI" \
      --target-os=android --arch=$ARCH --cpu=$CPU --enable-cross-compile \
      --cc="$TOOLCHAIN/bin/$TRIPLE$API-clang" --cxx="$TOOLCHAIN/bin/$TRIPLE$API-clang++" \
      --ar="$TOOLCHAIN/bin/llvm-ar" --nm="$TOOLCHAIN/bin/llvm-nm" --ranlib="$TOOLCHAIN/bin/llvm-ranlib" \
      --strip="$TOOLCHAIN/bin/llvm-strip" --sysroot="$TOOLCHAIN/sysroot" \
      --enable-static --disable-shared --enable-pic \
      --disable-gpl --disable-nonfree --disable-version3 \
      --disable-programs --disable-doc --disable-debug --disable-autodetect --disable-network \
      --disable-everything --disable-avdevice --disable-avfilter --disable-swscale \
      --enable-avformat --enable-avcodec --enable-swresample \
      --enable-demuxer="$DEMUXERS" --enable-decoder="$DECODERS" --enable-parser="$PARSERS" \
      --extra-cflags="-O2 -fPIC" \
      "${EXTRA[@]}"
    make -j"$JOBS"
    make install
  )
  rm -rf "$OUT_ROOT/$ABI/share" "$OUT_ROOT/$ABI/lib/pkgconfig"
  echo "Built FFmpeg for $ABI"
done

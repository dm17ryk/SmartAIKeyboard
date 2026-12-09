#!/usr/bin/env bash
# Builds the on-device language model libraries for arm64-v8a: llama.cpp at the commit in
# LLAMA_CPP_COMMIT with its Hexagon (NPU), OpenCL (GPU) and CPU backends, plus the JNI bridge.
# Every other ABI gets only an empty stub (noabi.c), so the APK still installs there.
# Runs on Linux (or WSL) with Docker, inside Qualcomm's public toolchain image (Android NDK + Hexagon SDK).
#
# Output in $OUT (default native/llm/out):
#   typegrain-llm-<version>.zip      the libraries the app packages (lib/<abi>/*.so)
#   typegrain-llm-<version>.zip.sha256
#   tg_cli                           the same engine as a command line tool, for adb tests
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
COMMIT=$(tr -d '[:space:]' < "$HERE/LLAMA_CPP_COMMIT")
VERSION=${VERSION:-$(cat "$HERE/VERSION" | tr -d '[:space:]')}
IMAGE=ghcr.io/snapdragon-toolchain/arm64-android:v0.8
WORK=${WORK:-$HOME/.cache/typegrain-llm}
OUT=${OUT:-$HERE/out}
NAME=typegrain-llm-$VERSION

mkdir -p "$WORK" "$OUT"
if [ ! -d "$WORK/llama.cpp/.git" ]; then
    git clone --quiet https://github.com/ggml-org/llama.cpp "$WORK/llama.cpp"
fi
git -C "$WORK/llama.cpp" cat-file -e "$COMMIT^{commit}" 2>/dev/null || git -C "$WORK/llama.cpp" fetch --quiet origin
git -C "$WORK/llama.cpp" checkout --quiet --detach "$COMMIT"

rm -rf "$WORK/src" "$WORK/dist"
mkdir -p "$WORK/src"
cp "$HERE"/CMakeLists.txt "$HERE"/*.cpp "$HERE"/*.h "$HERE"/noabi.c "$WORK/src/"

# The same settings as llama.cpp's arm64-android-snapdragon-release preset.
docker run --rm -u "$(id -u):$(id -g)" -v "$WORK:/w" -w /w --platform linux/amd64 "$IMAGE" bash -euo pipefail -c '
FLAGS="-march=armv8.7a+fp16+dotprod+i8mm -fvectorize -ffp-model=fast -fno-finite-math-only -flto -D_GNU_SOURCE"
cmake -S /w/src -B /w/build -G Ninja \
    -DLLAMA_DIR=/w/llama.cpp \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK_ROOT/build/cmake/android.toolchain.cmake \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-34 \
    "-DCMAKE_C_FLAGS=$FLAGS" "-DCMAKE_CXX_FLAGS=$FLAGS" \
    "-DCMAKE_C_FLAGS_RELEASE=-O3 -DNDEBUG" "-DCMAKE_CXX_FLAGS_RELEASE=-O3 -DNDEBUG" \
    -DHEXAGON_SDK_ROOT=$HEXAGON_SDK_ROOT -DHEXAGON_TOOLS_ROOT=$HEXAGON_TOOLS_ROOT \
    -DPREBUILT_LIB_DIR=android_aarch64 \
    -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF -DGGML_OPENCL=ON -DGGML_HEXAGON=ON \
    > /w/configure.log 2>&1 || { tail -40 /w/configure.log; exit 1; }
cmake --build /w/build -j "$(nproc)" > /w/build.log 2>&1 || { grep -m20 -B2 -A8 "error" /w/build.log; exit 1; }
cmake --install /w/build --prefix /w/prefix > /w/install.log 2>&1
mkdir -p /w/dist/lib/arm64-v8a
STRIP=$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip
for lib in /w/prefix/lib/*.so; do
    case "$(basename "$lib")" in
        libggml-htp-*) cp "$lib" /w/dist/lib/arm64-v8a/ ;;   # Hexagon DSP code: not an arm64 ELF
        *) "$STRIP" --strip-unneeded -o "/w/dist/lib/arm64-v8a/$(basename "$lib")" "$lib" ;;
    esac
done
"$STRIP" --strip-unneeded -o /w/dist/tg_cli /w/prefix/bin/tg_cli
CLANG=$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin/clang
for target in armeabi-v7a:armv7a-linux-androideabi24 x86:i686-linux-android24 x86_64:x86_64-linux-android24; do
    abi=${target%%:*}
    mkdir -p /w/dist/lib/$abi
    "$CLANG" --target=${target#*:} -shared -nostdlib -Wl,-z,max-page-size=16384 \
        -o /w/dist/lib/$abi/libtypegrain_noabi.so /w/src/noabi.c
done
'

(cd "$WORK/dist" && rm -f "$OUT/$NAME.zip" && zip -q -r "$OUT/$NAME.zip" lib)
cp "$WORK/dist/tg_cli" "$OUT/tg_cli"
(cd "$OUT" && sha256sum "$NAME.zip" > "$NAME.zip.sha256")
echo "llama.cpp $COMMIT"
ls -laR "$WORK/dist/lib"
cat "$OUT/$NAME.zip.sha256"

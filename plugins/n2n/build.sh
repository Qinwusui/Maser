#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
VERSION="${1:-1}"
[[ "$VERSION" =~ ^[1-9][0-9]*$ ]] && (( ${#VERSION} <= 10 && VERSION <= 2147483647 )) || { echo 'version must be a positive 32-bit integer' >&2; exit 2; }
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home}"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
NDK="${ANDROID_NDK_HOME:-$SDK/ndk/27.3.13750724}"
CMAKE="${CMAKE:-$SDK/cmake/3.31.6/bin/cmake}"
NINJA="${NINJA:-$SDK/cmake/3.31.6/bin/ninja}"
BUILD_TOOLS="${BUILD_TOOLS:-$SDK/build-tools/36.0.0}"
ANDROID_JAR="${ANDROID_JAR:-$SDK/platforms/android-36/android.jar}"
OUT="$ROOT/plugins/n2n/build"
mkdir -p "$OUT/api" "$OUT/classes" "$OUT/dex" "$OUT/lib"
# Remove only our generated files so that stale classes/libraries cannot enter a release.
find "$OUT/api" "$OUT/classes" "$OUT/dex" "$OUT/lib" -type f -delete
"$JAVA_HOME/bin/javac" --release 8 -d "$OUT/api" "$ROOT"/vpn-api/src/main/java/xyz/liusui/maser/vpn/*.java
"$JAVA_HOME/bin/jar" --create --file "$OUT/api.jar" -C "$OUT/api" .
find "$ROOT/plugins/n2n/src" -name '*.java' -print > "$OUT/sources.list"
"$JAVA_HOME/bin/javac" --release 8 -cp "$ANDROID_JAR:$OUT/api.jar" -d "$OUT/classes" @"$OUT/sources.list"
"$JAVA_HOME/bin/jar" --create --file "$OUT/plugin-classes.jar" -C "$OUT/classes" .
JAVA_HOME="$JAVA_HOME" "$BUILD_TOOLS/d8" --release --min-api 24 --lib "$ANDROID_JAR" --classpath "$OUT/api.jar" --output "$OUT/dex" "$OUT/plugin-classes.jar"
"$CMAKE" -S "$ROOT/plugins/n2n" -B "$OUT/native" -G Ninja \
    -DCMAKE_MAKE_PROGRAM="$NINJA" -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-24 -DCMAKE_BUILD_TYPE=Release -DN2N_BUILD_TESTS=OFF
"$CMAKE" --build "$OUT/native" --parallel 8
cp "$OUT/native/libmaser_n2n.so" "$OUT/lib/"
strippers=("$NDK"/toolchains/llvm/prebuilt/*/bin/llvm-strip)
[[ ${#strippers[@]} == 1 && -x "${strippers[0]}" ]] || { echo 'Cannot select the NDK llvm-strip tool' >&2; exit 1; }
"${strippers[0]}" --strip-unneeded "$OUT/lib/libmaser_n2n.so"
python3 "$ROOT/tools/pack-vpn.py" n2n "$VERSION" xyz.liusui.maser.plugins.n2n.N2nEngine "$OUT/dex" "$OUT/lib"

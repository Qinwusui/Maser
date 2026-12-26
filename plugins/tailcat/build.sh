#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
VERSION="${1:-1}"
[[ "$VERSION" =~ ^[1-9][0-9]*$ ]] || { echo 'version must be a positive integer' >&2; exit 2; }
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25}"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
NETWORK_ROOT="${TAILCAT_NETWORK_ROOT:-$HOME/projects/tailcat-network}"
if [[ -z "${TAILCAT_NETWORK_ROOT:-}" && ! -f "$NETWORK_ROOT/VERSION" ]]; then
    NETWORK_ROOT="${TAILCAT_HOME:-$HOME/projects/anki-tailcat}/tailcat-network"
fi
AAR="${TAILCAT_ENGINE_AAR:-$NETWORK_ROOT/dist/tailcatengine.aar}"
BT="${ANDROID_BUILD_TOOLS:-$SDK/build-tools/36.0.0}"
ANDROID_JAR="${ANDROID_JAR:-$SDK/platforms/android-36/android.jar}"
OUT="$ROOT/plugins/tailcat/build"
if [[ -f "$(dirname "$AAR")/dev-trust.txt" ]]; then
    export MASER_DEV_PLUGIN=1
    OUT="$ROOT/plugins/tailcat/build-dev"
fi
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/spi" "$OUT/dex" "$OUT/lib"
unzip -p "$AAR" classes.jar > "$OUT/binding.jar"
unzip -p "$AAR" jni/arm64-v8a/libgojni.so > "$OUT/lib/libgojni.so"
[[ -s "$OUT/lib/libgojni.so" ]] || { echo 'AAR lacks arm64 JNI' >&2; exit 1; }
"$JAVA_HOME/bin/javac" --release 8 -d "$OUT/spi" "$ROOT"/vpn-api/src/main/java/xyz/liusui/maser/vpn/*.java
"$JAVA_HOME/bin/javac" --release 8 -cp "$ANDROID_JAR:$OUT/binding.jar:$OUT/spi" -d "$OUT/classes" $(find "$ROOT/plugins/tailcat/src" -name '*.java')
"$JAVA_HOME/bin/jar" cf "$OUT/plugin-classes.jar" -C "$OUT/classes" .
JAVA_HOME="$JAVA_HOME" "$BT/d8" --min-api 24 --lib "$ANDROID_JAR" --classpath "$OUT/spi" --output "$OUT/dex" "$OUT/plugin-classes.jar" "$OUT/binding.jar"
python3 "$ROOT/tools/pack-vpn.py" tailcat "$VERSION" xyz.liusui.maser.tailcat.TailcatPlugin "$OUT/dex" "$OUT/lib"

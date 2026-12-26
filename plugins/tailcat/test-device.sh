#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25}"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
BT="${ANDROID_BUILD_TOOLS:-$SDK/build-tools/36.0.0}"
ANDROID_JAR="${ANDROID_JAR:-$SDK/platforms/android-36/android.jar}"
OUT="$ROOT/plugins/tailcat/build"
ADB=("${ADB_BIN:-$SDK/platform-tools/adb}")
if [[ -n "${ANDROID_SERIAL:-}" ]]; then ADB+=(-s "$ANDROID_SERIAL"); fi
[[ "$("${ADB[@]}" shell getprop ro.product.cpu.abi | tr -d '\r')" == arm64-v8a ]] || { echo 'arm64 Android device required' >&2; exit 1; }
mkdir -p "$OUT/test-classes" "$OUT/test-dex" "$OUT/device"
"$JAVA_HOME/bin/javac" --release 8 -cp "$ANDROID_JAR" -d "$OUT/test-classes" "$ROOT"/vpn-api/src/main/java/xyz/liusui/maser/vpn/*.java "$ROOT/plugins/tailcat/tests/DeviceChecks.java"
"$JAVA_HOME/bin/jar" cf "$OUT/test-classes.jar" -C "$OUT/test-classes" .
JAVA_HOME="$JAVA_HOME" "$BT/d8" --min-api 24 --lib "$ANDROID_JAR" --output "$OUT/test-dex" "$OUT/test-classes.jar"
"$JAVA_HOME/bin/jar" cf "$OUT/device/checks.jar" -C "$OUT/test-dex" classes.dex
unzip -p "$ROOT/build/plugins/tailcat-${1:-1}.mvpn" plugin.jar > "$OUT/device/plugin.jar"
unzip -p "$ROOT/build/plugins/tailcat-${1:-1}.mvpn" lib/arm64-v8a/libgojni.so > "$OUT/device/libgojni.so"
rm -f "$OUT/device/test-tls.p12"
if [[ ! -f "$OUT/device/test-tls.p12" ]]; then
    "$JAVA_HOME/bin/keytool" -genkeypair -alias test -keyalg EC -groupname secp256r1 -dname CN=localhost -ext SAN=ip:127.0.0.1,dns:localhost -validity 2 -storetype PKCS12 -keystore "$OUT/device/test-tls.p12" -storepass tailcat-test -keypass tailcat-test >/dev/null 2>&1
fi
REMOTE="/data/local/tmp/maser-tailcat-check-$$"
trap '"${ADB[@]}" shell rm -rf "$REMOTE" >/dev/null' EXIT
"${ADB[@]}" shell mkdir -p "$REMOTE/lib"
"${ADB[@]}" push "$OUT/device/checks.jar" "$OUT/device/plugin.jar" "$REMOTE/" >/dev/null
"${ADB[@]}" push "$OUT/device/test-tls.p12" "$REMOTE/" >/dev/null
"${ADB[@]}" push "$OUT/device/libgojni.so" "$REMOTE/lib/" >/dev/null
"${ADB[@]}" shell chmod 444 "$REMOTE/checks.jar" "$REMOTE/plugin.jar"
STATUS=0
"${ADB[@]}" shell "CLASSPATH=$REMOTE/checks.jar app_process /system/bin xyz.liusui.maser.tailcat.tests.DeviceChecks $REMOTE" || STATUS=$?
"${ADB[@]}" shell cat "$REMOTE/result.txt"
exit "$STATUS"

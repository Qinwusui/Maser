#!/bin/bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
SDK="${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}"
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home}"
ADB="${ADB:-$SDK/platform-tools/adb}"
SERIAL="${ANDROID_SERIAL:-emulator-5554}"
OUT="$ROOT/plugins/n2n/build"
REMOTE=/data/local/tmp/maser-n2n-plugin-test-$$
PORT="${N2N_TEST_PORT:-19674}"
"$SDK/cmake/3.31.6/bin/cmake" -S "$ROOT/plugins/n2n" -B "$OUT/native" -DN2N_BUILD_TESTS=ON
"$SDK/cmake/3.31.6/bin/cmake" --build "$OUT/native" --target n2n_test_supernode --parallel 8
mkdir -p "$OUT/test-classes" "$OUT/test-dex"
"$JAVA_HOME/bin/javac" --release 8 -cp "$SDK/platforms/android-36/android.jar:$OUT/api.jar" -d "$OUT/test-classes" "$ROOT/plugins/n2n/tests/PluginIntegration.java"
"$JAVA_HOME/bin/jar" --create --file "$OUT/test-classes.jar" -C "$OUT/test-classes" . -C "$OUT/api" .
JAVA_HOME="$JAVA_HOME" "$SDK/build-tools/36.0.0/d8" --min-api 24 --lib "$SDK/platforms/android-36/android.jar" --output "$OUT/test-dex" "$OUT/test-classes.jar"
"$JAVA_HOME/bin/jar" --create --file "$OUT/test-runner.jar" -C "$OUT/test-dex" .
python3 - "$ROOT/build/plugins/n2n-1.mvpn" "$OUT/plugin.jar" <<'PY'
import sys,zipfile
with zipfile.ZipFile(sys.argv[1]) as z: open(sys.argv[2], 'wb').write(z.read('plugin.jar'))
PY
if [[ "$SERIAL" == *:* ]]; then "$ADB" connect "$SERIAL"; fi
"$ADB" -s "$SERIAL" shell mkdir -p "$REMOTE"
"$ADB" -s "$SERIAL" push "$OUT/plugin.jar" "$OUT/test-runner.jar" "$OUT/lib/libmaser_n2n.so" "$OUT/native/n2n_test_supernode" "$REMOTE/"
python3 - "$OUT/communities" <<'PYGEN'
import sys
with open(sys.argv[1], 'w') as f:
    for cipher in ['AESCBC', 'ChaCha20', 'Speck', 'Twofish']:
        for header in ['false','true']: f.write('test-'+cipher+header+'\n')
PYGEN
"$ADB" -s "$SERIAL" push "$OUT/communities" "$REMOTE/communities"
cat > "$OUT/run-remote.sh" <<'REMOTE_SCRIPT'
#!/system/bin/sh
cd "$1" || exit 1
export LD_LIBRARY_PATH="$1"
./n2n_test_supernode -f -p "$2" -t "$(( $2 + 2 ))" -u 1 -g 1 -c communities > supernode.log 2>&1 &
snpid=$!
trap 'kill "$snpid" 2>/dev/null' EXIT
sleep 1
if ! kill -0 "$snpid"; then echo 1 > exit-code; exit 1; fi
export CLASSPATH="$1/test-runner.jar"
app_process -Xcheck:jni /system/bin PluginIntegration "$1" "$2" > result.log 2>&1
result=$?
echo "$result" > exit-code
exit "$result"
REMOTE_SCRIPT
"$ADB" -s "$SERIAL" push "$OUT/run-remote.sh" "$REMOTE/"
"$ADB" -s "$SERIAL" shell "chmod 755 $REMOTE/n2n_test_supernode $REMOTE/run-remote.sh; chmod 444 $REMOTE/plugin.jar $REMOTE/test-runner.jar; nohup $REMOTE/run-remote.sh $REMOTE $PORT > $REMOTE/launcher.log 2>&1 < /dev/null &"
for ((attempt=0; attempt<120; attempt++)); do
    if [[ "$SERIAL" == *:* ]]; then "$ADB" connect "$SERIAL" >/dev/null 2>&1 || true; fi
    result=$("$ADB" -s "$SERIAL" shell "cat $REMOTE/exit-code 2>/dev/null" 2>/dev/null | tr -d '\r') || true
    if [[ "$result" =~ ^[0-9]+$ ]]; then
        "$ADB" -s "$SERIAL" shell "cat $REMOTE/result.log $REMOTE/launcher.log $REMOTE/supernode.log"
        exit "$result"
    fi
    sleep 2
done
echo "Timed out; inspect $REMOTE/result.log on $SERIAL" >&2
exit 1

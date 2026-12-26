#!/bin/bash
# Isolated, ephemeral AVD. Never replace another project’s test device or remove a preexisting image.
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}" JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25}"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
package=system-images/android-36/google_apis_ps16k/arm64-v8a
image="$ANDROID_HOME/$package"
name="MaserTmp16K_$$"
port=${MASER_TEST_PORT:-5584}
[[ "$port" =~ ^[0-9]+$ && "$port" -ge 5554 && "$port" -le 5682 && $((port%2)) -eq 0 ]]
export ANDROID_SERIAL="emulator-$port"
# Isolate this test and avoid mDNS auto-discovery of physical devices.
export ADB_MDNS=0 ADB_MDNS_AUTO_CONNECT=0
export ANDROID_ADB_SERVER_PORT="${MASER_TEST_ADB_PORT:-5059}"
unset ADB_SERVER_SOCKET ANDROID_ADB_SERVER_ADDRESS
[[ "$ANDROID_ADB_SERVER_PORT" =~ ^[0-9]+$ && "$ANDROID_ADB_SERVER_PORT" != 5037 ]]
if lsof -nP -iTCP:"$ANDROID_ADB_SERVER_PORT" -sTCP:LISTEN >/dev/null; then echo 'Test adb port in use' >&2; exit 1; fi
log="$PWD/build/check-16k"
mkdir -p "$log"
created=0; ownImage=0; pid=
cleanup() {
    local ret=$?
    trap - EXIT INT TERM
    set +e
    if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
        if [[ "$(adb -s "$ANDROID_SERIAL" emu avd name 2>/dev/null | head -1 | tr -d '\r')" == "$name" ]]; then
            adb -s "$ANDROID_SERIAL" emu kill
        else
            kill -TERM "$pid" 2>/dev/null
        fi
        for i in {1..45}; do kill -0 "$pid" 2>/dev/null || break; sleep 1; done
        if kill -0 "$pid" 2>/dev/null; then kill -TERM "$pid"; fi
        wait "$pid" 2>/dev/null
    fi
    if [[ $created == 1 ]]; then
        avdmanager delete avd -n "$name" || ret=1
        if emulator -list-avds | grep -Fxq "$name"; then echo 'Temporary AVD was not removed' >&2; ret=1; fi
    fi
    if [[ $ownImage == 1 && -d "$image" ]]; then
        if avdmanager list avd | grep -Fq 'google_apis_ps16k/arm64-v8a'; then
            echo 'System image now shared, retained.'
        else
            android sdk remove "$package" || ret=1
            if [[ -d "$image" ]]; then ret=1; fi
        fi
    fi
    adb kill-server >/dev/null 2>&1
    exit "$ret"
}
trap cleanup EXIT
trap 'exit 130' INT TERM
if adb devices | awk '{print $1}' | grep -Fxq "$ANDROID_SERIAL"; then echo 'Already in use' >&2; exit 1; fi
if emulator -list-avds | grep -Fxq "$name"; then exit 1; fi
if [[ ! -d "$image" ]]; then
    ownImage=1
    android sdk install "$package"
fi
printf 'no\n' | avdmanager create avd --name "$name" --package 'system-images;android-36;google_apis_ps16k;arm64-v8a' --device pixel_6
created=1
emulator -avd "$name" -port "$port" -no-window -no-audio -no-boot-anim -no-snapshot -gpu software -cores 2 -memory 2048 >"$log/emulator.log" 2>&1 &
pid=$!
for i in {1..180}; do
    kill -0 "$pid" || { tail -18 "$log/emulator.log"; exit 1; }
    if [[ "$(adb -s "$ANDROID_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then break; fi
    sleep 2
done
[[ "$(adb -s "$ANDROID_SERIAL" emu avd name | head -1 | tr -d '\r')" == "$name" ]]
page=$(adb -s "$ANDROID_SERIAL" shell getconf PAGE_SIZE | tr -d '\r')
abi=$(adb -s "$ANDROID_SERIAL" shell getprop ro.product.cpu.abi | tr -d '\r')
api=$(adb -s "$ANDROID_SERIAL" shell getprop ro.build.version.sdk | tr -d '\r')
printf '%s: API=%s ABI=%s PAGE_SIZE=%s\n' "$name" "$api" "$abi" "$page" | tee "$log/device.txt"
[[ "$page" == 16384 && "$abi" == arm64-v8a && "$api" == 36 ]]
run_test() {
    local file=$1; shift
    "$@" >"$log/$file.log" 2>&1 || { tail -28 "$log/$file.log"; return 1; }
    tail -8 "$log/$file.log"
}
failed=0
run_test dynamic tools/test-plugins.sh "$ANDROID_SERIAL" || failed=1
run_test n2n plugins/n2n/tests/run-android.sh || failed=1
run_test tailcat plugins/tailcat/test-device.sh 1 || failed=1
if [[ "${1:-}" == --local ]]; then
    ruby "${TAILCAT_HOME:-$HOME/projects/anki-tailcat}/scripts/android-ui-driver.rb" "$ANDROID_SERIAL" network wifi-on
    for i in {1..30}; do adb -s "$ANDROID_SERIAL" shell ip -4 addr show wlan0 | grep -q 'inet ' && break; sleep 1; done
    run_test registry tools/test-plugins.sh "$ANDROID_SERIAL" --local || failed=1
fi
exit "$failed"

#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25}" ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
serial=${1:-emulator-5554}
[[ "$serial" =~ ^emulator-[0-9]+$ ]] || { echo 'Dedicated local ARM64 emulator required' >&2; exit 2; }
driver="${TAILCAT_HOME:-$HOME/projects/anki-tailcat}/scripts/android-ui-driver.rb"
method=signedPluginsAndProcessReplacement
if [[ "${2:-}" == "--local" ]]; then
    tools/build-vpn-dev.sh :app:assembleDebugAndroidTest
    method=downloadFromLocalRegistry
else
    go run tools/vpntest/fixtures.go
    ./gradlew --max-workers=3 -Pmaser.debugVpnPublicKey="$(cat build/vpn-test.pub)" -Pmaser.debugApiBaseUrl=https://127.0.0.1:18443 :app:assembleDebug :app:assembleDebugAndroidTest
fi
adb -s "$serial" wait-for-device
adb -s "$serial" shell 'getprop ro.build.version.sdk; getprop ro.product.cpu.abi; getconf PAGE_SIZE'
for apk in app/build/outputs/apk/{debug/app-debug,androidTest/debug/app-debug-androidTest}.apk; do
    ruby "$driver" "$serial" install "$apk" || { adb -s "$serial" wait-for-device; ruby "$driver" "$serial" install "$apk"; }
done
log="build/vpn-$method.log"
# A transport reset can produce no instrumentation result. Retry only that case,
# never failed/skipped test results or app process crashes.
for attempt in 1 2 3; do
    adb -s "$serial" wait-for-device
    adb -s "$serial" shell am instrument -w -e class "xyz.liusui.maser.n2n.vpn.DynamicEngineTest#$method" xyz.liusui.maser.n2n.test/androidx.test.runner.AndroidJUnitRunner | tee "$log" || true
    if grep -q 'OK (1 test)' "$log"; then exit 0; fi
    if grep -Eq 'FAILURES|INSTRUMENTATION_|Error in |Exception|AssertionError|OK \(0 test' "$log"; then exit 1; fi
done
echo "Missing instrumentation result for $method" >&2
exit 1

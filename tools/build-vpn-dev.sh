#!/bin/bash
# Trust only this Mac's isolated proxy on the emulator loopback alias, and only in debug builds.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@25}" ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
dev=${MASER_DEV_DIR:-$HOME/projects/maser-server/data/vpn-dev}
out=build/vpn-debug
mkdir -p "$out"/{res/raw,res/xml,test-assets}
cp "$dev/tls/ca.crt" "$out/res/raw/maser_vpn_dev_ca.crt"
cat > "$out/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application android:networkSecurityConfig="@xml/maser_dev_tls" /></manifest>
XML
cat > "$out/res/xml/maser_dev_tls.xml" <<'XML'
<network-security-config>
  <base-config cleartextTrafficPermitted="false"><trust-anchors><certificates src="system" /></trust-anchors></base-config>
  <domain-config cleartextTrafficPermitted="false"><domain>10.0.2.2</domain><trust-anchors><certificates src="@raw/maser_vpn_dev_ca" /></trust-anchors></domain-config>
</network-security-config>
XML
python3 - "$dev/smoke.json" "$out/test-assets/registry.json" <<'PY'
from pathlib import Path
import json,sys
assets=json.loads(Path(sys.argv[1]).read_text())['assets']
assert {a['engineId'] for a in assets} == {'n2n','tailcat'}
Path(sys.argv[2]).write_text(json.dumps(assets))
PY
./gradlew --max-workers=3 -Pmaser.localVpn=true -Pmaser.debugVpnPublicKey="$(cat "$dev/signing.pub")" -Pmaser.debugApiBaseUrl=https://10.0.2.2:18443 :app:assembleDebug "$@"

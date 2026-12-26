#!/usr/bin/env bash
set -euo pipefail
umask 077
for name in MASER_KEYSTORE_B64 MASER_KEY_ALIAS MASER_KEY_PASSWORD MASER_STORE_PASSWORD \
            MASER_API_BASE_URL MASER_PATCH_PUBLIC_KEY MASER_VPN_PUBLIC_KEY MASER_CERTIFICATE_SHA256; do
    [[ -n "${!name:-}" ]] || { echo "::error::Missing android-release setting: $name"; exit 1; }
done
[[ "$GITHUB_REF_NAME" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]
export MASER_KEYSTORE_FILE
MASER_KEYSTORE_FILE=$(mktemp "${RUNNER_TEMP:?}/maser-key.XXXXXXXX")
trap 'rm -f -- "$MASER_KEYSTORE_FILE"' EXIT
printf %s "$MASER_KEYSTORE_B64" | base64 --decode > "$MASER_KEYSTORE_FILE"
unset MASER_KEYSTORE_B64
./gradlew --no-daemon --no-build-cache --no-configuration-cache --max-workers=3 :app:assembleRelease
unset MASER_KEY_ALIAS MASER_KEY_PASSWORD MASER_STORE_PASSWORD
apk=app/build/outputs/apk/release/app-release.apk
tools/verify-release.sh "$apk"
"$ANDROID_HOME/build-tools/36.0.0/aapt2" dump badging "$apk" > "$RUNNER_TEMP/maser-badging"
grep -F "versionName='${GITHUB_REF_NAME#v}'" "$RUNNER_TEMP/maser-badging"
mkdir -p build/release-assets
cp "$apk" "build/release-assets/Maser-$GITHUB_REF_NAME-arm64-v8a.apk"

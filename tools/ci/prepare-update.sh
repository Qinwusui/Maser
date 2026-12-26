#!/usr/bin/env bash
# Only a verified APK from the previous non-draft GitHub release can become a base.
set -euo pipefail
[[ "$GITHUB_REF_NAME" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]
out=build/release-assets
target="$out/Maser-$GITHUB_REF_NAME-arm64-v8a.apk"
test -s "$target"
work=$(mktemp -d "${RUNNER_TEMP:?}/maser-delta.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
previous=$(gh release list --repo "$GITHUB_REPOSITORY" --exclude-drafts --exclude-pre-releases \
    --limit 1 --json tagName --jq '.[0].tagName // empty')
if [[ -n "$previous" ]]; then
    [[ "$previous" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]
    old="$work/Maser-$previous-arm64-v8a.apk"
    gh release download "$previous" --repo "$GITHUB_REPOSITORY" --pattern "${old##*/}" --dir "$work"
    unset GH_TOKEN
    tools/verify-release.sh "$old"
    code() {
        "$ANDROID_HOME/build-tools/36.0.0/aapt2" dump badging "$1" | sed -n "s/^package: .*versionCode='\([0-9]*\)'.*/\1/p"
    }
    base_code=$(code "$old"); new_code=$(code "$target")
    [[ "$base_code" =~ ^[1-9][0-9]*$ && "$new_code" =~ ^[1-9][0-9]*$ ]]
    (( new_code > base_code )) || { echo '::error::Bump versionCode before releasing'; exit 1; }
    if ! command -v bsdiff >/dev/null; then
        sudo apt-get update -qq && sudo apt-get install -y --no-install-recommends bsdiff
    fi
    delta="$out/Maser-$previous-to-$GITHUB_REF_NAME.bsdiff"
    bsdiff "$old" "$target" "$delta"
    src=vpnlib/src/main/cpp/bspatch
    cc -O2 -DBZ_NO_STDIO -I "$src" -I "$src/bzip2" tools/bspatch_host.c "$src/bspatch.c" "$src"/bzip2/*.c -o "$work/apply"
    "$work/apply" "$old" "$delta" "$work/restored.apk"
    cmp "$target" "$work/restored.apk"
    printf 'baseVersionCode=%s\nbaseApkSha256=%s\nversionCode=%s\n' \
        "$base_code" "$(sha256sum "$old" | cut -d' ' -f1)" "$new_code" > "$out/bsdiff-base.txt"
else
    echo 'First GitHub release: no previous published APK; preparing full package only.'
fi
(cd "$out" && sha256sum ./* > SHA256SUMS)

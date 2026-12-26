#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d "${TMPDIR:-/tmp}/maser-bspatch.XXXXXX")
trap 'find "$tmp" -depth -delete' EXIT HUP INT TERM
src=vpnlib/src/main/cpp/bspatch
fixture=app/src/test/resources/updates
"${CC:-cc}" -O2 -DBZ_NO_STDIO -I "$src" -I "$src/bzip2" \
  tools/bspatch_host.c "$src/bspatch.c" "$src"/bzip2/*.c -o "$tmp/bspatch"
"$tmp/bspatch" "$fixture/base.apk" "$fixture/update.bsdiff" "$tmp/target.apk"
cmp "$fixture/new.apk" "$tmp/target.apk"
# Trailing compressed data must not be accepted, even after the correct decoded output.
cp "$fixture/update.bsdiff" "$tmp/trailing.bsdiff"
printf X >> "$tmp/trailing.bsdiff"
if "$tmp/bspatch" "$fixture/base.apk" "$tmp/trailing.bsdiff" "$tmp/invalid.apk"; then exit 1; fi
[ ! -e "$tmp/invalid.apk" ]
# Truncation must not leave a writable partial output.
length=$(wc -c < "$fixture/update.bsdiff")
dd if="$fixture/update.bsdiff" of="$tmp/truncated.bsdiff" bs=1 count="$((length - 4))" 2>/dev/null
if "$tmp/bspatch" "$fixture/base.apk" "$tmp/truncated.bsdiff" "$tmp/truncated.apk"; then exit 1; fi
[ ! -e "$tmp/truncated.apk" ]
printf 'Native BSDIFF40: Go mpatch-tool roundtrip, trailing-data and truncation checks passed.\n'

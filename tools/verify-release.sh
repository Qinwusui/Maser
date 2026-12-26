#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
apk=${1:-app/build/outputs/apk/release/app-release.apk}
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}
bt="$sdk/build-tools/${MASER_BUILD_TOOLS:-36.0.0}"
ndk="$sdk/ndk/27.3.13750724"
reader=$(find "$ndk/toolchains/llvm/prebuilt" -name llvm-readelf -print | head -n 1)
[ -x "$reader" ]
tmp=$(mktemp -d "${TMPDIR:-/tmp}/maser-release.XXXXXX")
trap 'find "$tmp" -depth -delete' EXIT HUP INT TERM
"$bt/apksigner" verify --verbose --print-certs "$apk" > "$tmp/signature"
# The certificate subject can include personal data; never log it in CI.
grep '^Verified using' "$tmp/signature" || true
grep -q 'APK Signature Scheme v2): true' "$tmp/signature"
grep -q 'APK Signature Scheme v3): true' "$tmp/signature"
expected=${MASER_CERTIFICATE_SHA256:-}
if [ -z "$expected" ] && [ -f keystore.properties ]; then
    expected=$(sed -n 's/^certificateSha256=//p' keystore.properties)
fi
printf '%s\n' "$expected" | grep -Eq '^[0-9a-fA-F]{64}$' || { echo 'Provide MASER_CERTIFICATE_SHA256 or certificateSha256 in keystore.properties.' >&2; exit 1; }
grep -Fxiq "Signer #1 certificate SHA-256 digest: $expected" "$tmp/signature"
"$bt/zipalign" -c -P 16 4 "$apk"
printf '\nZIP 16 KiB alignment verified.\n'
"$bt/aapt2" dump badging "$apk" > "$tmp/badging"
grep -E "^package: name='xyz\.liusui\.maser\.n2n'|^targetSdkVersion:'36'|^minSdkVersion:'24'|FOREGROUND_SERVICE_SPECIAL_USE|^native-code: 'arm64-v8a'" "$tmp/badging"
grep -q "^package: name='xyz\.liusui\.maser\.n2n'" "$tmp/badging"
grep -q "^minSdkVersion:'24'" "$tmp/badging"
grep -q "^targetSdkVersion:'36'" "$tmp/badging"
grep -q "^uses-permission: name='android.permission.FOREGROUND_SERVICE_SPECIAL_USE'" "$tmp/badging"
"$bt/aapt2" dump xmltree "$apk" --file AndroidManifest.xml > "$tmp/manifest"
grep 'usesCleartextTraffic.*=false' "$tmp/manifest"
grep -q 'xyz.liusui.maser.n2n.fileprovider' "$tmp/manifest"
grep -q 'n2n_virtual_lan_vpn' "$tmp/manifest"
if grep -Eq 'name.*(READ_EXTERNAL_STORAGE|WRITE_EXTERNAL_STORAGE|ACCESS_FINE_LOCATION|ACCESS_COARSE_LOCATION|READ_PHONE_STATE)' "$tmp/manifest"; then
    printf 'Unexpected legacy permission in manifest\n' >&2; exit 1
fi
ruby - "$apk" "$reader" "$tmp" <<'RUBY'
apk, readelf, tmp = ARGV
names = IO.popen(['unzip', '-Z1', apk], &:read).lines.map(&:strip).grep(/\.so\z/)
abort 'No libraries' if names.empty?
abort 'Embedded VPN engine in host' if names.any? { |n| n.match?(%r{/(libmaser_n2n|libgojni|libedge_jni|libedge_v3|libuip|libslog)\.so$}) }
abort 'Missing host patch library' unless names.include?('lib/arm64-v8a/libmaser_bspatch.so')
names.each_with_index do |name, index|
  abort "Unexpected native APK entry: #{name}" unless name.match?(%r{\Alib/arm64-v8a/[^/]+\.so\z})
  elf = File.join(tmp, "elf#{index}")
  bytes = IO.popen(['unzip', '-p', apk, name], 'rb', &:read)
  abort "Could not read #{name}" unless $?.success?
  File.binwrite(elf, bytes)
  info = IO.popen([readelf, '-h', '-lW', '-d', elf], &:read)
  abort "Invalid ELF: #{name}" unless $?.success? && info.match?(/Machine:\s*AArch64/) && info.match?(/Class:\s*ELF64/)
  align = info.lines.select { |line| line.lstrip.start_with?('LOAD ') }.map { |line| Integer(line.split.last) }
  abort "Invalid PT_LOAD alignment: #{name}" if align.empty? || align.any? { |n| n < 0x4000 || (n & (n - 1)) != 0 }
  abort "Unexpected OpenSSL dependency: #{name}" if name.include?('libcrypto') || info.match?(/NEEDED.*\[(libssl|libcrypto)\./)
  puts "#{name}: ELF64 AArch64, PT_LOAD #{align.map { |n| format('0x%x', n) }.join(', ')}"
end
puts "Verified #{names.size} native libraries."
RUBY
shasum -a 256 "$apk"

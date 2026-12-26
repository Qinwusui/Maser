# N2N downloadable VPN plugin

Entry class: `xyz.liusui.maser.plugins.n2n.N2nEngine` (host API 1, protocol 1,
Android API 24+, arm64-v8a). The host's verified DexClassLoader must include the
plugin's native directory. The plugin loads `libmaser_n2n.so` itself.

Build without Gradle or signing credentials:

```sh
plugins/n2n/build.sh 1
python3 plugins/n2n/tests/verify-package.py
ANDROID_SERIAL=emulator-5554 plugins/n2n/tests/run-android.sh
```

`build.sh` compiles the host SPI to a compile-only JAR, compiles Java with javac,
converts only plugin classes using D8, builds native sources with standalone
CMake/NDK, and calls `tools/pack-vpn.py`. Output:
`build/plugins/n2n-1.mvpn`. This upload bundle is intentionally unsigned; the
registry supplies the detached release signature. No JKS or APK is needed.

Environment overrides: `JAVA_HOME`, `ANDROID_SDK_ROOT`/`ANDROID_HOME`,
`ANDROID_NDK_HOME`, `CMAKE`, `NINJA`, `BUILD_TOOLS`, `ANDROID_JAR`.
Default tooling is JDK 25, SDK build-tools 36.0.0, NDK 27.3.13750724 and CMake
3.31.6. Production builds explicitly disable optional test targets.

## Configuration and bridge

Start accepts the existing flat Connect JSON: `supernodeAddr`, `community`,
`encryptionKey`, `encryptionMode`, `headerEnc`, `version`, `mtu`, `ipMode`,
`netmask`. Version 3 and dynamic mode 1 implement current server sessions.
Static mode 0 additionally requires `ipAddr`.

Supported payload modes: AES-CBC, ChaCha20, Speck (also Speck-CTR), Twofish.
Existing header handling is retained exactly: Java false/true maps to native
0/2. Encrypted headers require a community configured on the supernode.

EdgeCmd and EdgeStatus are copied from vpnlib under `src/.../n2n/model`, with
plugin-local packages. The settings-model constructor is removed from the
EdgeCmd copy so no application model is needed; its IPv4 helpers also reject
trailing dots. Host SPI classes are never included in the plugin DEX.

The single native library merges the current N2N v3, JNI, Android tuntap,
uIP/tun2tap and slog sources with the existing feature macros. Normal vpnlib
CMake builds only maser_bspatch.

JNI owns one worker and global bridge reference; a second active instance is
rejected. Stop requests cancellation, joins the worker, and releases refs,
command strings, supernode/header allocations and the owned TUN. JNI callbacks
use bounded local frames and clear callback exceptions into a failed run.
Both the main UDP socket and local multicast socket are protected before use,
including socket reopen callbacks. Native diagnostics retain
MASER_NO_NATIVE_TRACE.

In dynamic mode the worker registers with the supernode, obtains the assigned
address and mask, and calls host.establish with the assigned subnet route and
MTU. The returned descriptor belongs to native code. The dynamic ARP setup
uses the assigned address and correctly sets the netmask. Connected is reported
after TUN setup and normal supernode registration; stale registration reports
reconnecting, and terminal failures report fixed diagnostic codes.

selfTest invokes JNI and exercises the engine's actual native null payload
transform forward/reverse without opening sockets or a TUN; success returns
exactly `n2n`.

## Verified on December 26, 2026

ARM64 Android API 36 emulator, isolated DexClassLoader with host-owned SPI,
`app_process -Xcheck:jni`, and a real N2N v3 test supernode:

- Actual JNI selfTest; eight dynamic connections (four ciphers, header off/on).
- Assigned IPv4/TUN prefix, MTU and subnet route; static address connection.
- Duplicate native instance rejection; repeated/idempotent stop.
- Protect rejection/exception and TUN rejection/exception produce failure.
- Stop while waiting for a missing supernode completes within five seconds.
- Invalid cipher, port and noncontiguous/trailing-dot masks rejected.
- Descriptor count remains 55 before and 55 after the full test.

`test-log.txt` records the final successful run. The test uses socket pairs as
TUN stand-ins, so it validates native descriptor ownership and callbacks, not
Android VpnService permission UI or two-device game traffic. It stops its own
supernode; it does not stop the emulator.

`verify-package.py` validates exact archive contents, manifest/hash inventory,
API24 DEX, absence of duplicate SPI/legacy-package classes, exported JNI
bindings, AArch64 ELF, non-executable stack, 16 KiB LOAD alignment and only
Android system DT_NEEDED dependencies. The default vpnlib CMake build was also
verified to produce only libmaser_bspatch.so.

Limitations: v1/v2/v2s, IPv6 supernodes, and OS DHCP mode are unsupported. The
preserved native build does not enable HAVE_PTHREAD's background DNS resolver;
resolve a changed supernode hostname by restarting the session. Readiness and
registration tests do not replace real-device, two-peer packet tests. The host
must serialize lifecycle calls on its worker as defined by VpnEngine.

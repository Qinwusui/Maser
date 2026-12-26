# Tailcat Android DEX plugin

`TailcatPlugin` implements the Java SPI supplied by `vpn-api`. The bundle contains the plugin, the AAR's generated gomobile classes, and its real arm64 `libgojni.so`. Host SPI classes are compilation inputs only and are excluded from the DEX. No Gradle changes, Ktor, OkHttp, reflection-based native adapters, or additional runtime dependencies are required by production code.

## Build

```sh
plugins/tailcat/build.sh 1
TAILCAT_ENGINE_AAR=/absolute/path/tailcatengine.aar plugins/tailcat/build.sh 2
```

The binding comes from the shared `tailcat-network` checkout or the copy in `anki-tailcat/tailcat-network`. Build it first (`make gomobile-bind` in Anki Tailcat), then set `TAILCAT_ENGINE_AAR` to the resulting `dist/tailcatengine.aar` or `TAILCAT_NETWORK_ROOT` to its project root. Other overrides: `JAVA_HOME`, `ANDROID_SDK_ROOT` / `ANDROID_HOME`, `ANDROID_BUILD_TOOLS` (directory), `ANDROID_JAR`. Defaults are JDK 25, Android build tools 36.0.0 and android-36. Compilation targets Java 8 and DEX min API 24.

The script calls host-owned `tools/pack-vpn.py` and emits `build/plugins/tailcat-VERSION.mvpn`. This unsigned registry-upload artifact has a DEX `plugin.jar` and arm64 native library; registry signing remains the server's responsibility. Entry class: `xyz.liusui.maser.tailcat.TailcatPlugin`.

## Contract and behavior

The complete start config is the object described in the Maser server’s `docs/API_CONTRACT.md` (`POST /api/v1/rooms/:code/session`, `config`), with both local `publicKey` and `privateKey` added by the host. All keys are base64 raw X25519 keys. The private key stays in the connection instance and is passed only to the local native handshake API. No new host SPI or wire fields are needed.

The config and each authoritative snapshot must include the local member in `peers`, including its `sessionId`, `generation` and Unix-millisecond `expiresAt`. This is required for the native engine's local authorization check. Every member is updated with `upsertAuthorizedPeer`; replacements and departures revoke native routes and direct paths. Lease renewal updates expiry without replacing stable direct attempts. Expired local authorization stops the connection with `TAILCAT_LEASE_EXPIRED`.

The current server allocates `10.147.0.0/24`; the plugin establishes the local address with prefix 32 and routes its containing /24, limited broadcast, and IPv4 multicast through the TUN. Native `start` duplicates the TUN fd; Java closes the original immediately, including on failure. Stop closes signaling, cancels direct attempts, stops native workers, and joins Java workers. A plugin instance can be stopped repeatedly or restarted.

Signaling uses platform TLS with certificate-chain and HTTPS hostname validation, protected TCP sockets, and an isolated RFC6455 implementation. It sends the scoped token only in the Authorization header. Heartbeats renew leases every 15 seconds; missing snapshots for 45 seconds cause signaling reconnect, with exponential backoff capped at 15 seconds. A `closed` message terminates the connection. Native authorization remains bounded by server expiry while signaling is unavailable.

For direct paths, both sides prepare protected UDP sockets before advertising LAN and STUN candidates. Candidates are checked against current room membership, policy, destination and literal-address validation. LAN/STUN messages are batched before invoking the native candidate check. Lexically smaller peer ID initiates; the other responds. The native public API performs the room/key authenticated handshake and installs the direct leg. Failed attempts, lost direct liveness, policy changes, expired peers and session replacements cancel the leg; the native hybrid transport retains DERP fallback. Attempts retry within the native 30-second preparation budget. Candidate messages arriving after a native check has consumed its candidate set are considered on a subsequent attempt.

`selfTest()` invokes the real JNI identity factory, metrics method, and stop, without opening a TUN. Empty-array metrics, JSON `null`, and Java `null` are accepted; success returns exactly `tailcat`.

## Device checks

```sh
ANDROID_SERIAL=emulator-5554 plugins/tailcat/test-device.sh 1
```

Uses the SDK's adb by default (`ADB_BIN` overrides it). Requires an attached arm64 Android device/emulator and an already built bundle. It runs a separate host-SPI DEX via `app_process`, loads the actual packaged plugin with `DexClassLoader`, and loads the packaged native library. Temporary device files are removed afterward. A short-lived test-only TLS certificate is generated under the ignored local build directory; test trust is confined to that separate test process.

Verified on the existing ARM64 API 36 emulator with the shared AAR: **45 checks passed**. Coverage includes repeated actual JNI self-tests, native TUN start/stop, snapshot renewal/removal/expiry/generation replacement, remote revocation, worker joins, real two-engine authenticated direct negotiation, relayOnly cancellation and retention of the DERP peer route, native socket-protector callbacks, real local TLS/WSS upgrade and bearer header, initial/scheduled heartbeats and renewed snapshots, masked pong, fragmentation, invalid UTF-8 and endpoint rejection.

The headless emulator had no non-loopback IPv4 address. The direct negotiation fixture therefore injects loopback endpoints at the internal coordinator boundary when necessary; production signaling still rejects loopback candidates. The TLS/WSS test uses a real loopback TLS server. The test host supplies a socketpair as its TUN and records protection callbacks; these tests do not establish an Android system VPN or validate VpnService consent.

Not yet verified: physical-device NAT/STUN traversal, packet forwarding through a real host VpnService, and a full Maser-server + DERP packet exchange across devices. The connected callback means native start plus an authenticated live signaling snapshot; the current public API has no synchronous DERP-readiness callback. DERP fallback policy and route retention are tested, but successful relay delivery requires that integration environment.

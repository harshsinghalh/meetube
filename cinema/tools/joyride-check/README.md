# Joyride verification for Lighting

Run the offline checks from the repository root using Node 24+ and Python 3.

```sh
node --test cinema/joyride/tests/*.test.mjs cinema/tools/joyride-check/bridge.test.mjs
python3 cinema/tools/joyride-check/verify.py --source
```

After assembling the embedded Lighting release, also run the following checks. The APK command uses Android Build Tools 36 via `ANDROID_HOME` or `aapt2` on `PATH`. Repeat for each APK and verify its signature separately with `apksigner`.

```sh
python3 cinema/tools/joyride-check/verify.py
python3 cinema/tools/joyride-check/verify.py --apk "$APK"
```

The first command inspects the merged release manifest. The APK check inspects compiled resources, the API 33 gate, service permissions, account exclusions in cloud backup and device transfer, byte identity of all five runtime files, native library presence for each ABI and DEX descriptors. It cannot determine whether a manufacturer honors backup exclusions or whether a native library can initialize on a particular device.

## Bridge test and measured scope

The harness executes the same four JS modules and timing configuration as the Android worker. A Node VM supplies stand-ins for Android callbacks and serialized messages. Checks include a stale receipt, expired submission, declined or unfinished safety review, cancelled gesture and separate service responses for platform, access and quota. A denied safety check previously caused two callbacks to the Android host. The worker now reports a single end state and ignores messages still queued after termination.

The timing test warms up for 500 cycles, then times 12,000 cycles using the host's monotonic clock. Each cycle changes orientation with new synthetic frame metadata, rejects input tied to a stale window, accepts a cursor move and tap on the current window and acknowledges all three results. The test includes serialization, scheduling and assertions. The timer excludes device graphics, encoding, capture, accessibility, provider calls and network.

| Node 24.22.3 on a shared 4-CPU host | Measured time | Median per cycle | p95 | p99 | Worst |
| --- | ---: | ---: | ---: | ---: | ---: |
| Concurrent Java builds, graphics and UI tests | 32.33 s | 0.244 ms | 13.87 ms | 34.79 ms | 1,218.40 ms |
| Repeated during JVM builds and QEMU boot | 25.18 s | 0.185 ms | 9.22 ms | 30.79 ms | 769.63 ms |

All 125 Node checks passed in the first run. All five bridge checks passed again in the second run. The long tail includes process scheduling under load. This result cannot establish Android frame rate, QuickJS timing, live sign-in, remote session quality or command latency.

## Account and device boundaries

The Android module's `LoginCallbackTest` checks the real callback parser offline, including 10,000 interleaved pairs of matching and mismatched synthetic states. The parser accepts only a matching state and unambiguous authorization response. A login uses a system browser with PKCE. The local test never receives OAuth credentials. The upstream prototype advertised macOS as its platform. Lighting sends Android in the signaling offer and reports platform refusal without changing identity or replaying a session. The provider decides access and Android compatibility separately from login.

Test real sessions only on a controlled Android 13+ ARM phone using a supported account. Check microphone and notification denial, projection cancellation, service disablement, lock, stop and sign-out. Verify no active capture or remote input survives teardown. Before consenting, close private material and use a disposable test surface. Accessibility authorization and screen sharing grant access beyond the player. Hable handles local player commands. The Joyride target filter excludes its own package, system permission and install dialogs, password fields and locked screens. The remote video path is capped at 30 FPS. The in-app animation target is separate.

### Local WebRTC fixture

This optional check uses two loopback-only aiortc peers, with no STUN server, credentials or Android permissions. One sends text and binary messages on negotiated data channel 0. The test replays the delivered bytes through the release Kotlin packet decoder on the JVM and the embedded protocol assets on desktop QuickJS and Node. The two matching replies must activate once each. A rejection, a different session ID and invalid UTF-8 must never activate. No scenario may execute a device action.

Build the embedded `:joyride:compileReleaseKotlin` task first. With JDK 21, Node 24 and the matching Kotlin standard library JAR in `KOTLIN_STDLIB`, run from the repository root.

```sh
out=$(mktemp -d)
python3 -m venv "$out/venv"
"$out/venv/bin/pip" install aiortc==1.14.0 aioice==0.10.2 pyopenssl==25.3.0 pyee==13.0.1 quickjs==1.19.4
classes=cinema/joyride/app/build/intermediates/built_in_kotlinc/release/compileReleaseKotlin/classes
export PROBE_CP="$classes:${KOTLIN_STDLIB:?Set KOTLIN_STDLIB to the stdlib JAR}:$out"
javac -proc:none -cp "$PROBE_CP" -d "$out" cinema/tools/joyride-check/ChannelProbe.java
"$out/venv/bin/python" cinema/tools/joyride-check/transport.py
```

These dependencies are for the separate host test only. The check does not sign into Skydive, call its API, run Android's WebRTC implementation or test screen capture. A timeout waiting for the local peer to open occurs before protocol checks.

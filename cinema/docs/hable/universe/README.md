# Lighting 1.0.20 preview

[APK downloads](https://github.com/harshsinghalh/meetube/releases/tag/lighting-preview-1.0.20-1) · [Joyride setup and permissions](../../../joyride/README.md) · [Wake phrase setup](../README.md) · [Privacy](../../../../PRIVACY.md)

## Using Hable

Tap the player shortcut in MeeTube, MeeTune or My OTT. A two-finger double tap also opens Hable. With voice off, only the orb appears. Tap the orb to unfold the command field. Its text uses the same color treatment as MeeTube search. The field uses a sampled glass background where supported and a tinted fallback otherwise. Commands that need confirmation wait for a decision.

| First tap | Typing | Narrow screen |
| --- | --- | --- |
| <img width="190" src="screens/hable-orb-first-0.png" alt="Hable opens to a single orb"> | <img width="190" src="screens/hable-typing-0.png" alt="Typed lighting command"> | <img width="166" src="screens/hable-confirm-280.png" alt="Confirmation controls at 280 dp"> |

Long-press the shortcut or open **Settings → Hable**. Choose **Universe** to use the four scenes. New profiles start with Universe. Upgrades keep saved preferences. **Halo**, **Cosmos** and **Liquid** remain available.

![Four scenes rendered with the Android OpenGL renderer](screens/universe-180.png)

| Activity | Default scene |
| --- | --- |
| Listening | Galactic Spiral |
| Working | Sagittarius A* |
| Resting | Tidal Collision |
| After 30 seconds | Supernova Shock |

Assign each scene independently or pin one for every activity. Unpin to recover the previous assignments. With **Keep orb after commands** enabled, the resting scenes alternate every 30 seconds while browsing. The idle effect stays off video and other apps. Tap the settings preview to explore, rotate and zoom. Speech levels drive the animation during recognition without opening a second microphone.

The Android implementation uses the supplied Universe HTML as a reference for the scene math and motion. It draws natively with OpenGL ES and provides a Canvas fallback. The desktop implementation uses WebGL. The HTML stayed untouched, with SHA-256 `1cb58f5be0888c95353fee4760ff4052f14b598cca8b83e5192237595bc7fad0`. Smaller surfaces use fewer particles. When the renderer repeatedly falls behind, it gradually reduces density, down to 48% of its normal count, then restores detail after recovery.

Choose **Midnight**, **Sky** or **AMOLED**. The settings also offer reduced transparency, system typography, animation on/off, four motion styles, size, height and separate voice and edge-light controls. The changes here cover the assistant and its entry points. Existing media screens keep their own themes.

[Midnight](screens/hable-Midnight.png) · [Sky](screens/hable-Sky.png) · [AMOLED](screens/hable-AMOLED.png) · [Explorer](screens/explorer-360.png) · [Settings](screens/hable-settings-405.png) · [Larger GL samples](screens/universe-320.png)

The Android UI captures above use Robolectric with the native graphics backend on a test background. The settings capture uses a local build without the optional Joyride library. The GL sheets are separate offscreen shader runs. The following images use the embedded Joyride module's release tests at the sign-in step after its introduction.

## Optional ChatGPT connection

Open **Settings → Hable → Joyride · Skydive** on ARM Android 13 or newer. A local “open Joyride” command opens the same private page. Only sign in through your browser at **auth.openai.com**. The service can deny access based on platform, account, workspace or region. Never send a token or code to another person. Sign-in alone starts no session.

<img width="175" src="screens/joyride-signin-360.png" alt="Sign-in on a portrait phone"> <img width="425" src="screens/joyride-signin-720.png" alt="Sign-in button fits in landscape">

A session can share your screen and microphone with OpenAI. Accessibility permission can allow control of other apps. Review each permission before enabling it. Use **Stop** in the notification or Joyride to end the session. Microphone mute leaves sharing active. Revoke accessibility access separately. Local Hable commands handle Lighting itself. Joyride skips its own host app.

## What was tested

* [Android suite counts and timings](results/android-tests.csv) cover 109 mobile and 71 Joyride tests. All passed. Coverage includes gestures, command confirmation, profile upgrades, assistant views, Joi player and editor behavior, local browser callbacks, cancellation, account revisions, and sign-in screen bounds. The tests include 1,000 simulated volume callbacks, 120,000 animation steps across five refresh schedules, and 12,000 extreme gestures with reduced motion. Synthetic clocks check continuity. They cannot measure display refresh.
* [125 Node checks](results/joyride-node.txt) passed. Two runs of the [offline bridge benchmark](../../../tools/joyride-check/README.md) processed 12,000 rotation cycles each and checked stale input rejection. The p50 and p95 were 0.244 and 13.869 ms on the first run and 0.185 and 9.216 ms on the [repeat](results/joyride-repeat.txt). Those timings include host scheduling and exclude the network, model, video codecs, Android actions and display.
* The authentication tests used local sockets and synthetic credentials, including 10,000 interleaved callbacks and 10,000 account revision scenarios. The client verifies state, uses PKCE, rejects invalid return data and prevents late refreshes from reviving an old account. Stored credentials use Android Keystore protection. Joyride preferences and the My OTT store containing credentials are excluded from backup and device transfer. Some My OTT settings may need to be re-entered on a new phone.
* [Three My OTT tests](results/ott-player.txt) exercised the [controls](screens/ott-controls.png) and [timeline](screens/ott-scrub.png). The mobile suite also covered [Joi in landscape](screens/joiLandscape.png). [15 update and merge checks](results/merge-checks.txt) covered conflicts and preservation of these modules.
* The Windows web frontend built successfully. [Chromium checks](results/windows-browser.txt) covered six layouts, simulated speech, 24 scene changes, keyboard input, drag handling, 200 rapid toggles, missing graphics support, and local silent PCM play, seek, pause and resume. The 30-second callback used a controlled timer. [Typing](screens/windows-typing.png) · [Settings](screens/windows-settings.png). Windows installation and WebView2 remain unverified.

## Frame timing

The production Android shader ran through a Java GLES adapter on Mesa llvmpipe. All four scenes drew at 180, 320 and 480 pixels. All 12 directed transitions produced 240 distinct frames without a GL error. Independent voice and touch inputs changed the visuals. The table includes blocking pixel readback at 180 pixels. Other tasks on the CPU varied between runs.

| Sample | Frames | Median | p95 | p99 | Over 8.33 ms |
| --- | ---: | ---: | ---: | ---: | ---: |
| [Earlier run under load](results/software-render-loaded.csv) | 1,200 | 60.819 ms | 118.609 ms | 181.891 ms | 1,200 |
| [Full density](results/renderer-full.csv) | 1,200 | 16.400 ms | 36.694 ms | 47.901 ms | 1,177 |
| [Reduced density](results/renderer-pressure.csv) | 1,200 | 13.883 ms | 30.054 ms | 43.378 ms | 1,088 |

**The software renderer missed the 120 FPS target.** No physical 120 Hz panel or mobile GPU was connected. Nothing here certifies device smoothness or end-to-end latency. The remote stream has its own frame cap. [Earlier log](results/renderer-loaded.txt) · [Repeat log](results/renderer-repeat.txt)

## Repeat the checks

Run the [Joyride checks](../../../joyride/README.md#rebuild-and-verify) from the repository root. With the Android dependencies prepared, the offline checks include the following commands.

```sh
./gradlew -Plighting -PembeddedOtt -PembeddedAether :joyride:testReleaseUnitTest :mobile:packageStmobileRelease
python3 cinema/tools/check.py
python3 cinema/tools/sync_test.py
bash cinema/tools/hable-check/universe/verify.sh /tmp/hable-gl
node --test cinema/joyride/tests/*.test.mjs cinema/tools/joyride-check/bridge.test.mjs
(cd meetube-windows && npm run build && node tests/hable.cjs)
```

Before promoting this preview, verify sign-in and sign-out on a supported phone with Skydive access, screen sharing, microphone handoff, keyguard stop, notification stop, rotation, background wake behavior, real online song startup, and sustained high-refresh playback with device frame metrics. No account exchange, live remote session, mobile thermals or physical microphone results are claimed. The security checks are targeted and a broader independent review remains necessary.

## Single-ABI packaging

The phone APKs keep the selected native ABI and defer two optional AETHER Automix model downloads until first use. The ARM64 mirror uses the Android NDK to remove unneeded native symbols and 7-Zip for stronger standard DEFLATE compression. No media transcoding or resampling is involved. Example for an unsigned ARM64 file, before zipalign and APK signing, with absolute tool paths supplied in the environment.

```sh
python3 cinema/aether/phone.py "$UNIVERSAL_APK" "$OUTPUT_APK" arm64-v8a \
    --strip "$LLVM_STRIP" --sevenzip "$SEVENZIP"
```

[APK content checks](results/apk-contents.txt) compared each signed file with the same unsigned universal build. All 3,260 non-native entries per APK matched byte for byte, including DEX, media and resources. Native load segments were compared after the ELF header, where stripping can change section metadata. Each APK passed v3 signature verification with the previous Lighting certificate, zipalign and the embedded Joyride manifest, code, runtime and backup checks.

**Compatibility limit**. A separate ELF alignment check passed at 16 KiB on ARM64. The x86_64 J2V8 dependency uses 4 KiB segments, so the x86_64 preview is only for emulators using 4 KiB pages. Its 16 KiB check failed. The 32-bit ARM check used 4 KiB. APK zip alignment and native library alignment are separate checks.

```sh
python3 cinema/aether/verify_phone.py "$UNIVERSAL_APK" "$ARM64_APK" arm64-v8a
python3 cinema/aether/verify_phone.py "$UNIVERSAL_APK" "$ARMV7_APK" armeabi-v7a
python3 cinema/aether/verify_phone.py "$UNIVERSAL_APK" "$X86_64_APK" x86_64 --page-size 4096
```

## Signed ARM64 startup

<img src="screens/tinydroid-arm64.png" width="238" alt="Welcome to MeeTube in the signed ARM64 build">

[Selected guest log lines and APK digest](results/tinydroid-arm64.txt) · [Signer, manifest and packaging results](results/apk-checks.txt)

[TinyDroid 0.11.1](https://github.com/zhinea/tinydroid) ran the final signed ARM64 file in an isolated Linux VM with one emulated CPU, no network, a 360 × 720 surface, software graphics and a requested cap of 120 FPS. The Android 11 compatibility layer drew MobileSetupActivity at 17.225 s on its clock and reached idle at 17.895 s. Its startup sample marked 92 of 94 pictures late using its own threshold. A five-second sample of the mostly static welcome page recorded three changes, two late. Neither sample measures a physical display or the in-player orb.

The guest exited with status zero. The image is the actual first-run screen from the signed APK. There was no sign-in, online playback, screen sharing or automated tapping on this release. A video request logged a DNS failure in the offline guest. Android 11 is below the Android 13 Joyride requirement.

# Hable in Lighting 1.0.15

This manual Android preview adds a compact assistant to the existing Lighting app. It uses a small set of local commands. Voice and wake detection start off. The player and normal touch controls remain available when Hable is hidden.

## Android component renders

<img src="hable-input.png" width="358" alt="Hable command panel with compact lens, text input and voice opt-in" />

[Six seconds of lens animation](hable-motion.mp4) · [Desktop frontend capture](desktop.png)

These Android images come from the production Canvas code under Robolectric with native graphics. The animation uses synthetic levels and fixed intervals. It encodes every second simulated frame at 60 fps. The desktop capture used an offline browser fixture.

![Hable in three palettes showing armed, listening, processing, speaking, success and error](hable-states.png)

The rows show Aurora, Ember and Silver. Each row shows the armed indicator, listening, processing, speaking, success and error from left to right.

## Try the orb

Tap the small lens on the edge of the screen and type a command. Hold the lens for Hable settings. Drag across the screen to move it for the current view. For a permanent change, use **MeeTube → Settings → Hable**. You can hide it, choose a side and height, turn off movement, and choose a palette and size. The 48 dp touch area stays the same for all three sizes.

| Screen | Examples |
| --- | --- |
| MeeTube | “Search for piano”, “Open MeeTune”, “Open My OTT”, “Open My OTT settings” |
| MeeTube player | “Pause”, “Play”, “Back ten seconds”, “Speed 1.25”, “Show quality”, “Chapters”, “English captions” |
| MeeTune | “Open Joi editor”, “Joi settings”, “Library”, “Open AETHER” |
| Music playback | “Show lyrics”, “Open queue”, “Next song” where available |
| AETHER in MeeTune | Play, pause, next and previous via the existing music bridge |
| My OTT playback | “Go back ten seconds and turn on English captions”, “Use Hindi audio”, “Show servers”, “Pin this server”, “Pin English subtitles” |
| Persistent effects | “Turn on lighting” or “Turn off Sakuga” on a MeeTube screen. Reopen the video to apply the change. |
| Every command panel | “Help” opens Hable settings. “Cancel” closes the panel. “Stop listening” disarms the wake word. |

Only the active screen's commands are available. Pins and lighting preferences require a separate tap on **Confirm**. Availability depends on the source, language tracks, active player and lock state. My OTT handles asynchronous changes and displays its own provider errors. A seek followed by a caption request can seek successfully even if the track is missing. Network-dependent actions such as search still use the app's normal providers.

## Voice and privacy

1. Turn on **Voice commands** and grant microphone permission. Tap **Speak** and wait for **Listening**. Android 12 or newer needs an installed on-device speech recognizer with the appropriate language support for hands-free commands. Recognition language and the command vocabulary are separate. Most commands are English, with several Hindi playback shortcuts.
2. To try the experimental wake word, record three short examples of “Hable” in quiet surroundings. Turn on **Listen for Hable**. A green dot on the lens marks the armed state. Say “Hable” alone, pause and wait for **Listening**, then give the command. Continuous speech can lose the command. Other voices and playing media can activate the panel.
3. On devices without local recognition, type or explicitly enable the system speech fallback, then tap **Speak**. The system service may send command audio online. Wake detection never starts the online fallback. **Speak replies offline** needs a local English voice.
4. Stop listening in the command panel or in Hable settings. **Forget voice examples** deletes the personal templates. Removing microphone permission also prevents new recordings.

Hable uses a short, bounded audio buffer in memory. The app stores only normalized speech features and preferences in its private no-backup directory. Treat those features as sensitive. They are not proof of identity. The assistant has no account, arbitrary tool execution, general question answering, server or screen-sharing path. It does not import Google AI Pro or ChatGPT entitlements. Its mic and animations are tied to foreground app windows. No persistent background wake service is installed.

## How it fits together

* The scope is Lighting's supported Android activities, including the original public My OTT host. Android draws the lens directly with Canvas, cached gradients and a reused path. Only active listening, processing and speaking animate. The colored ribbons follow speech amplitude where the recognizer supplies it. The passive dock stays still.
* The host and My OTT use separate processes. An activity-owned command adapter reaches the My OTT view model only while its player is mounted. A file lock serializes wake recordings. The local command parser rejects unsupported combinations and rechecks the playback session before dispatch. Interim recognition results cannot execute commands.
* The wake matcher is a new speaker-dependent template matcher. It uses 16 kHz audio, 20 ms frames, a short silence boundary, normalized cepstral features and dynamic time warping against three examples. It ships without a downloaded model, key or wake SDK.
* [Joyride](https://github.com/fundotinc/joyride/tree/a4afc71f01ec98d5f09ac5f3c7927a62e9ee77b6) and [Libraries.dev Voice Ring](https://github.com/Jakubantalik/Libraries.dev/tree/3ea7a872c6d1e4ce0176c52925307891dde8d855/packages/voice-ring) informed the interaction and visual direction. The Android lens and desktop control are original implementations. No Siri assets, remote desktop protocol, service credentials or third-party app binary are bundled for Hable.
* The Windows frontend includes a title-bar lens and **Ctrl+Shift+H**. Type a playback, search or navigation command. If the runtime advertises local dictation, review the transcript and submit it. Escape closes the dialog. The desktop surface has no wake detector. Testing the frontend in Chromium does not validate Windows WebView2, the native Tauri binary or the backend.
* To disable the feature, turn off **Show the orb** in MeeTube settings. That also turns off wake detection. Avoid uninstalling Lighting to force a downgrade or fix a signing error. Uninstalling can remove local data. This preview uses a separate manual release channel.

## Repeat the checks

Run from the repository root with the project toolchain and pinned sources prepared. The Android suites need JDK 21 and the matching Android SDK. The optional capture directories must already exist.

```sh
mkdir -p /tmp/hable-qa/captures /tmp/hable-qa/motion
export JOI_CAPTURES=/tmp/hable-qa/captures HABLE_MOTION_FRAMES=/tmp/hable-qa/motion
./gradlew :mobile:testStmobileDebugUnitTest --tests '*Hable*'
./gradlew -PembeddedOtt -PembeddedAether -PemulatorAbi -Plighting -I cinema/tools/ott-renderer.gradle :ottApp:testReleaseUnitTest
python3 cinema/tools/check.py
python3 cinema/tools/sync_test.py
bash cinema/tools/hable-check/wake.sh /tmp/hable-qa/voices > /tmp/hable-qa/wake.txt
(cd meetube-windows && npm ci --ignore-scripts && npm run build)
python3 cinema/tools/hable-check/desktop.py /tmp/hable-qa/captures
```

The synthetic speech fixture needs FFmpeg with libflite. Its columns are voice, added noise, sample index, expected detection and actual detection. Desktop checks need Chromium and Python Playwright. The emulator probe uses a separate test-only instrumentation package with a generated tone, a local image and a disposable library. It is not a runtime dependency or a companion app. Build it with `bash cinema/tools/joi-check/build.sh /tmp/hable-qa/probe`, then sign it with the same certificate as the test app and install on a disposable emulator without personal accounts.

```sh
adb shell am instrument -w -r -e stage hable io.github.harshsinghalh.meetube.lighting.joitest/check.JoiProbe
```

## Wake regression fixture

Four synthesized voices each supply three enrollment examples, three alternate speeds and 26 negative phrases. The same examples are repeated with deterministic white noise. Values in the first column are standard deviations in signed 16-bit PCM units. These are development fixtures used to tune the matcher. They are not an independent benchmark or an estimate of real-world false activations per hour.

| Added noise | Detected target | False activations |
| --- | ---: | ---: |
| 0 | 12 / 12 | 4 / 104 |
| 30 | 9 / 12 | 1 / 104 |
| 100 | 3 / 12 | 0 / 104 |

Wake matching is especially weak in noise. Correct detection here means finding an isolated synthetic phrase. It does not verify Android speech recognition, Bluetooth routing, rendering latency or success with real people. Independent speakers, long negative audio, media echo, variable accents and a physical handset are still needed.

[Raw synthetic results](wake-results.csv)

## Validation notes

* The 12 focused Android tests cover command parsing, bounded seeks, track languages, the confirmation step, expiration, loss of focus, keyguard, stored mute, corrupted data, failed mic access, 100 immediate dock closures, 10,000 randomized seek requests paired with unsupported commands and 30,000 simulated frames of sustained audio. The screen tests use Robolectric with Android 14. The 720 simulated draw intervals cover active, idle and reduced-motion behavior. No display was timed by that test.
* The 14 embedded My OTT tests passed after creating the directory required by the screenshot fixture. The suite exercises player controls, pins and settings. It does not establish successful spoken commands against a live streaming provider.
* All nine offline upstream-sync scenarios passed, including the new case that stops a merge introducing unreviewed Hable code. The Windows frontend built with TypeScript and Vite. Chromium checks passed at 960 and 1280 pixels, including 30 shortcut-open and Escape-close cycles. The browser test explicitly blocked remote calls.
* The signed ARM64 APK has identical permission declarations and the same signing identity as 1.0.14. The exported flags of 134 existing manifest entries are unchanged. Hable settings is a new private activity. All three APK variants have the same 3,216 entries outside the ABI libraries and signature metadata, including nine DEX files. The verifier checks for the Hable and My OTT classes and rejects a wrong ABI. A manifest comparison and unit tests are a limited defensive review. No third-party audit was performed.
* The signing certificate SHA-256 is `32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055`. Use the package-specific `SHA256SUMS` for file integrity. To validate a renamed device build from a prepared checkout, run `python3 cinema/ott/verify.py --abi arm64-v8a path/to/download.apk`.

### CPU-only timings

Measured using OpenJDK 21 on a Linux cloud worker with the benchmark process restricted to one logical CPU. Each operation warmed up for 500 repetitions. The synthetic phrase was already in memory. This excludes real-time audio arrival, the 160 ms quiet period, Android's recognition service, IPC, the player and display latency.

| Operation | Iterations | p50 | p95 | p99 |
| --- | ---: | ---: | ---: | ---: |
| Process one synthesized utterance and match templates | 2,000 | 0.475 ms | 0.740 ms | 1.271 ms |
| Parse a two-part seek and caption request | 20,000 | 0.024 ms | 0.076 ms | 0.327 ms |

To reproduce the timing with the generated speech fixtures above, run the following from the repository root.

```sh
h=mobile/src/stmobile/java/com/newtube/mobile/ui/hable
javac -d /tmp/hable-qa/voices "$h/WakePhrase.java" "$h/Segmenter.java" "$h/Command.java" cinema/tools/hable-check/*.java
(cd /tmp/hable-qa/voices && java com.newtube.mobile.ui.hable.LocalTiming)
```

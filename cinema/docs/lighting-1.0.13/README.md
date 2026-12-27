# Lighting 1.0.13 for Android 10 and up

[Download ARM64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.13-2/MeeTube-Lighting-1.0.13.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.13-2/MeeTube-Lighting-1.0.13-armeabi-v7a.apk) · [Other builds and checksums](https://github.com/harshsinghalh/meetube/tree/lighting-apk-1.0.13-2) · [Download checks](github-download-check.txt)

Install the signed preview over Lighting 1.0.12. If you installed the first 1.0.13 preview, open the revised APK manually and choose Update. Both revisions use version code 10013. The small installers have the same code as the offline builds. The two optional Automix models are available from MeeTune settings.

## My OTT

Open **Settings → Customize My OTT → Player** in MeeTube or My OTT. Search for “pin” to see all three preferences together. Use **Save** to apply changes. These are My OTT preferences and do not change MeeTube videos or MeeTune music.

| To do this | In the streaming player |
| --- | --- |
| Try a different track for this episode | Tap the audio, captions or source row. |
| Remember a language | Tap **Pin** next to the desired audio or caption track. Captions can also be pinned off. |
| Prefer a server | Open Sources and tap **Pin** beside a named provider. A failed or unavailable server falls back automatically. |
| Clear a preference | Tap **Pinned** again. In Settings choose **Stream default** for languages or **Clear** for the server. |
| Keep CC within reach | Enable **Always show caption button** in Player. It remains on screen when the other controls fade. |

The shortcut stays out of the way while locked, scrubbing, loading or using picture-in-picture. Only named sources with stable identifiers can be pinned. CloudStream, offline cache, quality-only labels and transient links are excluded. New sessions read the pins together. A late server cannot replace a working stream after the first frame solely because it was pinned.

## MeeTune

* **Settings → Joi editor** opens the default design with the current track or a bundled landscape. **Joi editor** on an album or playlist changes that collection. Save reusable settings as defaults without sharing personal photos, logos or titles across collections.
* **Settings → AETHER → Use AETHER** opens AETHER inside the same MeeTune activity. Turn on **Start MeeTune in AETHER** to make it the default. Choose motion, cover lighting, glass, haptics, display, data, Automix and crossfade in that page.
* A style switch keeps the playing MeeTune session. Starting a new AETHER queue uses its playback service. Use Back at the top level or choose **MeeTune** in AETHER settings to return. The regular mini-player can control AETHER playback. Each engine keeps its own library and signed-in account. Some users may need to sign in again after the update.

[Build from source and third-party notices](../../aether/README.md) · [My OTT controls](../../MY_OTT.md)

## Revised APK on Android 10

The Android installer accepted the revised x86_64 package over the first preview. The installed APK pulled back from Android matches the [GitHub download](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.13-2/MeeTube-Lighting-1.0.13-x86_64.apk) byte for byte. Its SHA-256 digest is `9152db6a1739c4cc8b1a8de442d7f2ba2d43b0d60175551c26a91ad0ddd51314`.

The [installed playback test](../../tools/joi-check/JoiProbe.java) passed. The app started a local tone, advanced playback, completed five pause and play cycles, opened Now Playing, handled repeated Lyrics taps, opened and closed Up next, returned to artwork and accepted Back. The [run log summary](verification.json) records the result and the earlier timeout separately. The test checks that the controls respond. It does not check the sound from a speaker or the availability of lyrics for online tracks.

These are captures from the revised app. The single-track test playlist has a gradient cover, no lyrics and no further tracks in its queue. On this slow emulator, captures sometimes showed the preceding view, so these labels describe the visible screen.

<img src="android10-artwork.png" alt="Joi artwork view with the animated strip, navigation and mini-player" width="240"> <img src="android10-now-playing.png" alt="Now Playing controls for the local track" width="240"> <img src="android10-queue.png" alt="Queue view with one local song" width="240">

The second installed-app test opened the playlist’s Joi editor, cancelled back to the playlist, opened AETHER’s welcome screen inside MeeTune and returned to MeeTune settings with Back. It found the audio, caption and server pins, changed **Always show caption button**, saved, reopened the Player tab and verified the new value. The screenshot shows the shortcut switched off after saving. The track and server selection tests used controlled sources. Neither final run recorded an app freeze reported by Android or a system restart.

<img src="android10-final-editor.png" alt="Joi editor with the playlist preview and artwork options" width="240"> <img src="android10-final-aether.png" alt="AETHER welcome screen inside MeeTune" width="240"> <img src="android10-final-player.png" alt="My OTT Player settings with the three pin controls and the saved caption shortcut" width="240">

## Earlier Android 10 checks

These captures show the [first signed x86_64 revision](https://github.com/harshsinghalh/meetube/tree/21eecd3f7c2f26b38b15d3630b1bbe62470b9e1a) on a 432 × 864 Android 10 software emulator during testing. The playlist uses a generated local tone and gradient cover. The first My OTT activity check timed out behind a System UI dialog. The second showed the settings page just as the test deadline expired. The rebuilt package passed the full [installed-app settings check](verification.json). It opened the Player tab, found all three pins, switched on the CC shortcut, saved, reopened the settings and confirmed the new switch state. The pin and fallback tests use controlled sources. They do not verify live server availability.

<img src="android10-player.png" alt="My OTT Player tab after reopening the saved settings" width="240"> <img src="android10-editor.png" alt="The local playlist open in the Joi editor" width="240"> <img src="android10-mode.png" alt="AETHER settings with the Joi dock visible" width="240">

<img src="android10-appearance.png" alt="My OTT appearance settings in the installed app" width="240">

The first AETHER cold start triggered an Android timeout while its audio service was starting during onboarding. The revised pane defers that connection and uses the original water scene as a still when hardware video decoding is unavailable. In the retest, the signed package opened AETHER inside MeeTune, kept its audio service stopped on the welcome screen and returned to the same settings page on Back. The APK pulled from Android matched the first x86_64 download byte for byte.

<img src="android10-playlist.png" alt="Local playlist with the Joi editor shortcut" width="240"> <img src="android10-aether.png" alt="AETHER welcome screen in MeeTune on Android 10" width="240">

The [timing data](verification.json) covers the MeeTune window while these flows ran. A snapshot name records when it was collected. My OTT renders in a separate process. The software emulator recorded all 120 frames in the initial playlist sample above the 60 and 120 Hz budgets. In the rebuilt package, all 76 valid frames in the first window sample also exceeded both budgets. During this test, the initial playlist screenshot came back black twice. The accessibility checks located and opened the editor. A later capture shows the playlist after it finished drawing. The editor, settings and AETHER captures show the rendered interfaces. The emulator also reported system process timeouts during boot. These runs establish compatibility for the tested interactions only. They do not establish a physical phone frame rate.

### Playback and effects retest

The original Android 10 WebView, version 74.0.3729.185, rejected newer JavaScript syntax in Sakuga during the first playback test. The player advanced the test tone and reached Pause, then Android reported a playback service timeout. The system watchdog restarted Android during the repeated play and pause test. This run failed.

The [revised code](https://github.com/harshsinghalh/meetube/commit/d38576cbd1922ea87a88e7e1cd6e5b533d6363fc) compiles Sakuga to older JavaScript syntax, skips the hidden video effects layer while MeeTune covers the player and keeps local MediaStore IDs out of remote suggestions. Changing My OTT side lighting no longer restarts the effects WebView. Changing lettering no longer tears down lighting. Both current browser test modes passed the move, positioning and cleanup checks. A separate run loaded the files extracted from the revised ARM64 APK in desktop Chromium 74.0.3723.0. All 14 moves ran, the seek landed at (74, 210), and 500 rapid seeks left no active particles or words. There were no network requests or script errors. This browser run checks the older JavaScript engine independently of Android. See [how to repeat the WebView check](../../TESTING.md#sakuga-on-a-stock-android-webview).

The standalone Android 10 test loaded the revised player assets on WebView 74.0.3729.185. The first renderer timed out during startup. After relaunch, all 14 effects ran at once, the seek landed at (74, 210), and no JavaScript errors were reported. The first cleanup check failed with 20 particles and three words remaining. Android also logged graphics errors about the font buffer. In a second run, the seven-second check saw just three animation callbacks, with no particles and three words left. Both counts reached zero by the next sample, 29.6 seconds after the burst began. The timing check failed. Software rendering here is too slow to substantiate a phone performance claim.

## Android component captures

These images come from the Android UI test renderer. They show fixture data and the actual layouts. They cannot measure frame rate or demonstrate streaming availability.

<img src="studio-player.png" alt="My OTT Player with caption and audio pins, saved server, and the CC button setting" width="260"> <img src="studio.png" alt="My OTT Effects with Sakura preview" width="260"> <img src="album-editor.png" alt="Joi editor at the top right of a MeeTune album" width="260">

The player menus keep track selection and pinning separate. The example names below come from the test fixtures.

| Audio | Captions | Server |
| --- | --- | --- |
| [![Audio tracks](ott-pins-audio.png)](ott-pins-audio.png) | [![Subtitles](ott-pins-subtitles.png)](ott-pins-subtitles.png) | [![Sources](ott-pins-sources.png)](ott-pins-sources.png) |

## Test coverage

The final automated reports contain 1,924 passing tests across 1,178 MeeTube and MeeTune cases, 51 SABR cases, 14 My OTT cases and 681 AETHER cases. These totals exclude installed-app instrumentation and the separate Python checks.

* My OTT's 14 release tests cover independent language preferences, persistent pins, fallback selection across 1,200 server rotations, subtitle and audio controls, the idle CC shortcut and settings in portrait, compact and landscape layouts. The first run exposed a quality label mistaken for a server name and four issues in the settings tests. All 14 passed after corrections.
* The AETHER suites ran 681 tests, including a simulated 500-cycle host handoff. The browser tests replayed 500 rapid timeline seeks on each of two Canvas implementations. Eight upstream sync scenarios exercise protected changes and merge conflicts.
* The Android 10 x86_64 emulator accepted the signed update from version code 10012 to 10013 without uninstalling. The test package is separate from the downloadable APK. The emulator runs entirely in software, including graphics. Installation uses verification-only dex optimization to avoid a Package Manager timeout in that environment.
* No physical phone, ARM runtime or 120 Hz trace was available. Live providers, account sign-in, casting, Bluetooth and real-world battery usage still require device testing. Public Euthopiar services vary by title and region.
* The signed ARM64, ARMv7 and x86_64 installers have identical SHA-256 digests across all 3,216 shared files, including the nine DEX files. The comparison excludes ABI libraries and the three per-package signing metadata files. All three packages use the same signing certificate.

### Inspecting frame timing

Capture while the target screen is still running. Include a repeatable sequence such as switching Home, Library and Search ten times. Capture idle playback separately. With one test device connected, run the first command, exercise the screen, then run the second.

```sh
adb shell dumpsys gfxinfo io.github.harshsinghalh.meetube.lighting reset
adb shell dumpsys gfxinfo io.github.harshsinghalh.meetube.lighting framestats | python3 cinema/tools/frame_stats.py --hz 60 120
```

The report counts valid HWUI samples exceeding each frame budget and shows the median and tail times by window. Android keeps a rolling buffer. A 120 Hz budget is 8.33 ms. These counts describe draw timing only. Confirm display mode and actual presentation cadence with a physical device and a Perfetto FrameTimeline trace. Video decoder output and SurfaceView frames can have separate timing.

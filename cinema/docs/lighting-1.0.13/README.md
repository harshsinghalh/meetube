# Lighting 1.0.13 for Android 10 and up

## My OTT

Open **Settings → Customize My OTT → Player** in MeeTube or My OTT. Search for “pin” to see all three preferences together. Use **Save** to apply changes. These are My OTT preferences and do not change MeeTube videos or MeeTune music.

| To do this | In the streaming player |
| --- | --- |
| Try a different track for this episode | Tap the audio, captions or source row. |
| Remember a language | Tap **Pin** next to the desired audio or caption track. Captions can also be pinned off. |
| Prefer a server | Open Sources and tap **Pin** beside a named provider. A failed or unavailable server falls back automatically. |
| Clear a preference | Tap **Pinned** again. In Settings choose **Stream default** for languages or **Clear** for the server. |
| Keep CC within reach | Enable **Always show caption button** in Player. It remains on screen when the other controls fade. |

The shortcut stays out of the way while locked, scrubbing, loading or using picture-in-picture. Names for temporary streams and providers without stable identifiers may be unavailable. New sessions read the pins together. A late server cannot replace a working stream after the first frame solely because it was pinned.

## MeeTune

* **Settings → Joi editor** opens the default design with the current track or a bundled landscape. **Joi editor** on an album or playlist changes that collection. Save reusable settings as defaults without sharing personal photos, logos or titles across collections.
* **Settings → AETHER → Use AETHER** opens AETHER inside the same MeeTune activity. Turn on **Start MeeTune in AETHER** to make it the default. Choose motion, cover lighting, glass, haptics, display, data, Automix and crossfade in that page.
* A style switch keeps the playing MeeTune session. Starting a new AETHER queue uses its playback service. Use Back at the top level or choose **MeeTune** in AETHER settings to return. The regular mini-player can control AETHER playback. Each engine keeps its own library and signed-in account. Some users may need to sign in again after the update.

[Build from source and third-party notices](../../aether/README.md) · [My OTT controls](../../MY_OTT.md)

## Installed Android 10 build

These captures show the signed x86_64 package on a 432 × 864 Android 10 software emulator during testing. The playlist uses a generated local tone and gradient cover. The first My OTT activity check timed out behind a System UI dialog. The second showed the settings page just as the test deadline expired. A screenshot records the rendered result separately from a navigation assertion.

<img src="android10-editor.png" alt="The local playlist open in the Joi editor" width="240"> <img src="android10-mode.png" alt="AETHER settings with the Joi dock visible" width="240"> <img src="android10-appearance.png" alt="My OTT appearance settings in the installed app" width="240">

The first AETHER cold start triggered an Android timeout while its audio service was starting during onboarding. The revised pane defers that connection and uses the original water scene as a still when hardware video decoding is unavailable. The emulator recorded all 120 frames in the initial playlist sample above both the 60 and 120 Hz budgets. That result includes software CPU and GPU emulation. It provides no physical phone performance guarantee.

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

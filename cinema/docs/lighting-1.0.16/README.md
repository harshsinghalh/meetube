# Lighting 1.0.16 for Android 10+

Manual preview for the Lighting application ID. Keep a working copy and your data if Android reports an incompatible signature. This build stays off the stable update channel.

[Coverage by playback path, architecture and reproducible tests](ENGINE.md) · [Repository audit](INVENTORY.md)

## Verified downloads

* [Download Lighting 1.0.16 for most Android phones (ARM64)](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.16-1/MeeTube-Lighting-1.0.16.apk)
* [Alternative ARM64 download](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.16-1/MeeTube-Lighting-1.0.16.apk)
* [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.16-1/MeeTube-Lighting-1.0.16-armeabi-v7a.apk)
* [x86_64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.16-1/MeeTube-Lighting-1.0.16-x86_64.apk)
* [SHA-256 checksums](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.16-1/SHA256SUMS)

[Public download checks](evidence/downloads.txt) include HTTP results, byte counts and comparisons to the signed artifacts. All three APKs use version code 10016. Only install one architecture. Automatic stable updates remain off for this preview.

[Download the optional Evening LUT](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/heads/meetune/meevision-1.0.16/cinema/docs/lighting-1.0.16/Evening.cube) · [Sample checks](evidence/sample.txt)

Evening is an original 17³ SDR look with cooler shadows and warmer midtones. Save the file with its .cube extension. In **MeeVision → Library**, choose **Import a 3D .cube**. Start with a low Strength in **Adjust** and compare against the original before applying it.

## Try it

1. **Hable**. Double-tap with two fingers on a supported screen in MeeTube, MeeTune or My OTT. Voice starts off. Type a command such as “pause” or “open Joi editor”. During speech, tap the orb to type. Hold it for settings. The light moving along the ring is the activity cursor. Tap outside to dismiss.
2. **Position**. In landscape the center of the orb is 80% down the available window. In portrait, Sensor uses 83%. Raised and Lower use 74% and 89%. This is a placement preference. The app does not have access to a phone’s physical fingerprint sensor coordinates. Opening the keyboard may shrink the available area.
3. **Captions**. In Hable settings, choose **Captions and transcript style**. The initial style comes from My OTT. You can disable Hable captions or change font, size, weight, text color, outline, background, opacity, motion, alignment and offset. Save changes there. The movie subtitle preferences stay independent.
4. **Navigation**. Interacting with the glass controls triggers a short spectrum highlight. Turn on **Always shimmer on navigation** in Hable settings for continuous motion while focused. Reduced animation settings can suppress motion. The orb itself stays hidden when idle.
5. **MeeVision**. Open it in MeeTube or MeeTune settings, or from the Player section in My OTT customization. Tap the overlapping circles during supported playback to switch Adaptive on or off. Hold them for the editor. The first activation can briefly rebuffer.
6. **Library**. Import a display-ready SDR 3D .cube, select the look and choose **Use in all players**. The library and saved selection are shared. To undo grading, select **Original** and **Use in all players**. A saved active LUT cannot be deleted until another choice has been applied.
7. **Match**. Select both a reference and target from the system picker. Use the split to inspect the look, double-tap to zoom, then choose how much tone or color should transfer. A saved match becomes a new LUT. The built-in test chart is a calibration aid. It does not represent decoded video.
8. **Export**. Use a fixed look to export a PNG, an SDR MP4, a 3D LUT, or settings-only JSON when there is no referenced LUT. Encoder support and memory vary. Keep the editor open. A LUT contains color transforms only. Use expendable copies until the full device export matrix has passed.

## Installed build on Android 10

The software emulator ran the signed x86_64 preview. The installed file matched the published APK byte for byte. The package manager upgraded 10015 to 10016 in 654 seconds. The Android bytecode optimizer hit its 570-second watchdog during the install. Android still reported success. The instrumented cold launch of MeeVision logged its first frame at 79.464 seconds. [Install and editor log](evidence/installed/vision.txt)

The editor test opened Manual and Nature Ultra, then visited Match, Library and Adjust. The images below show the built-in test chart on the installed application.

[Looks](evidence/installed/vision-looks.png) · [Match](evidence/installed/vision-match.png) · [Shared library](evidence/installed/vision-library.png) · [Adjustment controls](evidence/installed/vision-adjust.png)

<img src="evidence/installed/vision-looks.png" width="214" alt="Manual mode on the emulator"> <img src="evidence/installed/vision-library.png" width="214" alt="Import a custom LUT or JSON"> <img src="evidence/installed/vision-adjust.png" width="214" alt="Strength and quality controls">

### Custom LUT import and PNG export passed

[Watch the screen recording](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/heads/meetune/meevision-1.0.16/cinema/docs/lighting-1.0.16/evidence/installed/vision-lut.mp4) · [Android log](evidence/installed/vision-lut.txt) · [Library](evidence/installed/vision-imported.png) · [Split view](evidence/installed/vision-comparison.png)

The emulator recorded 42.9 seconds at a capture setting of 10 fps. The silent H.264 copy retains the screen timing, including the waits while the editor closes and reopens. The system returned test documents through an instrumentation monitor. This tests the signed app's document handling. The Android file picker interface itself was outside the test.

The editor imported a 2³ .cube that exchanges red and blue. It saved the look with **Use in all players**, reopened with the same selection and exported a 192 × 108 gradient. Android measured zero channel error across all 20,736 pixels. A second comparison with FFmpeg and NumPy on the pulled files confirmed identical green and alpha and the exact red/blue exchange. After Reset and Apply the editor reopened in Original and the library retained the LUT. This single editor test does not verify every player or a hardware video encoder.

| Input | Export |
|---|---|
| ![Input swatches](evidence/installed/Swatches.png) | ![Exported swatches](evidence/installed/Transformed.png) |

During reboot, Android System UI stopped responding and then recovered. The boot verification of the app completed in 545.793 seconds. The cold launch of the editor during this run reported 35.302 seconds to first frame. The emulator remained very slow.

### Hable under load

The [first recording](evidence/installed/hable-first-run.mp4) is a real 75-second emulator capture with the original timing, transcoded to silent H.264 for playback. It starts as Hable opens on a local test playlist. A synthetic two-finger double tap reached the window callback. The orb and text field appeared. The attempt to open the Joi editor then failed. At about 23 seconds the panel reports “The player changed. Ask again.” This is also the message shown when the command expires. The capture used a 12 fps recording setting and includes long stalls.

The [Android graphics sample](evidence/installed/hable-gfx.txt) shows the performance failure. Android flagged all 234 frames as janky across the instrumented MeeTune process, with 550 ms median and 2,500 ms p95. This includes launch, playlist animation, Hable and some concurrent screen recording. It does not isolate the orb or measure video decode. This emulator has no hardware virtualization. These timings cannot predict performance on a phone.

[Idle playlist](evidence/installed/hable-idle.png) · [Active orb](evidence/installed/hable-active.png) · [First test log](evidence/installed/hable-first.txt)

<img src="evidence/installed/hable-idle.png" width="214" alt="Joi playlist before activating Hable"> <img src="evidence/installed/hable-active.png" width="214" alt="Hable orb and command field in the installed APK">

### Opening the editor and controlling audio

The [second run](evidence/installed/hable-direct.txt) captured the panel during setup and used a fresh gesture for commands. Holding the orb opened Settings. Done returned to MeeTune. “Open Joi editor” went through in 12.022 seconds from gesture to submission, and the editor opened. The test canceled the editor and detected advancing playback of the generated local tone. The subsequent Pause attempt failed. The automated command took 273.579 seconds including the pre-gesture checks. The gap between starting the command-field check and clicking Go was over 160 seconds. Hable permits 45 seconds once it creates its session. The playback flag was still true after the wait, so this run never reached Play. The timeout and a changed session produce the same warning. The test cannot distinguish those causes conclusively.

[Settings](evidence/installed/hable-settings.png) · [Joi editor](evidence/installed/joi-editor.png) · [Player after the failed pause](evidence/installed/playing.png)

<img src="evidence/installed/hable-settings.png" width="214" alt="Settings opened from the active orb"> <img src="evidence/installed/joi-editor.png" width="214" alt="Joi editor after the typed command"> <img src="evidence/installed/playing.png" width="214" alt="Local test tone playing after pause failed">

### Isolated pause and resume passed

The [focused controls test](evidence/installed/hable-controls.txt) ran on the same installed APK after the emulator rebooted. It opened Hable with the same gesture, then filled in its visible command field and clicked Go through the Android views. This avoided the accessibility tree scans and screenshots during command entry. It left the app's safety checks unchanged. The playing flag turned off and the local playback clock read 13,403 ms. After the Play command, the flag turned on and the clock advanced to 15,791 ms. The emulator had no audio output, so this checks player state and position only.

The gesture-to-click intervals were 8.118 seconds for Pause and 5.112 seconds for Play, including test and rendering overhead. The [second graphics sample](evidence/installed/controls-gfx.txt) showed 109 of 109 frames flagged as janky, 150 ms median and 4,950 ms p95. These samples cover different workflows. No measured speedup is inferred.

[Pause response](evidence/installed/pause-reply.png) · [Paused state](evidence/installed/paused.png)

### Full assistant retry passed after reboot

The [post-reboot accessibility run](evidence/installed/hable-retry.txt) passed on the same signed APK. It checked the hidden state, double-tapped with two synthetic fingers, held the orb to open settings, returned and used a typed command to open the Joi editor. It then canceled, started the local tone, and submitted [Pause](evidence/installed/pause-command.png) and Play through Hable. The playback flag and clock were checked. The player paused at 57,239 ms and advanced to 59,407 ms after resuming.

The log's “Gesture and submit” timer includes the preliminary focus and accessibility searches. For Pause it logged 71.485 seconds in total, including about 44 seconds before the command-field check. That check to Go took about 27 seconds. The timeout stayed unchanged. This pass does not resolve the earlier intermittent failures or validate microphone input, audible playback, online music or 120 Hz.

## Regression results

[1,656 tests](evidence/gradle.tsv) passed across mobile (1,211), common (379), SABR (51) and the embedded My OTT app (15). Zero failures, errors or skips. Common and SABR were explicitly rerun after Gradle first reported them up to date. The 27 focused tests are included in this total. The mobile tests ran on the host test variant, with separate integrated debug and release builds. Native graphics in Robolectric emitted 6,642 image decoder “unimplemented” messages during the broader run. Earlier builds also emitted these messages. Passing assertions do not establish that every image decoded or that real codecs and streaming services work.

## Evidence ledger

| Check | Status | Evidence |
|---|---|---|
| Deterministic SDR core | PASS | Six Java tests including 90,000 identity colors with alpha, 2,000 malformed byte arrays, profiles, transfer curves, monotone tone matching, independent sessions and 10,000 adaptive updates |
| Production shader compared with Java LUT | PASS | [Mesa results](evidence/shader.txt). 32,768 samples per size, 17³/33³/65³. Maximum RGB channel error 2/255. Original exact. Split halves checked. 1,200 mode switches |
| Seven local SDR screen recordings | PASS | [Aggregate results](evidence/clips.txt) for 98 samples and 127,008 pixels. Original was exact. Adaptive produced 18 updates and matched across serial and interleaved sessions. All 168 ordered reference matches produced a change. This verifies data flow, without judging visual quality |
| Assistant gesture boundaries | PASS | [MotionEvent tests](evidence/gesture-run.txt). 500 recognized double chords, drag/cancel/extra finger/long hold rejection and position clamps |
| Player registration and eligibility | PASS | MeeVisionSessionTest uses an ExoPlayer interface test double with actual Media3 tracks. It checks no prepare on audio-only, protected, HLG, PQ, BT.2020, 10-bit and Dolby Vision inputs, plus repeated seek callbacks and release during queued activation. It cannot report decoder performance |
| UI and private files | PASS | Native-graphics Robolectric on API 34. Editor tab navigation, preview retention, profile save, import bounds, LUT deletion safeguards, confirmation expiry, lock and focus behavior covered by host tests |
| Upstream integration | PASS | [Source checks](evidence/integration.txt) and [11 disconnected Git fixtures](evidence/sync.txt), including rejection of unreviewed grading and navigation changes |
| Real microphone, wake reliability and provider playback | NOT RUN | Requires the intended speech service, acoustic conditions and authorized provider access. The wake detector is experimental and can miss or falsely detect speech |
| End-to-end movie playback and video export | NOT RUN | No verified phone playback, HDR transition, handoff, 4K decode, audio drift, HEVC encode, storage interruption or long-running export result |
| Physical GPU, sustained 120 Hz and 24-hour test | BLOCKED | No physical phone or remote device service attached. No Adreno, Mali, Tensor or Exynos performance claims. Mesa timings and animation step counts cannot establish phone FPS |

## Remaining release gates

Verify the signed ARM variant on real devices. Exercise every row of the [playback matrix](ENGINE.md) before enabling stable distribution. Test the wake detector with human speech and repeat the media tests on real sources, including rapid swipes, backgrounding, power saver, low storage, rotation and recovery after a renderer failure. Original is the safe fallback. Avoid grading footage that lacks reliable SDR metadata.

This preview does not include an HDR mastering workflow, a semantic classifier, per-channel profile overrides, isolated AETHER rendering, a cast receiver effect, or verified professional color calibration. The guest and host must still pass a complete licensing and device review before commercial distribution.


## Framework captures

These images are direct draws of the Android views with Robolectric native graphics on a solid test background. They are for layout inspection. They do not depict live media playback or a phone recording. The static position tests disable motion.

[Portrait](evidence/framework/hable-portrait.png) · [Landscape](evidence/framework/hable-landscape.png) · [Lens states](evidence/framework/hable-states.png) · [Navigation overlay](evidence/framework/prism.png) · [Position tests](evidence/panel-run.txt)

[Looks](evidence/framework/vision-Looks.png) · [Match](evidence/framework/vision-Match.png) · [Adjust](evidence/framework/vision-Adjust.png) · [Library](evidence/framework/vision-Library.png) · [Export](evidence/framework/vision-Export.png)

<img src="evidence/framework/hable-landscape.png" width="700" alt="Hable manual input and lens, centered near the bottom of the landscape test window">

[Six-second lens motion](evidence/framework/hable-motion.mp4) shows the production Android drawing code driven by a synthetic level curve. The test supplies 720 intervals of 8 or 9 ms and records every second draw. The exported clip has 360 frames at 60 fps and no audio. It is separate from the installed-app check.

[Focused results](evidence/focused.txt) cover 27 tests. [Packaging checks](evidence/package.txt) cover the integrated debug build, release packaging with vital lint, manifest comparison against 1.0.15, signature, alignment, checksums and cross-ABI payload equality. The permission set and existing exported flags are unchanged. The two additional settings activities are private. An independent security review is still pending.

[Hable captions](evidence/framework/assistant-captions.png) shows the Compose editor under Robolectric. The test opened and saved the screen three times. Hable inherited regular weight and a 29% offset, then kept bold text and the original offset when the movie setting changed to 7%. Hiding and restoring the words preserved the Hable choice and left the movie preferences unchanged.

[My OTT Player settings](evidence/framework/studio-player.png) shows the Color grading entry with the existing pin controls. Hindi and the example server are values selected in this test fixture.

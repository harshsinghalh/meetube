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

## Try it

1. **Hable**. Double-tap with two fingers on a supported screen in MeeTube, MeeTune or My OTT. Voice starts off. Type a command such as “pause” or “open Joi editor”. During speech, tap the orb to type. Hold it for settings. The light moving along the ring is the activity cursor. Tap outside to dismiss.
2. **Position**. In landscape the center of the orb is 80% down the available window. In portrait, Sensor uses 83%. Raised and Lower use 74% and 89%. This is a placement preference. The app does not have access to a phone’s physical fingerprint sensor coordinates. Opening the keyboard may shrink the available area.
3. **Captions**. In Hable settings, choose **Captions and transcript style**. The initial style comes from My OTT. You can disable Hable captions or change font, size, weight, text color, outline, background, opacity, motion, alignment and offset. Save changes there. The movie subtitle preferences stay independent.
4. **Navigation**. Interacting with the glass controls triggers a short spectrum highlight. Turn on **Always shimmer on navigation** in Hable settings for continuous motion while focused. Reduced animation settings can suppress motion. The orb itself stays hidden when idle.
5. **MeeVision**. Open it in MeeTube or MeeTune settings, or from the Player section in My OTT customization. Tap the overlapping circles during supported playback to switch Adaptive on or off. Hold them for the editor. The first activation can briefly rebuffer.
6. **Library**. Import a display-ready SDR 3D .cube, select the look and choose **Use in all players**. The library and saved selection are shared. To undo grading, select **Original** and **Use in all players**. A saved active LUT cannot be deleted until another choice has been applied.
7. **Match**. Select both a reference and target from the system picker. Use the split to inspect the look, double-tap to zoom, then choose how much tone or color should transfer. A saved match becomes a new LUT. The built-in test chart is a calibration aid. It does not represent decoded video.
8. **Export**. Use a fixed look to export a PNG, an SDR MP4, a 3D LUT, or settings-only JSON when there is no referenced LUT. Encoder support and memory vary. Keep the editor open. A LUT contains color transforms only. Use expendable copies until the full device export matrix has passed.

## Evidence ledger

| Check | Status | Evidence |
|---|---|---|
| Deterministic SDR core | PASS | Six Java tests including 90,000 identity colors with alpha, 2,000 malformed byte arrays, profiles, transfer curves, monotone tone matching, independent sessions and 10,000 adaptive updates |
| Production shader compared with Java LUT | PASS | [Mesa results](evidence/shader.txt). 32,768 samples per size, 17³/33³/65³. Maximum RGB channel error 2/255. Original exact. Split halves checked. 1,200 mode switches |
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

[My OTT Player settings](evidence/framework/studio-player.png) shows the Color grading entry with the existing pin controls. Hindi and the example server are values selected in this test fixture.

# Lighting 1.0.17 · UI review and test evidence

This build targets the controls used while watching, listening and editing. The [implementation](https://github.com/harshsinghalh/meetube/commit/4c03db44aea5a74699fb2ef22cce9b960026b37b) builds on the 1.0.16 preview. It keeps the Lighting app ID and uses an isolated branch. The stable update channel remains unchanged.

## What changed

The paired screenshots below are Android framework renders from Robolectric with native graphics. They show the actual view code on the host. They cannot establish a phone's frame rate, GPU blur quality or real media playback. The Android runtime section covers the limits of the emulator attempt.

### 1. MeeVision

**Why it mattered.** Each row of profiles scrolled sideways independently. The fourth profile often disappeared beyond the right edge. A tap removed and recreated the preview and the buttons above it.

**What changed.** The preview and header stay mounted. Choosing a manual profile updates the selection in place. A test switches profiles 240 times and checks that both the preview and the profile views are the same objects throughout. The test also checks preview identity across all five pages. The grade and source now draw only their respective sides of the divider. The layout sizes columns for available width and font scale. Each small color strip uses the profile transform on the same four reference colors. The main preview remains the place to judge the grade.

| Before | After | Adjust |
|---|---|---|
| <img src="before/vision-Looks.png" alt="Independent profile rows cut off at the right edge" width="245"> | <img src="after/vision-Looks.png" alt="Selected Nature Ultra profile and two-column swatch layout" width="245"> | <img src="after/vision-Adjust.png" alt="Strength slider, quality and skin-tone protection" width="245"> |

### 2. Hable

The keyboard entry had two outlines and touched the screen edges. Its width changed during layout. A single glass surface now measures with 14 dp side margins and a 358 dp width limit. Caption UI initializes on the first transcript. The 45-second command limit is unchanged. Expired commands and player changes now have distinct errors.

The placement tests check the default portrait center at 83% and landscape at 80%. The settings examples use Silver, Large and Lower. The settings test changes color, size and position, checks the selected and deselected states, verifies the orb and original button remain mounted and measures the control at both widths.

| Before | After | 320 dp settings | 405 dp settings |
|---|---|---|---|
| <img src="before/hable-portrait.png" alt="Previous field and orb" width="188"> | <img src="after/hable-portrait.png" alt="Inset field with a single rim" width="188"> | <img src="after/hable-settings-320.png" alt="Narrow settings and segmented controls" width="162"> | <img src="after/hable-settings-405.png" alt="Hable settings on a larger display" width="195"> |

### 3. Joi editor and player

The editor keeps the live album preview and the artwork, title, colors, fonts and background pages. Drawing the tool icons as paths removes the dependency on special glyphs in the device font. Save, cancel, history, tab, overflow and color controls gained larger touch areas. The scrolling tool strip still exposes a partial next item. A captured first pass exposed two low-contrast selection states, which were corrected before packaging. The blue and multicolor covers below are different test fixtures. The comparison covers the controls.

| Before | Artwork tools | Selected background | Player dock |
|---|---|---|---|
| <img src="before/editor0.png" alt="Earlier editor controls" width="189"> | <img src="after/editor0.png" alt="Artwork controls with vector symbols" width="189"> | <img src="after/editor4.png" alt="Selected wash control" width="189"> | <img src="after/album0.png" alt="Album with a three-button glass dock" width="189"> |

The shared navigation edge used to restart its fade-in on every move event. It now keeps the attack and release times separate. A native graphics test sends 240 move events, then checks that the rim is visible, the center stays clear and the light fades after release. A drag cancels any remaining dock animation. The standard song strip now stops scheduling draws when paused, including styles without portrait extraction. Custom loop content retains its independent behavior.

### 4. My OTT

The section bar draws a single moving highlight over the measured tab positions. The highlight updates in the draw pass. Reduced motion snaps to the selected section. The glass switch and black background choices are respected. The player sample precedes the grading shortcut, and searching for color grading no longer simultaneously shows an empty state.

| Effects before | Effects after | Player before | Player after |
|---|---|---|---|
| <img src="before/studio.png" width="186" alt="Previous effects page"> | <img src="after/studio.png" width="186" alt="Effects with teal glass selection and Sakura preview"> | <img src="before/studio-player.png" width="186" alt="Previous grading shortcut above the preview"> | <img src="after/studio-player.png" width="186" alt="Player preview followed by grading and independent pins"> |

| Compact before | Compact after |
|---|---|
| <img src="before/studio-compact.png" width="260" alt="Original compact player preferences"> | <img src="after/studio-compact.png" width="260" alt="Compact screen with English pinned in both language controls"> |

| Landscape before | Landscape after |
|---|---|
| <img src="before/studio-lighting.png" width="385" alt="Original left and right lighting controls"> | <img src="after/studio-lighting.png" width="385" alt="Landscape preview, glass navigation and independent left and right controls"> |

The ends of the horizontal tab strip can show partial neighboring labels. The selected section scrolls into view. These samples show different saved preferences. In the full-height Player example, the test deliberately pins Hindi. The compact example uses English.

## Evidence and limits

### Signed artifacts

The [APK tag](https://github.com/harshsinghalh/meetube/tree/lighting-apk-1.0.17-1) contains Android 10+ builds for ARM64, 32-bit ARM and x86_64. The release packaging and Android's release lint gate passed. All three packages use version code 10017. `apksigner` verified APK Signature Scheme v3. Signing certificate SHA-256 `32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055` was retained. All 3,235 non-native payload files, including nine DEX files, matched across the three APKs. I [downloaded and compared](downloads.txt) every APK plus the ARM64 alternate link and the hash list. Each download matched the local artifact byte for byte.

### Host checks

All 1,660 host tests passed without skips. The [suite summary](test-suites.csv) counts each suite once. Repeating the timing test does not increase the test count. The fifteen My OTT release tests include the guest launch, profile-scoped watchlists, independent audio, caption and server choices, save and retry, preview cancellation, the landscape layout and the compact layout. The integration checks and all eleven simulated upstream merge and conflict cases passed. GitHub Actions reported zero runs for the implementation commit at the time of checking.

### What the timings measure

Run `python3 cinema/docs/lighting-1.0.17/draw_times.py` to recompute this table from the raw traces. A 120 Hz display has 8.33 ms per interval. The values below are **host software rendering times** on Android 14 framework classes in Robolectric native graphics mode. They include cold samples. A window manager, hardware media decoder, compositor, physical display and GPU are outside these measurements.

| Host draw trace | Samples | Median ms | p95 ms | p99 ms | Max ms | Over 8.33 ms | Late including wakeup |
|---|---:|---:|---:|---:|---:|---:|---:|
| [hable-choice](traces/hable-choice.csv) | 240 | 18.040 | 32.019 | 70.324 | 119.726 | 238 (99.17%) | 239 in 6.08 s |
| [joi-loaded](traces/joi-loaded.csv) | 14,400 | 0.273 | 12.523 | 20.209 | 506.044 | 1,375 (9.55%) | — |
| [joi-pages](traces/joi-pages.csv) | 120 | 278.114 | 554.243 | 792.656 | 1272.854 | 120 (100.00%) | 120 in 37.66 s |
| [joi-rerun](traces/joi-rerun.csv) | 14,400 | 0.264 | 4.957 | 7.897 | 673.246 | 116 (0.81%) | — |
| [vision-drag](traces/vision-drag.csv) | 3,600 | 9.349 | 24.518 | 46.676 | 1383.473 | 2,318 (64.39%) | 2,652 in 61.68 s |

* **Joi dock and Sakuga timeline** — `JoiFrameStressTest` measures dispatch and software drawing on a 480 × 128 bitmap. The simulated Android clock advances by one 120 Hz interval per event. A host monotonic clock measures the work. There are 120 alternating swipes with 24 cancelled and 96 committed, plus a separate 1,000-selection assertion. The loaded run shared this four-CPU environment with the release build and emulator boot. The repeat ran after compilation and the My OTT tests. The emulator was still running. These two traces measure the same code under different load.
* **Full content views** — `GlassScreenStressTest` targets one input every 8.33 ms on the host's monotonic clock. The harness advances to the next available interval after a slow draw. It never runs a burst to catch up. Each input triggers view dispatch, layout when requested, and a full 405 × 876 software draw. The last column counts samples that finished over 8.33 ms after their scheduled start, including scheduler delay. Its duration runs from the first scheduled input to the last completed draw. The other columns measure work from actual start to finish. Neither column counts frames presented on hardware.
* **Stress cases** — the test changes all five Joi editor pages in rotation, alternates Hable's Silver and Ember controls, and drags the MeeVision comparison divider repeatedly. Checks cover active-tab visibility, control selection, the same mounted orb and preview, divider position and balanced canvas state. A new tab or palette selection on every scheduled tick is a deliberate overload case.
* **Reproduction** — set `JOI_CAPTURES` to an existing writable directory and run `:mobile:testStmobileDebugUnitTest` with `--tests '*JoiFrameStressTest' --tests '*GlassScreenStressTest'` under the project's Lighting build configuration. Use `--rerun-tasks` if Gradle reports an up-to-date test. Without the capture directory, the screen test runs the short functional case.

### Android runtime

An Android 10 x86_64 emulator with CPU emulation and SwiftShader reported an 8,333,333 ns SurfaceFlinger period. Android’s watchdog restarted the system process four times before a valid app measurement. A boot diagnostic inspected thread counts during startup. No valid app frame trace was obtained for this report. The host did not have KVM or a connected physical phone. Playback services, battery use, thermal behavior and delivered 120 fps on hardware remain unverified.

**Release decision.** This remains an experimental build. The repeated page switch test was particularly slow. Every editor page switch exceeded the 8.33 ms target on this host. The test rebuilds an entire screen on a software canvas, and the result warrants a follow-up on reuse of the editor’s tools.

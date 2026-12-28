# Lighting 1.0.17 · UI review and test evidence

This build targets the controls used while watching, listening and editing. The [implementation](https://github.com/harshsinghalh/meetube/commit/4c03db44aea5a74699fb2ef22cce9b960026b37b) builds on the 1.0.16 preview. It keeps the Lighting app ID and uses an isolated branch. The stable update channel remains unchanged.

## What changed

The paired screenshots below are Android framework renders from Robolectric with native graphics. They show the actual view code on the host. They cannot establish a phone's frame rate, GPU blur quality or real media playback. See the separate installed build results below.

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

## Evidence and limits

### Host checks

The debug mobile, common and SABR Media3 suites passed 1,211, 379 and 51 tests respectively, with zero skipped. A separate Hable settings test passed after that run. The integration checks and all eleven simulated upstream merge and conflict cases passed. No GitHub Actions run appeared for the implementation commit during this check.

### Stress test method

The [loaded draw trace](traces/joi-loaded.csv) comes from `JoiFrameStressTest` on Android 14 framework classes under Robolectric. It measures elapsed host time for input dispatch and software drawing, including the dock and Sakuga timeline, on a 480 × 128 bitmap. The simulated Android clock advances at 120 events per second. The host timer is independent. The test includes 120 alternating swipes, with 24 cancelled swipes and 96 committed swipes. Another test checks 1,000 direct tab changes.

The 14,400 loaded samples recorded a median of 0.273 ms, p95 of 12.523 ms and a maximum of 506.044 ms. 1,375 draws exceeded 8.33 ms. A release compile and an emulator boot shared the four-CPU environment. The timing includes host scheduling delays and excludes display presentation, media decoding, full-window rendering and GPU compositing. It cannot establish sustained 120 fps.

### Installed build

The signed Android runtime results are pending. Keep this build outside the stable channel. Playback services, physical hardware, battery use and long-session thermal behavior require additional verification.

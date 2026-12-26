# Testing MeeTube Cinema

## Standalone Lighting 1.0.5

[Download the verified APK](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.5-1/MeeTube-Lighting-1.0.5.apk) · [SHA-256 checksum](https://github.com/harshsinghalh/meetube/blob/lighting-apk-1.0.5-1/SHA256SUMS)

The downloaded APK matched the locally signed file byte for byte. It uses the 1.0.4 Lighting signing certificate. All 31 focused host tests passed, including the pattern and motion checks below. The regular player and the preview both call `LightStrip.attach` in the downloaded APK.

Build the upgrade with `./gradlew -Plighting -PemulatorAbi :mobile:assembleStmobileRelease`. Sign the universal APK with the original standalone Lighting certificate. Keep the key out of the checkout. This package is separate from Cinema and has automatic updates disabled.

### Fixed-frame comparison

Run `bash cinema/tools/watch-check/compare.sh` from a checkout containing the [1.0.4 Lighting source](https://github.com/harshsinghalh/meetube/tree/lighting-1.0.4-1) in its Git history. This uses the build tools listed below and Robolectric with native Android graphics. It feeds the same decoded high-contrast test pattern into both versions of the watch page's lighting view, with both saved LED switches on. The pattern includes narrow stripes near the corners and a sharp red-to-blue boundary.

Each number is the largest single-channel change between neighbouring rows on a 0–255 scale, measured at 20%, 50% and 90% of the distance from the outside edge towards the picture. The test measures the middle 80% of the display height and checks that neither light draws over the picture.

| Height in pixels | Left 1.0.4 | Left 1.0.5 | Right 1.0.4 | Right 1.0.5 |
| ---: | ---: | ---: | ---: | ---: |
| 360 | 231 | 7 | 243 | 7 |
| 540 | 230 | 5 | 243 | 6 |
| 720 | 230 | 5 | 243 | 5 |
| 1080 | 230 | 5 | 242 | 4 |
| 1280 | 230 | 4 | 242 | 4 |
| 1440 | 230 | 4 | 242 | 4 |

These are host measurements for this pattern with the older segmented mode enabled. They do not measure playback performance or perceived brightness on a phone. A separate stress test exercised one million synthetic updates through the sampler, transitions and inner and outer gradients.

### Motion and preview consistency

Pass `LIGHTING_APK=/path/to/MeeTube-Lighting-1.0.5.apk` to the comparison script to extract the packaged clip and verify it against the original before decoding. The motion test draws 360 frames on the host with native Android 11 and 14 graphics. It compares the preview and watch lighting views given the same input and timing, with legacy LED preferences enabled only for the watch view. It also checks that the sides change places with the moving colours and stay outside the picture.

The bitmaps matched on every frame in both Android versions, both with successful copies and with simulated texture fallback. The largest measured adjacent-row change in this clip was 4 on the left and 3 on the right at 800 × 360. The fallback run uses battery mode with 72 texture reads over 360 draws. These checks substitute decoded frames for hardware video capture. They do not exercise a device decoder or the full player.

### Colour processing in the APK

After building the release, run `bash cinema/tools/watch-check/apk-colours.sh /path/to/MeeTube-Lighting-1.0.5.apk` with a disposable Android 11 emulator. The test driver loads the colour sampler and both gradients from the signed APK in Android Runtime. It moves thin stripes across the corners while reversing the side colours 31 times. This check has no UI and requires no installation.

The downloaded build passed all 31 reversals on Android 11. The largest change between consecutive colour stops on a 0–1 scale was 0.0991 near the video and 0.0572 towards the outside. These measurements cover the gradient inputs, before drawing pixels.

### Signed APK playback procedure

Full player verification remains open for 1.0.5. The local Android 11 emulator could run the colour code, but its package manager failed to start during testing. GitHub returned HTTP 422 when asked to run the emulator workflow. The historical recordings below show older Cinema versions.

[WatchProbe](tools/watch-check/WatchProbe.java) plays a local contrast pattern through the watch activity on a disposable emulator. It enables both legacy LED keys on the previous APK, checks for horizontal steps, then repeats the check after an in-place install and after 64 pause, seek and resume cycles. A separate playback checks that the two lights reverse with the video. The test does not invoke the preview renderer.

Build the instrumentation package with `bash cinema/tools/watch-check/build.sh /path/to/empty/output` using JDK 21, Android SDK 37.0, FFmpeg and zip. Sign `tests-unsigned.apk` with the same certificate. Put `old.apk`, `new.apk` and `tests.apk` in an empty directory, start a fresh Google APIs emulator on port 5554, then run [run.sh](tools/watch-check/run.sh) from that directory. This changes the emulator's display settings. Use only a disposable emulator.

## Continuous side lighting in 1.0.4

[Compare the two versions](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.4/comparison.mp4) on the same 12-second clip. Version 1.0.3 plays above 1.0.4. Look at the edges of the mountains and their reflections. The clip contains a **brief flash at 9.3 seconds**.

The old gradient held a colour across most of a row when it differed sharply from its neighbour. A logo or narrow shadow could turn into a horizontal bar. The new [gradient](src/main/java/com/newtube/mobile/cinema/EdgeGradient.java) blends the 32 samples on each side into 65 equally spaced colour stops, including both endpoints. The colours stay within the local range. The shader draws only inside the margins. No blur pass touches the picture or the strips.

The old LED switch could force the hard boundaries back on after an upgrade. Individual LED blocks now require an explicit choice in Settings → Cinema. Intensity, falloff, saturation, solid colour and the switches for the two sides retain their values.

### How much smoother are the sides?

For each of the 360 rendered frames we measured the largest change between neighbouring rows on each side. We averaged red, green and blue separately across columns 8–23 counting out from the video, then took the largest absolute channel change between consecutive rows from 108 through 409. This keeps the controls out of the measurement.

| Mean per frame, on a 0–255 scale | 1.0.3 | 1.0.4 |
| --- | ---: | ---: |
| Largest row change on the left | 23.45 | 4.92 |
| Largest row change on the right | 23.75 | 4.31 |
| Peak channel next to the picture on the left | 169.41 | 169.13 |
| Peak channel next to the picture on the right | 170.98 | 170.79 |

The maximum step per frame fell by 79% on the left and 82% on the right on this clip. The peak channel next to the picture changed by less than 0.2% on either side. As in 1.0.3, Natural falloff retains about 64% of the colour halfway across the strip and 32% near the outside. These are measurements of encoded pixels. They cannot predict perceived brightness on a particular screen.

Reproduce the comparison from a checkout with the release tags, FFmpeg and NumPy.

```bash
mkdir -p cinema/build/frames
git show cinema-v1.0.3:cinema/docs/demo.mp4 > cinema/build/frames/previous.mp4
python3 cinema/tools/lighting_compare.py cinema/build/frames/previous.mp4 cinema/docs/demo.mp4
```

### Checks for 1.0.4

All 1,488 host tests passed without skips, including 1,082 mobile tests, 355 shared tests and 51 SABR tests. The native rendering tests cover the video boundary, a red-to-green step next to a solid blue edge, all falloff modes, 128 layout changes and the saved LED setting. The gradient tests cover a one-zone colour accent, gradual changes and 10,000 pairs of mirrored inputs.

One million synthetic updates exercised the sampler, temporal interpolation and both gradients. All output channels stayed finite and in range. The median was 0.0070 ms, p95 was 0.0088 ms and p99 was 0.0784 ms on the Linux host. These times exclude copying the video, building Android shaders, drawing and display latency.

[The Android 11 upgrade check](https://github.com/harshsinghalh/meetube/actions/runs/51129464327/job/157896038758) installed 1.0.3 with LED segments on, then installed 1.0.4 over it. The regular watch page played the bundled video with the ambient reader disabled, with only the texture fallback available and after 24 pause, seek and resume cycles. Both colour directions passed in all three cases. Across the six screenshots, the largest step between adjacent rows was four channel values at columns 108 and 1091, rows 162–377. The test allows up to 12.

The [Android 11 screen recording](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.4/watch.mp4) shows the watch page after the seek test. The [comparison](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.4/comparison.mp4) uses the preview renderer so the two versions can be measured on identical frames.

On Android 14, the [first emulator](https://github.com/harshsinghalh/meetube/actions/runs/51129464327/job/157896038372) lost its connection during playback. With a [different graphics backend](https://github.com/harshsinghalh/meetube/actions/runs/51130150723) at 1200 × 540, the normal capture path passed both colour checks, including [blue on the left and pink on the right](docs/watch-14.png). The forced texture fallback showed the opening colours but missed the reversed scene within the test window. The same result occurred [at 800 × 360](https://github.com/harshsinghalh/meetube/actions/runs/51131123125). Both used software decoding and stopped before the seek test.

The APK passed signature, alignment and checksum checks. The 1.0.3 signing certificate is unchanged. Device checks use the x86_64 debug build and a local clip. The signed ARM build on a physical device and live streaming still need verification.

## Watch page lighting in 1.0.3

The original demo uses the offline test player. The watch page plays video through Media3, usually on a TextureView. In [the 1.0.2 reproduction](https://github.com/harshsinghalh/meetube/actions/runs/51069646480), forcing the ambient reader into its failure state stopped both strips while the video continued to play. Android 11 showed the older background effect. Android 15 showed black side bars. The diagnostic run completed successfully because it logged the failure for comparison.

Cinema now requests a 32 × 64 copy from the active playback surface. If the regular video surface is unavailable or a copy fails, it can sample the displayed texture. This fallback reuses a bitmap and waits at least 100 ms between reads because reading a texture can block the UI thread. The strip retries the surface after three seconds or when it changes. A separate check catches a successful but empty copy. It keeps genuinely black scenes dark. HDR uses the active SurfaceView, without falling back to the hidden texture.

[WatchLightingTest](src/androidTest/java/com/newtube/mobile/cinema/WatchLightingTest.java) opens the bundled clip as a downloaded video on the normal watch page. It measures the colour and falloff at three positions in each margin, then lets playback reach the scene where pink and blue trade places. It repeats both checks with the ambient reader disabled, with the regular capture source unavailable and after 24 pause, seek and resume cycles.

An early test kept seeking into the middle of the clip. [It detected the opening colours but missed the reversal](https://github.com/harshsinghalh/meetube/actions/runs/51070766531). The first two keyframes are at 0 and 8.33 seconds. The updated test lets playback run across the transition and checks the playback position before accepting a screenshot. The colour thresholds are unchanged.

[Android 11 passed all three checks](https://github.com/harshsinghalh/meetube/actions/runs/51071583378/job/157693256210) after updating the x86_64 debug build from 1.0.2 to 1.0.3. The saved control speed was still present after playback.

Early Android 15 runs used emulator 37.3.10. The first attempt showed an unresponsive Pixel Launcher dialog over the video. Later attempts lost the graphics connection or stalled during playback, [even with the emulator’s hardware decoder disabled](https://github.com/harshsinghalh/meetube/actions/runs/51075080061). The emulator also logged invalid graphics buffers in the 1.0.2 run.

On emulator 35.6.11 the [software decoder run](https://github.com/harshsinghalh/meetube/actions/runs/51117290509) advanced the playback clock while both the picture and the margins stayed black. A [diagnostic run](https://github.com/harshsinghalh/meetube/actions/runs/51117596484) with the same app captured [blue on the left](docs/watch-15-blue.png) and [pink on the left](docs/watch-15-pink.png) before the emulator disconnected. The two screenshots show the colours in opposite positions. Both passed the colour and fade checks across all 41 sampled rows per side. A [landscape-only run](https://github.com/harshsinghalh/meetube/actions/runs/51118628156) also lost its emulator connection. The full Android 15 watch-page stress test remains unverified.

The emulators played the bundled clip locally. Live YouTube playback and the signed ARM release on a physical phone remain untested. The 1.0.3 release APK has the same package and signing certificate as 1.0.2.

All 1,484 host tests passed without skips. The mobile suite covered 1,078 tests, shared code 355 and SABR 51. This includes two watch-page capture tests for missing producers, failed and empty copies, paused playback and genuine black frames. A separate stress run covered one million colour updates. Sampling and one interpolation step took 0.0070 ms at p95 and 0.0351 ms at p99 on the Linux host. These figures exclude frame capture, drawing and display time.

### Compare the recording with the demo

[1.0.2 on Android 15](docs/watch-before.png) · [1.0.3 on Android 15](docs/watch-15-pink.png) · [1.0.3 on Android 11](https://github.com/harshsinghalh/meetube/blob/cinema-v1.0.3/cinema/docs/watch-page.png) · [Texture fallback](https://github.com/harshsinghalh/meetube/blob/cinema-v1.0.3/cinema/docs/watch-fallback.png) · [Watch the app recording](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.3/watch.mp4)

The Android 11 emulator recorded the regular watch page after the seek test. Both the recording and the [original demo](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.3/demo.mp4) include a **brief flash**. The recording uses the same clip, with the controls hidden. It covers the first ten seconds. The demo runs for twelve seconds and includes a dark section at the end.

The percentages show how much colour remains at two distances from the picture. We used the average peak RGB channel beside the picture as 100% on each side, following the measurement method below. The two videos have different durations and frame rates, so their absolute brightness can differ.

| Video | Left halfway | Left outside | Right halfway | Right outside |
| --- | ---: | ---: | ---: | ---: |
| Published demo, 360 frames | 64.2% | 31.9% | 64.1% | 32.0% |
| Watch page, 231 frames | 64.1% | 32.0% | 64.5% | 32.2% |

To reproduce the measurements with FFmpeg, ffprobe and NumPy, save the recording as `watch.mp4` in the repository root and run the command below. It reads every recorded frame once.

```bash
git show cinema-v1.0.3:cinema/docs/demo.mp4 > demo-103.mp4
python3 cinema/tools/lighting_compare.py --recording demo-103.mp4 watch.mp4
```

## What changed in 1.0.2

[Watch the same frames in both versions](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.2/comparison.mp4). The top half shows Uniform lighting in 1.0.1. The bottom half shows Natural lighting in 1.0.2. **The clip contains a brief flash at 9.3 seconds.**

The light next to the picture stayed within 1% of its previous colour level on both sides. In the new render, the colour level halfway across each margin was about 64% of the level next to the picture. Near the outside it was about 32%.

| Mean peak RGB channel (0–255) | Beside the picture | Halfway across | Near the outside |
| --- | ---: | ---: | ---: |
| Left, 1.0.1 | 169.92 | 155.08 | 155.08 |
| Left, 1.0.2 | 169.41 | 108.72 | 54.09 |
| Right, 1.0.1 | 171.43 | 156.50 | 156.51 |
| Right, 1.0.2 | 170.98 | 109.66 | 54.65 |

For each pixel we took the largest red, green or blue value, then averaged over all 360 frames of the two original renders. The measurement covers rows 108 through 409. Columns 2–5, 58–61 and 114–117 count outwards from each edge of the picture, starting at zero. The strips extend 120 pixels on each side. The results describe encoded colours. Physical brightness depends on the display and its settings.

To reproduce the comparison with NumPy and FFmpeg, run the following from the repository root.

```bash
mkdir -p cinema/build/frames
git show cinema-v1.0.1:cinema/docs/demo.mp4 > cinema/build/frames/uniform.mp4
git show cinema-v1.0.2:cinema/docs/demo.mp4 > cinema/build/frames/natural.mp4
python3 cinema/tools/lighting_compare.py cinema/build/frames/uniform.mp4 cinema/build/frames/natural.mp4
```

All 17 focused host tests passed. The native graphics tests checked all four settings, including sharp colour boundaries, disabled sides, solid colours and 128 layout changes with unequal, single-pixel or missing margins. A separate run of the colour sampler and transition code kept all output channels in range through one million synthetic updates.

[Android 11 and Android 15 emulators](https://github.com/harshsinghalh/meetube/actions/runs/51061380137) passed all four playback checks after an in-place upgrade from the 1.0.1 debug APK. They verified both sides together, left-only LED segments, a right-only solid colour and Uniform mode. A saved preference survived the upgrade and playback. The signed ARM release APK uses the same certificate as 1.0.1. Testing on a physical device is still needed to measure display latency and viewing comfort.

## What changed in 1.0.1

[Compare the two earlier versions](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.1/comparison.mp4) with 1.0.0 above and 1.0.1 below. Both play the same clip. **There is a brief flash at 9.3 seconds.**

We compared the default lighting in the two [Android preview renders](#reproduce-the-visuals) over all 360 frames. This includes the change from 75% to 100% default intensity. The figures describe the video pixels. A phone’s brightness in nits and how bright the light feels will vary.

| Mean over the clip | 1.0.0 | 1.0.1 | Ratio |
| --- | ---: | ---: | ---: |
| Relative luminance, both margins | 0.01110 | 0.12428 | 11.20× |
| Left | 0.01018 | 0.11650 | 11.44× |
| Right | 0.01202 | 0.13207 | 10.99× |
| Relative luminance, outer half of both margins | 0.00374 | 0.12205 | 32.67× |
| Largest minus smallest RGB channel, 0–255 | 22.51 | 130.29 | 5.79× |

The comparison uses the full 120-pixel width of each margin, rows 108 through 409 of each 1200 × 540 frame, clear of the controls. The outer half covers the 60 pixels closest to each screen edge, where the old fade was darkest. FFmpeg decodes each original MP4. The script converts the resulting RGB values to linear light assuming sRGB and applies Rec. 709 luminance coefficients. To repeat it, install NumPy and FFmpeg, then run these commands from a checkout with the release tags.

```bash
mkdir -p cinema/build/frames
git show cinema-v1.0.0:cinema/docs/demo.mp4 > cinema/build/frames/before.mp4
git show cinema-v1.0.1:cinema/docs/demo.mp4 > cinema/build/frames/uniform.mp4
python3 cinema/tools/lighting_compare.py cinema/build/frames/before.mp4 cinema/build/frames/uniform.mp4
```

All 14 focused host tests passed. Native Android graphics tests checked every row of a hard red-to-green cut, the boundary of the video, all 32 LED segments, independent sides and solid colour mode. The colour tests covered grey scenes, white text, saturation, intensity and one-sided flashes.

A separate stress run used `CINEMA_STRESS=1000` with `EdgeColoursTest` for one million synthetic updates. Every channel stayed finite and within range. The median for sampling and one interpolation step was 0.005088 ms, p95 was 0.006780 ms and p99 was 0.072557 ms on the Linux host. These figures exclude Android surface capture, drawing and display time. End-to-end latency and 120 Hz playback still need physical device measurements.

[Android 11](https://github.com/harshsinghalh/meetube/blob/cinema-v1.0.1/cinema/docs/android-11.png) and [Android 15](https://github.com/harshsinghalh/meetube/blob/cinema-v1.0.1/cinema/docs/android-15.png) emulators [passed all three playback checks](https://github.com/harshsinghalh/meetube/actions/runs/51058690965) after an in-place upgrade of the x86_64 debug APK from 1.0.0 to 1.0.1. The tests sampled two columns in each margin with both gradients enabled, the left LED segments alone and the right solid colour alone. The saved preference was still present after playback. Both ARM release APKs have the same signing certificate. The emulator checks do not cover a physical ARM phone or the stable update feed.

## What was checked for 1.0.0

The host tests ran on Linux with JDK 17. The [light](https://github.com/harshsinghalh/meetube/blob/cinema-v1.0.0/cinema/docs/liquid.png) and [dark](https://github.com/harshsinghalh/meetube/blob/cinema-v1.0.0/cinema/docs/colour.png) renders use Robolectric’s native Android 14 graphics renderer. They show the offline player views with decoded video frames supplied to the capture callback. The demo runs at 30 fps and switches styles at six seconds. It cannot measure capture latency or display refresh rate.

| Check | Result |
| --- | --- |
| Android host tests | 1,472 passed with no skips. The mobile suite covered 1,066 cases, shared code 355 and SABR 51. |
| Colour processing | 100,000 synthetic samples across 100 combinations of controls. All output channels stayed finite and within range. |
| Offline Sakuga engine | The browser exercised all 14 mapped player events and 500 rapid seeks twice, once with modern Canvas and once without roundRect. It made no external requests. Particles and lettering cleared after both runs. |
| Sync | An unchanged upstream and a clean merge succeeded. A conflict and a change to a protected directory both stopped. All four left main untouched. |
| Update policy | The host tests accepted a newer matching package and rejected a foreign package, a downgrade, a repeated version, mismatched metadata and missing or different certificates. The release check also rejected an APK signed with a different key. |
| Device testing | The [Android 11 and 15 emulator tests](https://github.com/harshsinghalh/meetube/actions/runs/51052835263) passed on the x86_64 debug build. Each verified both margins, 36 play/pause taps, 36 seeks and two activity recreations. Each upgraded a minimal test package from version code 9999 to 10000 and retained saved Cinema preferences after playback. A physical phone, a live stream, an HDR panel and a production update from the stable feed still need testing. |

A standalone run of `EdgeColoursTest.stress` measured 0.000902 ms at the median, 0.004747 ms at p95 and 0.007892 ms at p99 for colour sampling and one interpolation step. Across two full Gradle runs, p95 ranged from 0.004136 to 0.005338 ms and p99 from 0.005949 to 0.021572 ms. These figures exclude video decoding, Android frame capture, scheduling, drawing and display latency. The capture intervals alone exceed 0.1 ms. A 120 Hz display presents a frame about every 8.33 ms.

The initial Android 11 run exposed an exception in an older WebView even though playback continued. The player now draws rounded corners with tangent arcs when Canvas lacks `roundRect`. The [first run](https://github.com/harshsinghalh/meetube/actions/runs/51051579591) showed the problem three times. The device checks now scan the WebView log for uncaught Sakuga exceptions. Both emulators passed after the fix.

![An Android 11 emulator capture during rapid playback taps and seeks](docs/sakuga.png)

[Android 15 during repeated seeks](docs/rapid-seek.png)

## Run the checks

Use the [build prerequisites](../README.md#build-from-source), Python 3, Git and Chromium. From a full checkout with submodules, run the following commands.

```bash
python3 -m pip install playwright
python3 -m playwright install chromium
cinema/tools/verify.sh
```

This exercises the sync fixtures, release metadata, offline effects, mobile, common and SABR tests, plus debug and release builds. Two shared playback tests now explicitly opt in to volume boost. A separate regression test checks the default gain with boost off.

The source construction benchmark uses four local fixtures with 200 warmup and 200 measured iterations each. Gradle writes XML results under each module’s `build/test-results/` directory. To use a system browser, set `CHROMIUM` to its absolute path.

On a disposable x86_64 Android emulator, run `cinema/tools/device.sh emulator-5554` with the actual emulator serial. The script changes the emulator’s size, density and rotation settings. The instrumented test checks for colour at both edges, repeatedly pauses and seeks, recreates the activity twice and verifies that style choices persist. A second test samples three columns per margin during preview playback. It checks that each side gets darker towards the outside in Natural mode, stays even in Uniform mode and goes black when disabled. The watch page test above covers the main player.

### Before promoting a build

- Install alongside upstream MeeTube. Play the offline clip and a live video in landscape. Check a full-width video, a portrait short, picture-in-picture and a return from the background. Verify that disabling each side works independently and that stopping playback stops capture.
- Switch styles while paused. Try **Use original player**, reduced motion, battery saver, missing WebView and a device without wide-gamut support. Verify that playback, audio, captions and seeking still work.
- Upgrade an older Cinema installation with saved preferences. Check cancellation, a bad download and a valid update. Verify that a new upstream install leaves Cinema untouched.
- Capture Android FrameTimeline traces on 60, 90 and 120 Hz phones with lighting off and on. Compare missed frames, CPU, power and heat after a sustained playback session. Use a high-speed camera for picture-to-light delay. Record the phone, Android version, video format, refresh mode and sampling setting with each result.

## The colour path

A worker requests a 32 × 64 copy of the video surface. Only the four outer columns on each side contribute to the result. Each pair of rows makes one of 32 zones. Colourful pixels near the edge carry more weight than neutral pixels farther in. Two Gaussian kernels blend samples from the same edge. On Android 9 and newer, the fade modes mix in a broader gradient with increasing distance from the video. Uniform mode and older devices use the inner gradient throughout. The first and last samples extend to the endpoints, so the two sides never mix. Legacy LED preferences are ignored. Solid mode averages each side separately. The colour code reuses its arrays and draws transitions on Android animation callbacks. A failed capture retries at a lower rate. Protected video may leave black margins.

The two sides share the same falloff curve. On each side, the pixel touching the video has distance `d = 0` and the one at the outside of the display has `d = 1`. Light opacity is `1 / (1 + (k × d)²)`. Gentle, Natural and Steep use `k` values of 0.9, 1.2 and 2.5. Uniform has no horizontal fade. The view caches a horizontal gradient for each margin and darkens the colour over the black player background. It applies this after drawing any sparkles. Corner glow reduces the shading at the top and bottom in multicolour mode. The picture itself stays outside the draw area.

| Sampling mode | Delay after the last copy |
| --- | --- |
| Automatic | 33 ms at 90 Hz and above, 50 ms otherwise |
| Battery saver, low memory or heat limit | 160 ms |
| Balanced | 83 ms |
| Performance | 33 ms |
| Ultra | 17 ms |

Automatic precision uses a half-float RGBA buffer on wide-gamut displays from Android 8 where memory permits. The fallback uses 8-bit channels. Android does not reliably report the panel’s physical bit depth. A 16-bit float buffer cannot guarantee 10-, 12- or 16-bit display output. The window, compositor and source video all affect the final colours.

[Scene.java](src/main/java/com/newtube/mobile/cinema/Scene.java) contains a two-split decision tree trained on 12,000 synthetic transitions. It chooses how quickly to follow a steady scene, a hard cut or a flash. The edge pixels supply the colours. Run `python3 cinema/tools/train.py` with NumPy and scikit-learn 1.8.0 to regenerate the tree. It needs no model download or video upload.

## Reproduce the visuals

[Afterglow](src/main/res/raw/tide.mp4) is a 12-second test loop with two cuts, a short flash at 9.3 seconds and a near-black interval. Rebuild it with a C++17 compiler and FFmpeg using `cinema/tools/clip.sh`. To render the preview images and video, use the following commands.

```bash
mkdir -p cinema/build/frames
ffmpeg -loglevel error -y -ss 2 -i cinema/src/main/res/raw/tide.mp4 -frames:v 1 cinema/build/frames/tide.png
./gradlew :mobile:testStmobileDebugUnitTest --tests '*PreviewRenderTest' --rerun
CINEMA_RENDER=1 ./gradlew :mobile:testStmobileDebugUnitTest --tests '*PreviewRenderTest' --rerun
```

Check the results in `cinema/build/frames/` before copying them to [docs](docs/). The demo includes a brief flash.

The local Sakuga engine comes from [this revision](https://github.com/LeeHongji/sakuga-ui/tree/fcb5255a6a961cffdfdeade15ac028c17c2c566d). [The import script](tools/sakuga.py) translates 17 Japanese sound cues and wraps the original engine for offline use. Pass the checked-out Sakuga directory as its argument. Regeneration uses Node and the pinned esbuild version to target Chromium 70 syntax, including the stock Android 10 WebView. Normal Android builds use the checked-in output. [Player events](src/main/assets/sakuga/player.js) select the effects. [SakugaMotion](src/main/java/com/newtube/mobile/cinema/SakugaMotion.java) adapts eight motion presets to Android controls. Unrelated web widgets are outside the Android integration.

### Sakuga on a stock Android WebView

A modern browser with an older Canvas API still understands newer JavaScript. Use an Android 10 emulator with its original WebView to check the parser and rendering path together. The standalone test below extracts the player assets from the specified APK and starts a WebView with the same access restrictions as the player. The test package has no internet permission. It does not start the full Lighting app or test its media service.

Set `ANDROID_SERIAL` to the test emulator and `APK` to the installer under test. Use JDK 21 and Android build tools 36.0.0. The signing key below is disposable and only for the test package.

```sh
out=$(mktemp -d)
bash cinema/tools/webview-check/build.sh "$out" "$APK"
keytool -genkeypair -keystore "$out/test.jks" -storepass android -keypass android \
  -dname 'CN=Local test' -keyalg RSA -validity 2 -alias test
"$ANDROID_HOME/build-tools/36.0.0/apksigner" sign --ks "$out/test.jks" --ks-pass pass:android \
  --out "$out/test.apk" "$out/tests-unsigned.apk"
adb install --no-streaming -t -r "$out/test.apk"
adb shell am start -S -n check.sakuga/.Effects
adb logcat -T 60 -s SakugaCheck:I
```

Look for the current WebView version followed by 14 moves, a seek centered at (74, 210) and active particles. The four values in the idle sample are remaining particles, remaining words, animation callbacks (capped at 120) and elapsed milliseconds since starting the effects. The first sample is requested seven seconds after the callback. A pass requires zero particles, zero words and no errors. Late cleanup is recorded as `DELAYED` and preserves the failed first check. Stop logcat and run `adb uninstall check.sakuga` to remove the test package.

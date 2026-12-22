# Testing MeeTube Cinema

## What was checked for 1.0.0

The host tests ran on Linux with JDK 17. The [light](docs/liquid.png) and [dark](docs/colour.png) renders use Robolectric’s native Android 14 graphics renderer. They show the offline player views with decoded video frames supplied to the capture callback. The demo runs at 30 fps and switches styles at six seconds. It cannot measure capture latency or display refresh rate.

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

[Android 11 playback](docs/android-11.png) · [Android 15 playback](docs/android-15.png) · [Android 15 during repeated seeks](docs/rapid-seek.png)

## Run the checks

Use the [build prerequisites](../README.md#build-from-source), Python 3, Git and Chromium. From a full checkout with submodules, run the following commands.

```bash
python3 -m pip install playwright
python3 -m playwright install chromium
cinema/tools/verify.sh
```

This exercises the sync fixtures, release metadata, offline effects, mobile, common and SABR tests, plus debug and release builds. Two shared playback tests now explicitly opt in to volume boost. A separate regression test checks the default gain with boost off.

The source construction benchmark uses four local fixtures with 200 warmup and 200 measured iterations each. Gradle writes XML results under each module’s `build/test-results/` directory. To use a system browser, set `CHROMIUM` to its absolute path.

On a disposable x86_64 Android emulator, run `cinema/tools/device.sh emulator-5554` with the actual emulator serial. The script changes the emulator’s size and density. The instrumented test checks for colour at both edges, repeatedly pauses and seeks, recreates the activity twice and verifies that style choices persist.

### Before promoting a build

- Install alongside upstream MeeTube. Play the offline clip and a live video in landscape. Check a full-width video, a portrait short, picture-in-picture and a return from the background. Verify that disabling each side works independently and that stopping playback stops capture.
- Switch styles while paused. Try **Use original player**, reduced motion, battery saver, missing WebView and a device without wide-gamut support. Verify that playback, audio, captions and seeking still work.
- Upgrade an older Cinema installation with saved preferences. Check cancellation, a bad download and a valid update. Verify that a new upstream install leaves Cinema untouched.
- Capture Android FrameTimeline traces on 60, 90 and 120 Hz phones with lighting off and on. Compare missed frames, CPU, power and heat after a sustained playback session. Use a high-speed camera for picture-to-light delay. Record the phone, Android version, video format, refresh mode and sampling setting with each result.

## The colour path

A worker requests a 32 × 32 copy of the video surface. Only the four outer columns on each side contribute to the result. Each pair of rows makes one of 16 zones. Solid mode averages each side separately. The colour code reuses its arrays and draws transitions on Android animation callbacks. A failed capture retries at a lower rate. Protected video may leave black margins.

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

The local Sakuga engine comes from [this revision](https://github.com/LeeHongji/sakuga-ui/tree/fcb5255a6a961cffdfdeade15ac028c17c2c566d). [The import script](tools/sakuga.py) translates 17 Japanese sound cues and wraps the original engine for offline use. Pass the checked-out Sakuga directory as its argument. [Player events](src/main/assets/sakuga/player.js) select the effects. [SakugaMotion](src/main/java/com/newtube/mobile/cinema/SakugaMotion.java) adapts eight motion presets to Android controls. Unrelated web widgets are outside the Android integration.

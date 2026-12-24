# MeeTube Lighting 1.0.10 • Player previews

[Download the signed APK](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.10-1/MeeTube-Lighting-1.0.10.apk) · [My OTT settings](../../MY_OTT.md) · [MeeTune controls](../../JOI.md)

These Android test renders use the player views from this version under Robolectric. They show layout and drawing with controlled inputs. A phone's display, decoder and GPU affect light, glass and motion. The captures do not measure device frame rates.

## My OTT

The expanded player row includes audio, captions, quality, sources, episodes, tuning and extra actions. This fixture uses a plain background so the glass rim, caption selection and glowing playhead are visible. Live video refraction depends on the Android version and GPU.

[Watch the dock expand and the timeline change direction](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-1.0.10-1/cinema/docs/lighting-1.0.10/controls.mp4)

![Collapsed controls](ott-controls.png)

![Expanded controls with the playhead moving forward](ott-scrub.png)

The 3.2-second silent clip uses 80 draws of the My OTT controls at 40 ms intervals. The test presses the arrow, sends one touch gesture with 32 moves and a reversal, and checks the final seek on release.

Hold **My OTT**, choose **Customize** and scroll to **Effects and feedback**. Choose **Home animation → Sakura** for petals. In the Sakuga section, **Animate timeline while dragging** controls the moving trail and release effect. **Progress glow** can stay on with motion off.

<img src="ott-settings.png" width="340" alt="Effects switches, home animation and local caption preference">

## Landscape side lighting

The same frame from the included *Afterglow* demo at 2.5 seconds drives the Android light view in each example. The test supplies a scaled capture at the point where the Android decoder normally delivers it. The two outside margins come from the renderer. The test checks all 921,600 pixels in the video rectangle for unwanted overlays before displaying the frame.

Choose **Light spread → Focused** for the narrowest blend near the picture. Use **Falloff** for brightness toward the outside edge.

![Focused lighting](light-0.png)

<details>
<summary>Compare Soft and Diffuse</summary>

**Soft**

![Soft lighting](light-1.png)

**Diffuse**

![Diffuse lighting](light-2.png)

</details>

## MeeTune

[Watch the silent 8.96-second artwork strip preview](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-1.0.10-1/cinema/docs/lighting-1.0.10/meetune.mp4)

<img src="meetune.png" width="340" alt="Joi portrait player with the Cinematic artwork strip">

The clip is made from 224 consecutive draws of the player view at 40 ms intervals. The track metadata and playback clock are test inputs. The cover is MeeTune’s generated fallback. A chosen strip photo or video takes priority over the illustration. Select **Cinematic** under Joi settings to try this look on an existing installation.

## Verification

| Check | Result |
| --- | --- |
| Signed APK | Android 8+ with ARM64, ARMv7 and x86-64. Verified APK signatures v2 and v3, the previous Lighting certificate, version code 10010, ZIP integrity and alignment. The package name is `io.github.harshsinghalh.meetube.lighting`. |
| Distribution | Downloaded both GitHub URLs. Each returned HTTP 200 and 103,778,158 bytes matching the signed file byte for byte. |
| Mobile tests | **All 1,123 passed together on the final run with no skips.** The first full run passed 1,118 of 1,123 tests. The Android 11 dialog capture, casting timeout and three karaoke cases all passed on targeted reruns. The karaoke worker deadlines were sensitive to concurrent build load. Both Android versions exercise the settings controls. Only Android 14 exports the dialog image. |
| Embedded My OTT | All 5 release unit tests passed, including guest setup, the local database, updater isolation, caption preferences and player controls. The player test uses the host renderer, checks 101 seek positions, invalid input, pointer reversal and 12 button actions across two settings configurations. |
| Lighting | 9 Android light-view tests passed, including alternating colors, simulated channel logos, both edges, four brightness falloffs, three spreads and the untouched video rectangle. |
| Motion | The Android timeline test exercised 3,000 draw states across three tempos on API 30 and 34. The separate Canvas stress test exercised 500 rapid seeks per mode in two modes. |
| Updates | All 7 sync cases passed, including a protected MeeTune change. The embedded source pin, separate process, Room schema, native libraries and APK classes were checked. |

[Check the published SHA-256](https://github.com/harshsinghalh/meetube/blob/lighting-apk-1.0.10-1/SHA256SUMS)

No phone was connected. The signed upgrade and playback jobs for Android 11 and 14 are on [the check branch](https://github.com/harshsinghalh/meetube/tree/check/meetune-joi-110). GitHub reported Actions disabled when dispatch was attempted. Installed-device playback, protected video surfaces, real catalog streams, glass refraction and sustained 120 Hz performance are unverified. The embedded build uses the public services described in the [My OTT guide](../../MY_OTT.md).

# Lighting 1.0.14 preview

The reported symptom is a song opening at 0:00 in MeeTune and Joi. This preview fixes one path that can leave the player idle and makes provider errors actionable. The cause on the reporting phone remains unconfirmed. AETHER and the video player have separate playback paths.

## Music recovery

* A selected song can join a speculative format lookup. When that lookup finishes without a result, the loader now asks once more for the same selection. Switching songs cancels the old subscriber. Late answers from a previous playback generation are ignored.
* The combined lookup has a 30-second deadline. After a second empty result or deadline, the player checks for a downloaded copy. If there is none, the error appears immediately, without the ordinary three additional repair attempts. A failed lookup on a validated network offers a manual retry. When offline, connection recovery stays armed. Other provider failures keep the existing recovery policy. An explicit denial does not use the empty-result retry.
* The music stage and the classic music controls now display the player's error over their artwork. **Retry song** and the mini-player route playback commands back through the presenter. A fresh playable result clears the message.
* This change cannot make a removed, restricted or unavailable track playable. It does not change authentication, region support or service permissions.

## Joi editor

Open an album or playlist in MeeTune and choose **Joi editor**. Hold the heading to compare against the saved appearance. Tap **Done** to keep edits or **Cancel** to discard the draft. Use **More → Automatic palette and motion** to refresh automatic colors and motion without removing custom colors or cropping. To release a single custom color, choose that role and tap **Automatic**. Older full snapshots keep their stored choices. New edits track the fields overridden in the collection so changes to inherited defaults can reach it.

See the [review of 32 visible controls and behaviors](JOI.md) for the evidence and remaining differences. These images are native Android component tests with fixture artwork. They illustrate the UI, not device performance.

| Previous Colors | Colors | Title | Fonts |
| --- | --- | --- | --- |
| ![Old color tools](colors-before.png) | ![Color picker and role indicators](editor2.png) | ![Title tools](editor1.png) | ![Font tools](editor3.png) |

## My OTT

Open **Settings → Customize My OTT**. The category rail scrolls on smaller screens. Search, edit the draft and choose **Save**. The **Player** page includes caption language, audio language, the pinned server and the persistent CC button. Pin a server from the player’s Sources menu. Preferences remain separate from MeeTube. The glass treatment uses translucent gradients, a border and a touch highlight. It does not sample or refract the underlying video.

| Previous Player | Player | Compact width |
| --- | --- | --- |
| ![Before](studio-before.png) | ![Player controls with test selections](studio-player.png) | ![Compact Player page](studio-compact.png) |

![Landscape side lighting settings](studio-lighting.png)

## Repeat the checks

Use a disposable Android emulator with no personal data or accounts for the playback fixture. The test APK and the target must share a signing certificate. Build the test APK with [build.sh](../../tools/joi-check/build.sh), sign it separately and install it with the target. The fixture adds a playlist and generated 392 Hz tone, writes screenshots and changes test preferences. It is excluded from the distributed APK.

```sh
app=io.github.harshsinghalh.meetube.lighting
for stage in failure play journey cached classic; do
  adb shell am instrument -w -r -e stage "$stage" "$app.joitest/check.JoiProbe"
done
```

* **failure** uses an invalid ID on an offline emulator. It looks for the error and taps Retry. It cannot prove a subsequent connection.
* **play** checks the clock on a local generated tone and operates the transport, lyrics, queue and mini-player.
* **journey** opens the editor, AETHER and My OTT and checks persistence.
* **cached** and **classic** insert a synthetic format answer in the test process. Success requires the player to consume its progressive media URL and report positive playback position. These cases bypass the provider and CDN.
* For device timing, select one connected Android phone with ANDROID_SERIAL and run [profile_lighting.sh](../../tools/profile_lighting.sh). Repeat the same interactions at each supported refresh setting, confirming active mode in the display dump. The report counts HWUI deadlines for three hypothetical budgets. Actual presentation requires device FrameTimeline data. Simulated 120 Hz input, screenshots and software emulation cannot establish 120 FPS.

## Build and component results

[Suite totals and individual suite names](test-suites.json) cover 2,309 host tests with no failures, errors or skipped tests. The 101 targeted music tests are included in the totals. Each suite is counted once.

| Gradle test scope | Passed |
| --- | ---: |
| Common playback and app logic | 379 |
| Mobile including MeeTune and Joi | 1,184 |
| SABR | 51 |
| My OTT release tests | 14 |
| AETHER modules | 681 |

The stress cases include 1,000 disposed lookups, 200 synthetic remote-ID selections, 1,000 tab changes, 500 button actions and 200 editor open/edit/cancel cycles. Several use simulated clocks, mock transports or stub providers. Repeated synthetic drawing with 120 Hz timestamps checks continuity and bounds. It cannot measure panel smoothness.

Both desktop Chromium runs passed the player movement and 500-seek test. One run removed the browser's native roundRect support to exercise the older Canvas fallback. These are separate from Android WebView testing. All eight repository synchronization scenarios passed.

The three signed Android 10+ previews use package `io.github.harshsinghalh.meetube.lighting` and version code 10014. Each was checked with apksigner and the corresponding ABI checks. The 3,216 common APK files, including nine DEX files, matched by SHA-256 across architectures. Native libraries and signature metadata differ by design. The preview does not include the large optional AutoMix analysis weights. The signing certificate SHA-256 digest is `32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055`.

No physical device or Cloudflare connector was available in this session. GitHub's workflow dispatch returned HTTP 422 with Actions disabled. The results above come from the cloud workspace. Access to the live music service was blocked.

## Installed Android test

Android 10 x86_64 accepted the first candidate over version 10013 and the revision over the first candidate via pm install -r. Pulling back the installed revision produced the SHA-256 checksum listed for x86_64 in [SHA256SUMS](SHA256SUMS). [Test outcomes and selected event timestamps](emulator.json) include the failed attempts. This is CPU emulation with SwiftShader and no KVM. Android's compiler hit its 570-second time limit during the revised install. Android returned Success and launched the app. Several system services timed out during boot. During a local playback run on the first candidate, Android's system process restarted and aborted instrumentation. No physical phone, Cloudflare run or live streaming success is inferred from these results.

### Failed song, same offline fixture

The previous version displayed Pause after the transport had failed. No **Retry song** button appeared in the 210-second observation window. The first candidate surfaced it after four timeout cycles. After the fix the play screen showed the notice on the first exhausted lookup, armed network recovery and logged an explicit user retry. The elapsed times from the test's first check for the button to detecting it were 124.7 seconds and 28.7 seconds respectively. Those times exclude launching the app and opening the player.

| 1.0.13 during the failure | 1.0.14 after the fix |
| --- | --- |
| ![Previous installed player during a failed request](android10-before.png) | ![Revised installed player with connection status and retry](android10-retry.png) |

These screenshots came from the emulator. The gradient cover and tone belong to the test playlist. No real song or account was used. The images show recovery UI, not the cause of any individual service outage.

### Controlled audio and interaction checks

All five final stages returned PASS on the installed x86_64 APK. The clock values below show **playback position** when a positive position was read. They do not measure startup time. Audio output was disabled on this emulator. These checks demonstrate decoder readiness and clock movement only.

* The two initial controlled-format runs failed. The test had seeded the format before the mobile cache was enabled. Logs showed an attempted network lookup. We moved the injection to immediately before pressing Play and required the lookup to return the same object. The app binary stayed unchanged.
* With that correction the real player consumed the fixture URL and Media3 logged progressive preparation, audio renderer readiness and Ready. Joi reached 1,186 ms and classic MeeTune reached 2,583 ms. The early Joi capture in this test was black, so there is no visual confirmation for that frame.
* In the separate MediaStore test, Joi reached 5,097 ms. The script clicked Pause and Play five times each, opened Now Playing, toggled lyrics five times, opened and closed the queue and returned to the mini-player. These are programmatic clicks. This test did not measure touch latency or verify each animation. The emulator sometimes captured the previous screen during transitions. The images are labeled by what they show.

| Classic with a controlled URL | Joi local audio | Queue | Mini-player |
| --- | --- | --- | --- |
| ![Classic at 0:02](android10-classic.png) | ![Now Playing at 1:48](android10-now-playing.png) | ![Queue at 2:02](android10-queue.png) | ![Local music screen](android10-mini.png) |

### Settings journey

The probe opened the editor from a playlist, cancelled it and found its entry again. It opened AETHER preferences directly in MeeTune. After choosing **Use AETHER**, the test verified that the welcome pane was in the focused MeeTune window and that a separate AETHER activity had not launched. Back restored the preferences. This did not exercise AETHER sign-in or streaming.

The test opened the My OTT customization activity directly. It located caption language, audio language, server and caption-button preferences. It changed **Always show caption button**, saved, reopened the activity and confirmed the changed state. Choosing a live server and checking language selection on a provider stream remain unverified.

| Playlist | Joi editor | AETHER in MeeTune |
| --- | --- | --- |
| ![Joi editor entry on the playlist](android10-album.png) | ![Editor with the playlist preview](android10-editor.png) | ![AETHER welcome pane](android10-aether.png) |

| My OTT settings | Saved caption switch |
| --- | --- |
| ![Appearance](android10-studio.png) | ![Player preferences after reopening](android10-player-preferences.png) |

### Distribution

[Download for ARM64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14-armeabi-v7a.apk) · [x86_64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14-x86_64.apk)

This is a manual preview for Android 10 or later. Keep the existing app data. Install over a compatible Lighting package with the same signature. The [download check](github-download-check.txt) records full HTTP downloads of each signed APK and the manifest, checked byte for byte against the local output. The source revision for the app is [e4254d8e](https://github.com/harshsinghalh/meetube/commit/e4254d8eed2bacccf28123c7aa1a46026e1058cc). Later changes here cover testing and documentation only.

## Frame timings

**The frame budget was missed in all 706 samples.** Android reported a single 60 Hz mode on this virtual display. These measurements include cold screens and interaction transitions on a software emulator. They measure time from intended vsync through HWUI completion. They cannot tell us the actual frame rate on a phone. The twelve My OTT frames in particular are too small a sample to characterize scrolling or video performance.

| Activity | Samples | Median ms | 95th percentile ms | Over 8.33 ms |
| --- | ---: | ---: | ---: | ---: |
| MeeTune | 576 | 438.093 | 985.694 | 576 |
| Music playback | 118 | 596.512 | 11,247.346 | 118 |
| My OTT settings | 12 | 1,628.318 | 8,186.387 | 12 |

The first capture sampled the main process. My OTT runs in a separate process ending in `:myott`. We repeated the settings journey and polled that process directly. The repeated run paused at the playlist and we cycled the emulator screen before opening the editor. Both journeys confirmed the caption preference persisted. The extra run included a timed-out frame query. A separate seven-second profiler invocation produced zero completed frames and was rejected. No missing intervals were filled in.

To check the table from the repository root, run the following command on the [retained samples](frame-samples.txt). The file contains just the window, flags, intended vsync and completion times for valid, deduplicated frames. [emulator.json](emulator.json) contains the breakdown by run.

```sh
python3 cinema/tools/frame_stats.py < cinema/docs/lighting-1.0.14/frame-samples.txt
```

For a new capture, select the intended device with ANDROID_SERIAL, open the screen and run `bash cinema/tools/profile_lighting.sh new-results 45 myott`. The last argument accepts `music`, `myott` or `both`. Run separate scrolling, tab switching, editing and playback trials. Verify the active display mode and check a FrameTimeline trace on a physical device before drawing any 120 Hz conclusion.

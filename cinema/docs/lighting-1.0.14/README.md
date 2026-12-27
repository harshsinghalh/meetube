# Lighting 1.0.14 preview

The reported symptom is a song opening at 0:00 in MeeTune and Joi. This preview fixes one path that can leave the player idle and makes provider errors actionable. The cause on the reporting phone remains unconfirmed. AETHER and the video player have separate playback paths.

## Music recovery

* A selected song can join a speculative format lookup. When that lookup finishes without a result, the loader now asks once more for the same selection. Switching songs cancels the old subscriber. Late answers from a previous playback generation are ignored.
* The combined lookup has a 30-second deadline. A second empty result or deadline goes to the existing downloaded-copy and connection recovery logic. That logic can take additional time before displaying an error. An explicit denial does not use the empty-result retry.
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

[Suite totals and individual suite names](test-suites.json) cover 2,308 host tests with no failures, errors or skipped tests. The 101 targeted music tests are included in the totals. Each suite is counted once.

| Gradle test scope | Passed |
| --- | ---: |
| Common playback and app logic | 378 |
| Mobile including MeeTune and Joi | 1,184 |
| SABR | 51 |
| My OTT release tests | 14 |
| AETHER modules | 681 |

The stress cases include 1,000 disposed lookups, 200 synthetic remote-ID selections, 1,000 tab changes, 500 button actions and 200 editor open/edit/cancel cycles. Several use simulated clocks, mock transports or stub providers. Repeated synthetic drawing with 120 Hz timestamps checks continuity and bounds. It cannot measure panel smoothness.

Both desktop Chromium runs passed the player movement and 500-seek test. One run removed the browser's native roundRect support to exercise the older Canvas fallback. These are separate from Android WebView testing. All eight repository synchronization scenarios passed.

The three signed Android 10+ previews use package `io.github.harshsinghalh.meetube.lighting` and version code 10014. Each was checked with apksigner and the corresponding ABI checks. The 3,216 common APK files, including nine DEX files, matched by SHA-256 across architectures. Native libraries and signature metadata differ by design. The preview does not include the large optional AutoMix analysis weights. The signing certificate SHA-256 digest is `32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055`.

No physical device or Cloudflare connector was available in this session. GitHub's workflow dispatch returned HTTP 422 with Actions disabled. The results above come from the cloud workspace. Access to the live music service was blocked.

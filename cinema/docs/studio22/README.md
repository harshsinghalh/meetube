# Lighting 1.0.22 · Editors, navigation and Joyride

[Download ARM64 for Android 10+](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.22-1/MeeTube-Lighting-1.0.22.apk) · [All architectures](https://github.com/harshsinghalh/meetube/releases/tag/lighting-preview-1.0.22-1) · [SHA-256](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.22-1/SHA256SUMS)

## MeeVision

Open **Settings → MeeVision**. Drag the divider to compare the original on the left with the grade on the right. Double-tap to zoom. **Looks**, **Match**, **Adjust**, **Library** and **Export** share one preview. The half-circle button beside **Done** opens appearance settings. Switching themes, typography or motion keeps the current draft. Choose **Use in all players** to apply the grade across Lighting.

<p>
  <img src="screens/vision-360-default.png" width="30%" alt="MeeVision profiles and the comparison control">
  <img src="screens/vision-360-adjust.png" width="30%" alt="Grade controls including strength and quality">
  <img src="screens/vision-appearance-Midnight.png" width="30%" alt="Editor appearance in Midnight">
</p>

[Sky theme](screens/vision-appearance-Sky.png) · [Landscape layout](screens/vision-720-profiles.png)

## MeeTune Home

The visible Joi dock handles navigation. Its selection stays synchronized with the current destination. A hidden navigation bar can no longer intercept touches over the dock. Leaving Search cancels pending keyboard work. The switch tip has its own space in the feed below the filters. The dark area behind each card title follows the measured caption height. A fade keeps scrolling labels clear of the dock, including the gaps between buttons.

<p>
  <img src="screens/meetune-home.png" width="320" alt="Home with the switch tip below the filters and a dark fade behind navigation">
  <img src="screens/meetune-dock.png" width="315" alt="Dock controls on different destinations">
</p>

## Customize My OTT

Open **Settings → Customize My OTT**. Use Search to find a setting across sections, or select Appearance, Effects, Posters, Player, Timeline or Lighting. Appearance changes are previewed locally. **Save** applies your changes. Closing without saving discards the draft. **Player** includes caption and audio preferences and the pinned server. Select a server during playback to pin it. The example with Hindi shows a draft selection.

<p>
  <img src="screens/studio-appearance.png" width="30%" alt="My OTT appearance settings and theme picker">
  <img src="screens/studio-player.png" width="30%" alt="My OTT playback preferences">
  <img src="screens/studio-sky.png" width="30%" alt="My OTT in Sky">
</p>

[Compact player settings](screens/studio-compact.png) · [Landscape lighting](screens/studio-lighting.png)

## Joyride

Open **Settings → Hable → Joyride · Skydive** on an ARM phone running Android 13 or later. A live session requires service access. Review the [permissions and stop controls](../../joyride/README.md) before sharing.

<img src="screens/joyride-sharing-360.png" width="280" alt="Joyride Start and screen sharing reminder">

**Don’t show this tip again** hides the app reminder. **⋯ → Show screen sharing tip** brings it back. Android controls the actual consent dialog. The app cannot add a checkbox to it or remember a grant for another session.

In the reported failure, screen sharing was granted and signaling returned HTTP 201. The data channel opened 3,043 ms after Start. The attempt ended at 3,140 ms without a matching session confirmation. The old diagnostic grouped several conditions together. The 97 ms gap alone cannot identify the cause or establish an account restriction.

The updated client accepts bounded UTF-8 JSON over either data-channel format. It ignores early telemetry and gives a temporarily disconnected link up to two seconds within the original startup deadline. A terminal failure blocks activation. A matching session ID is still required. **Session details** differentiates channel closure, malformed packets, a mismatched reply and explicit service errors. It records counts and timing without the contents of messages. If the issue persists, share only those details after reviewing them. Never send a sign-in link, code, token or screen recording of credentials.

## How to read the evidence

The page images above are host renders of Android views and Compose screens. The tests use synthetic content and simulated account states. They do not show a live service, remote account or physical phone. The software renderer cannot reproduce every hardware glass effect.

### Protocol and integration

* [129 Node checks](results/node.txt) passed. The 12,000 synthetic orientation and input cycles measured 0.233 ms median and 4.77 ms p95 per cycle, with a 261.48 ms worst case. The host benchmark excludes network, screen capture and device interaction.
* [Five local WebRTC connections](results/transport.txt) delivered 505 messages over loopback. Each included 100 telemetry frames and a final reply. The JVM ran the release packet decoder. Desktop QuickJS and Node replayed the JSON through the app protocol. Valid text and binary cases activated once each. A denial, a mismatched session ID and invalid UTF-8 produced zero activations. No test sent a device command.
* [Host integration checks](results/integration.txt) include update conflict handling and the Android service and backup declarations. See the [verification instructions](../../tools/joyride-check/README.md) for prerequisites and boundaries.

No private account was used. The loopback test cannot establish Skydive eligibility, Android WebRTC behavior, real capture, remote control or the cause of a provider-side closure. Live authentication and on-device screen sharing remain open verification items.

### Drawing under load

The 120 Hz target allows 8.33 ms per frame. These measurements use Android API 34 host tests with native software drawing on a shared four-CPU Linux machine. The 405 × 876 page tests include input dispatch, layout and drawing. The smaller rail and timeline test uses simulated input and measures just an isolated drawing loop. CPU load varied during the builds. These runs cannot establish a phone's display rate.

| Exercise and data | Samples | Median | p95 | Over 8.33 ms |
| --- | ---: | ---: | ---: | ---: |
| [MeeVision divider drags](results/vision-drag.csv) | 3,600 | 23.39 ms | 75.61 ms | 3,560 |
| [Joi editor tool changes](results/joi-pages.csv) | 120 | 73.01 ms | 156.64 ms | 120 |
| [Hable scene switches](results/hable-choice.csv) | 240 | 70.79 ms | 179.42 ms | 240 |
| [Isolated Joi rail and Sakuga timeline](results/joi-canvas.csv) | 14,400 | 0.30 ms | 6.93 ms | 592 |

The full-page workloads missed the target. During development the [earlier Joi tool run](results/before-pages.csv) measured 331.19 ms median. The current code reuses the scaled album preview on small software surfaces. A separate experiment caching the stationary panels around MeeVision's divider increased median time under load, so it was removed. Android hardware rendering still needs a device trace.

### Android host results

[Results by suite](results/android-tests.csv) combine the complete runs and focused reruns, counting each test once. The suites cover MeeTune, MeeVision and Hable in the mobile debug build, and Joyride and My OTT in their release configurations.

A karaoke timing assertion at the five-second worker deadline failed under concurrent build load. One of the first ten separate replays also timed out. The same test later passed [ten consecutive isolated runs](results/karaoke-isolated.txt) with its original deadline and passed in the full karaoke suite. The earlier timeouts remain a risk on a heavily loaded system. The MeeVision appearance test now checks the switch's resulting state directly. The final UI checks include the clearance between the visible controls and the action bar.

The combined result was 189 mobile, 85 Joyride and 16 My OTT tests passing. A focused rerun after the final Home fade passed all seven selected tests, including the dock visibility and mini-player checks.

### Signed packages

The [package checks](results/apk-validation.txt) cover version code 10022, the Lighting package and certificate, v3 signatures, ZIP alignment, DEX and assets, manifest gates, backup exclusions and native library payloads. All three variants have 3,260 identical common entries. The ARM64 package passed the 16 KiB native alignment check. The other two packages were checked for 4 KiB pages. The two optional AETHER model downloads remain outside the phone APKs.

The editor and Home captures were produced with Android host tests. The launch check below uses the signed ARM64 APK in [TinyDroid](https://github.com/zhinea/tinydroid) on an offline, CPU-only QEMU guest. Its 120 FPS configuration sets a target. It cannot verify physical refresh rate, an Android package upgrade, online playback, account eligibility or interaction with the real system permission dialog.

The signed APK drew the setup screen. Android reported 51 skipped frames. TinyDroid marked 73 of 75 startup pictures late and three of four during an idle sample. This run did not meet the target. The offline guest also reported network failures for media requests. No online session was attempted.

<img src="screens/launch.png" width="280" alt="Initial setup rendered from the signed ARM64 APK in TinyDroid">

[Launch measurements](results/launch.txt) · [Public download checks](results/downloads.txt)

The direct links for all three APKs, the checksum file and the [alternate ARM64 link](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.22-1/MeeTube-Lighting-1.0.22.apk) returned HTTP 200. The downloaded files matched the originals byte for byte.

# MeeTube Cinema & MeeTube Windows

> **NEW — MeeTube Windows Desktop (`.exe`):** Native **Tauri v2 + Rust + React + SQLite** port with full MeeTube + MeeTune parity, Liquid Glass UI, SponsorBlock, RYD, DeArrow, synced lyrics, 7-band EQ, spatial audio, and 4K FFmpeg downloads.
> **[Download Windows Release (`v1.0.0`)](https://github.com/harshsinghalh/meetube/releases/tag/v1.0.0)** · [Windows Docs](meetube-windows/README.md) · [Migration Audit](MIGRATION_AUDIT.md) · [Stress-Test Report](verification-artifacts/STRESS_TEST_REPORT.md) · [Screenshots & Demo](verification-artifacts/)
>
> ![MeeTube Windows Home (1920x1080)](verification-artifacts/screenshots/01-home-desktop-1920x1080.png)

---

## MeeTube Cinema (Android)

A sunset can light one side of the player orange and leave the other blue. MeeTube Cinema fills the black bars with two crisp RGB strips. Each strip picks up colours from the nearest edge of the video. The light is strongest there and fades towards the edge of the screen. The picture stays the same size.

[Download the Android APK](https://github.com/harshsinghalh/meetube/releases) · [Watch the app recording](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.3/watch.mp4) · [Original demo](cinema/docs/demo.mp4) · [Test results](cinema/TESTING.md)

![The watch page playing Afterglow with independent light on each side](cinema/docs/watch-page.png)

<!-- cinema-release -->
**[Cinema 1.0.3](https://github.com/harshsinghalh/meetube/releases/tag/cinema-v1.0.3)** · The watch page now reads video colours directly from the player, independently of Ambient mode.
<!-- /cinema-release -->

The screenshot and recording show the regular watch page playing the offline clip on an Android 11 emulator. [Compare the missing lights in 1.0.2](cinema/docs/watch-before.png) or [see the colours switch sides during fallback](cinema/docs/watch-fallback.png). The videos contain a brief flash.

## Try it on your phone

Install the Cinema APK on an ARM phone or tablet running Android 7 or newer. You can keep [the original MeeTube](https://github.com/yashoncode/meetube) installed. Cinema has its own sign-in and settings.

Open **Settings → Cinema → Play lighting test**. Watch the sky change from pink to blue at the left edge, then follow the reflection on the right. New installs start at 100% intensity. An upgrade keeps the intensity you chose. The [offline clip](cinema/src/main/res/raw/tide.mp4) includes a **brief flash at 9.3 seconds**.

| To change | In Settings → Cinema |
| --- | --- |
| How far the light reaches | **Light falloff** starts at **Natural**. Try **Gentle** for a wider wash or **Steep** for a narrow band close to the video. |
| The even lighting from 1.0.1 | Set **Light falloff** to **Uniform**. |
| Stronger colour | Set **Intensity** to **100%** and **Saturation** to **Vivid** or **Rich**. Leave **Adaptive brightness** on to tame white scenes. |
| Separate bands of colour | Turn on **Gradient** and **LED segments** for 32 distinct bands on each side. |
| Light on just one side | Turn off **Left edge** or **Right edge**. |
| A single colour per side | Turn off **Gradient**. Each side still follows its own edge of the picture. |
| Slower transitions | Set **Transition** to **Slow** and reduce **Intensity**. |
| Player controls | Choose **Liquid Glass**, **Colour Glass** or **Original**. |
| Comic lettering and particles | Switch them on separately. **Animate controls** also respects Android’s reduced motion setting. |
| All Cinema effects | Turn on **Use original player**. Your individual choices stay saved. |

![Colour Glass during video playback on the Android 15 emulator](cinema/docs/android-15.png)

The Android 15 screenshot shows the two sides after the colours switch places. Compare [the colours before the switch on Android 11](cinema/docs/android-11.png).

See the same frame with [a continuous gradient](cinema/docs/colour.png), [LED segments](cinema/docs/segments.png) or [one solid colour per side](cinema/docs/solid.png). These images and the [Liquid Glass preview](cinema/docs/liquid.png) use Android’s graphics library to render the test player. The demo changes control styles halfway through.

In the test player, the arrows skip two seconds. On the watch page they still play the previous or next video.

### Where the light appears

Play a video in landscape. If zoom fills the screen, pinch in to fit the picture. A video that already matches the screen width leaves no side margins to light.

If the sides stay dark, open **MeeTube Cinema** and check **Settings → Cinema**. Turn on **Match video colours**, **Left edge** and **Right edge**, and leave **Use original player** off. Reopen the video. The strips work independently of **Playback → Ambient mode**, which controls the background below the video. Protected video can prevent Android from sharing the colours.

Cinema reads a small copy of the video locally. It samples 32 zones on each side and draws transitions at the screen’s pace. The fade changes the strength of each colour with distance. There is no blur filter. Battery saver and heat slow the sampling. Wide-gamut devices can use a higher precision buffer. Actual output depends on the video, Android and the display. See [how the renderer works](cinema/TESTING.md#the-colour-path).

## Updates

Cinema checks [this fork’s stable releases](https://github.com/harshsinghalh/meetube/releases) for updates. Prereleases require a manual download. Until there’s a stable release, the in-app check may report that the feed is unavailable. Android identifies it as `io.github.harshsinghalh.meetube`. Installing the upstream app leaves Cinema in place. If an update fails verification, keep your installation and check the [signing certificate](cinema/signer.sha256) before trying again.

Upstream changes go through a test branch and review before release. [Maintainer instructions](cinema/MAINTAINING.md) cover syncing, release signing and recovery.

## Build from source

Use JDK 21, Android SDK Platform 37.0 and Build Tools 36.0.0.

```bash
git clone --recurse-submodules https://github.com/harshsinghalh/meetube.git
cd meetube
./gradlew :mobile:assembleStmobileDebug
```

The universal test APK is in `mobile/build/outputs/renamed_apks/stmobileDebug/`. Add `-PemulatorAbi` for an x86_64 emulator. Debug builds have their own app ID on a clean checkout.

## Credits and licence

Cinema builds on [MeeTube](https://github.com/yashoncode/meetube) by yashoncode, [SmartTube](https://github.com/yuliskov/SmartTube) and [NewTube](https://github.com/aleixrodriala/newtube). The animation engine and motion presets come from [Sakuga UI](https://github.com/LeeHongji/sakuga-ui) under the [MIT licence](cinema/src/main/assets/sakuga/LICENSE.txt). Headphone profiles come from [AutoEq](https://github.com/jaakkopasanen/AutoEq).

[GPLv3](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md) · [Upstream features](FEATURES.md) · [Privacy](PRIVACY.md)

This independent fork has no affiliation with YouTube or Google.

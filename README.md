# MeeTube Cinema & MeeTube Windows

> **NEW — MeeTube Windows Desktop (`.exe`):** Native **Tauri v2 + Rust + React + SQLite** port with full MeeTube + MeeTune parity, Liquid Glass UI, SponsorBlock, RYD, DeArrow, synced lyrics, 7-band EQ, spatial audio, and 4K FFmpeg downloads.
> **[Download Windows Release (`v1.0.0`)](https://github.com/harshsinghalh/meetube/releases/tag/v1.0.0)** · [Windows Docs](meetube-windows/README.md) · [Migration Audit](MIGRATION_AUDIT.md) · [Stress-Test Report](verification-artifacts/STRESS_TEST_REPORT.md) · [Screenshots & Demo](verification-artifacts/)
>
> ![MeeTube Windows Home (1920x1080)](verification-artifacts/screenshots/01-home-desktop-1920x1080.png)

---

### Lighting 1.0.25 · MeeTune performance preview

[Download ARM64 for Android 10+](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.25-1/MeeTube-Lighting-1.0.25.apk) · [Other builds and checksums](https://github.com/harshsinghalh/meetube/releases/tag/lighting-1.0.25-1) · [Test results and limitations](cinema/docs/tune25)

Home can open before optional recommendations finish. Large libraries, downloads and Joi settings update fewer views at once. The music player also moves video ambience off the UI thread and reuses lyrics highlights.

### Lighting 1.0.24 · Joi editor, Lyrics studio and My OTT playback

[Download ARM64 for Android 10+](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.24-1/MeeTube-Lighting-1.0.24.apk) · [Other builds and checksums](https://github.com/harshsinghalh/meetube/releases/tag/lighting-1.0.24-1) · [Controls, tests and limits](cinema/docs/studio24/README.md)

Use **Settings → Lyrics studio** to choose a renderer or link with AETHER. My OTT now checks audio tracks on details pages. Joyride adds typed tasks, local Habble, field diagnostics and a basic Android request option. Live service acceptance and physical display performance remain unverified.

### Lighting 1.0.23 · MeeTube 3.9.5 Epic preview

[Download for Android 10+ ARM64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.23-1/MeeTube-Lighting-1.0.23.apk) · [More devices and checksums](https://github.com/harshsinghalh/meetube/releases/tag/lighting-1.0.23-1) · [Integration and test results](cinema/docs/update23/README.md) · [How updates work](cinema/lighting/UPDATES.md)

Open **Settings → Lighting updates** to check for a signed build or change the preview preference. This version integrates the original profiles, video colors, speed and caption options and MeeTune playback updates.

### Lighting 1.0.22 · Editor and playback settings preview

[Download for Android 10+ ARM64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.22-1/MeeTube-Lighting-1.0.22.apk) · [Other APKs and checksums](https://github.com/harshsinghalh/meetube/releases/tag/lighting-preview-1.0.22-1) · [Screens and verification](cinema/docs/studio22/README.md)

MeeVision and My OTT now share Hable’s visual style with separate appearance controls. MeeTune Home routes taps through the visible Joi dock. Joyride can recover from a brief network interruption during setup. The optional screen sharing tip can be hidden. Android still asks for consent each session. Live Skydive access on an eligible ARM Android 13+ phone is unverified.

### Lighting 1.0.21 · Offline speech and Joyride diagnostics preview

[Android 10+ ARM64 preview](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.21-1/MeeTube-Lighting-1.0.21.apk) · [Other architectures and checksums](https://github.com/harshsinghalh/meetube/releases/tag/lighting-preview-1.0.21-1) · [Evidence and known issues](cinema/docs/hable/tinyasr/README.md)

If **Start** fails, open **Joyride → Session details** to review the local diagnostic. A live Skydive connection is unverified. **Settings → Hable → Offline speech · TinyASR** offers optional English and Hindi downloads. Hinglish is experimental and unreliable. Review each draft before sending. Android speech remains the default.

### Lighting 1.0.20 · Hable and Joyride preview

[Download for most Android 10+ phones (ARM64)](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.20-1/MeeTube-Lighting-1.0.20.apk) · [Other APKs and checksums](https://github.com/harshsinghalh/meetube/releases/tag/lighting-preview-1.0.20-1) · [Screenshots and measured performance](cinema/docs/hable/universe/README.md) · [Joyride setup](cinema/joyride/README.md)

Double-tap with two fingers and tap the orb to type. Open **Settings → Hable → Universe** for the four interactive scenes. The optional Joyride client requires an ARM phone running Android 13 or later and an eligible Skydive account. Review its screen, audio and device control permissions before starting. Physical 120 Hz playback and live Skydive sessions remain unverified.

### Lighting 1.0.16 · MeeVision and Hable preview

[Download for most Android 10+ phones (ARM64)](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.16-1/MeeTube-Lighting-1.0.16.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.16-1/MeeTube-Lighting-1.0.16-armeabi-v7a.apk) · [x86_64](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.16-1/MeeTube-Lighting-1.0.16-x86_64.apk) · [Guide and test results](cinema/docs/lighting-1.0.16/README.md)

**Double-tap with two fingers** to open Hable. Hold the active orb for settings. Voice and wake detection start off. For custom colors, open **Settings → MeeVision → Library**, pick a display-ready SDR .cube and choose **Use in all players**. The selected look is shared by supported MeeTube, MeeTune and My OTT video surfaces. [Coverage and limitations](cinema/docs/lighting-1.0.16/ENGINE.md) include DRM, HDR, casting and AETHER. This preview requires manual installation and real-device validation.

### Lighting 1.0.15 · Hable preview

[Download for most phones (ARM64)](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.15-1/MeeTube-Lighting-1.0.15.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.15-1/MeeTube-Lighting-1.0.15-armeabi-v7a.apk) · [Screenshots and test results](cinema/docs/lighting-1.0.15/README.md) · [Checksums](cinema/docs/lighting-1.0.15/SHA256SUMS)

Tap the small orb in Lighting to type a command. Try **Open Joi editor** on a MeeTune playlist, **Pause** during playback or **Show servers** in My OTT. Hold the orb to change its size, position, colors and motion. You can also go to **MeeTube → Settings → Hable**.

This manual Android 10+ preview keeps voice off until you enable it. The optional wake word needs three examples and works only in the foreground. It can miss speech in noise and respond to other words. Hands-free commands need a supported on-device recognizer on Android 12 or newer. Phone performance and live streaming still need verification.

### Lighting 1.0.14 Android preview

[Download for most phones (ARM64)](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14-armeabi-v7a.apk) · [Screenshots, limits and test results](cinema/docs/lighting-1.0.14/README.md) · [Checksums](cinema/docs/lighting-1.0.14/SHA256SUMS)

This manual preview requires Android 10 or later. It adds **Retry song** to the music player and recovers a cancelled song lookup. The installed emulator tests used generated audio. Live provider playback and 120 Hz performance still need verification.

* Open an album or playlist in MeeTune and choose **Joi editor**. Use **More → Automatic palette and motion** to keep custom colors while updating automatic roles.
* Open **Settings → Customize My OTT → Player** to set languages and keep a caption button on screen. To pin a server, open **Sources** while watching.
* [AETHER](cinema/aether/README.md) opens inside MeeTune from **Settings → AETHER**. The optional AutoMix models download separately.

### Lighting 1.0.13 Android preview

[Download ARM64 for Android 10+](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.13-2/MeeTube-Lighting-1.0.13.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.13-2/MeeTube-Lighting-1.0.13-armeabi-v7a.apk) · [Controls, screenshots and verification](cinema/docs/lighting-1.0.13/README.md) · [Build instructions](cinema/aether/README.md)

**MeeTune → Settings** now has direct entries for **Joi editor** and **AETHER**. **Customize My OTT → Player** manages audio, caption and server pins, and **Always show caption button**. The sections below cover earlier releases.

### MeeTube Lighting 1.0.12 for Android 10 and up

[Download the signed 64-bit ARM APK](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.12-1/MeeTube-Lighting-1.0.12.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.12-1/MeeTube-Lighting-1.0.12-armeabi-v7a.apk) · [Previews, verification and offline installers](cinema/docs/lighting-1.0.12/README.md)

Open **••• → Joi editor** in a MeeTune album or playlist. Go to **MeeTune → Settings → AETHER** to use the included music player. In MeeTube settings, choose **Customize My OTT** or **Lighting updates**. The phone build offers a separate download for two optional Automix models.

### MeeTube Lighting 1.0.11 with My OTT and Joi for MeeTune

[Android component previews and test results](cinema/docs/lighting-1.0.11/README.md)

[Download the signed Android APK](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.11-1/MeeTube-Lighting-1.0.11.apk) · [Player settings and verification](cinema/JOI.md) · [SHA-256](https://github.com/harshsinghalh/meetube/blob/lighting-apk-1.0.11-1/SHA256SUMS)

Open **MeeTube Lighting**, tap the MeeTube logo and play any MeeTune song in portrait. Tap the bottom song title for full controls and lyrics. Use **MeeTune → Settings → Customizations → Joi** for the five presets, animated strip and glass navigation. If you previously switched Joi off, choose **Player appearance → Open songs in → Joi artwork** in the player's menu. Lighting installs separately from Cinema and keeps the continuous side lights.

On Android 8 or newer, tap **My OTT** for the built-in public Euthopiar player. Open **Settings → Customize My OTT** inside Euthopiar for themes, posters, Sakura, lighting, glass controls, captions and the Sakuga timeline. The expanded player row has the same shortcut. Hold **My OTT** in MeeTube for local videos and update checks. In the streaming app, use **Settings → Playback → Default subtitle language** to change the English preference. [See setup, playback and independent updates](cinema/MY_OTT.md). Hold **Home** inside MeeTune to choose Home, Library or Search. Use the player menu to check frame timing on your phone.

In MeeTune, choose **Joi → Strip effects → Cinematic** and **Cinematic source → Playing video, then cover** to follow the picture. A selected strip photo or clip overrides automatic detection. See [Joi](cinema/JOI.md) for framing and privacy details.

The main APK supports 64-bit and 32-bit ARM phones. [Intel x86-64 build for emulators](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.11-1/MeeTube-Lighting-1.0.11-x86_64.apk)

## MeeTube Cinema (Android)

Cinema fills the space beside a landscape video with colours from the picture. The left and right sides change independently. Light starts at the video edge and fades towards the outside of the screen.

[Download the Android APK](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.4/MeeTube-Cinema-1.0.4.apk) · [Watch the app recording](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.4/watch.mp4) · [Compare 1.0.3 and 1.0.4](https://github.com/harshsinghalh/meetube/releases/download/cinema-v1.0.4/comparison.mp4) · [Test results](cinema/TESTING.md)

![The Android 11 watch page with a continuous pink strip on the left and cyan on the right](cinema/docs/watch-page.png)

<!-- cinema-release -->
**[Cinema 1.0.4](https://github.com/harshsinghalh/meetube/releases/tag/cinema-v1.0.4)** · Both sides now blend continuously from top to bottom, with the same fade away from the picture.
<!-- /cinema-release -->

### Standalone MeeTube Lighting 1.0.5

[Download MeeTube Lighting 1.0.5 for Android](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.5-1/MeeTube-Lighting-1.0.5.apk) · [Lighting test results](cinema/TESTING.md#standalone-lighting-105)

This build updates **MeeTube Lighting** in place and installs separately from Cinema. It ignores both generations of the LED switch. Leave **Settings → Cinema → Gradient** on for continuous colours, or switch it off for a single hue on each side. Other lighting preferences carry over.

## Try it on your phone

Install the Cinema APK on an ARM phone or tablet running Android 7 or newer. You can keep [the original MeeTube](https://github.com/yashoncode/meetube) installed. Cinema has its own sign-in and settings.

Open **Settings → Cinema → Play lighting test**. Watch the sky change from pink to blue at the left edge, then follow the reflection on the right. New installs start at 100% intensity. An upgrade keeps the intensity you chose. The [offline clip](cinema/src/main/res/raw/tide.mp4) includes a **brief flash at 9.3 seconds**.

| To change | In Settings → Cinema |
| --- | --- |
| How far the light reaches | **Light falloff** starts at **Natural**. Try **Gentle** for a wider wash or **Steep** for a narrow band close to the video. |
| The even lighting from 1.0.1 | Set **Light falloff** to **Uniform**. |
| Stronger colour | Set **Intensity** to **100%** and **Saturation** to **Vivid** or **Rich**. Leave **Adaptive brightness** on to tame white scenes. |
| Light on just one side | Turn off **Left edge** or **Right edge**. |
| A single colour per side | Turn off **Gradient**. Each side still follows its own edge of the picture. |
| Slower transitions | Set **Transition** to **Slow** and reduce **Intensity**. |
| Player controls | Choose **Liquid Glass**, **Colour Glass** or **Original**. |
| Comic lettering and particles | Switch them on separately. **Animate controls** also respects Android’s reduced motion setting. |
| All Cinema effects | Turn on **Use original player**. Your individual choices stay saved. |

The recordings at the top of this page are historical Cinema builds. To check the installed version, play the offline clip and then check a landscape video on the watch page.

In the test player, the arrows skip two seconds. On the watch page they still play the previous or next video.

### Where the light appears

Play a video in landscape. If zoom fills the screen, pinch in to fit the picture. A video that already matches the screen width leaves no side margins to light.

If the sides stay dark, open **MeeTube Cinema** and check **Settings → Cinema**. Turn on **Match video colours**, **Left edge** and **Right edge**, and leave **Use original player** off. Reopen the video. The strips work independently of **Playback → Ambient mode**, which controls the background below the video. Protected video can prevent Android from sharing the colours.

Cinema reads a small copy of the video locally. It samples 32 zones on each side and draws transitions at the screen’s pace. The light fades with distance and can spread vertically across neighbouring colours. The picture itself stays sharp. Battery saver and heat slow the sampling. Wide-gamut devices can use a higher precision buffer. Actual output depends on the video, Android and the display. See [how the renderer works](cinema/TESTING.md#the-colour-path).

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

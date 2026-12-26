# MeeTube Lighting 1.0.11

[Download for Android phones](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.11-1/MeeTube-Lighting-1.0.11.apk) · [Phone mirror](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.11-1/MeeTube-Lighting-1.0.11.apk) · [Intel emulator APK](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.11-1/MeeTube-Lighting-1.0.11-x86_64.apk) · [SHA-256](https://github.com/harshsinghalh/meetube/blob/lighting-apk-1.0.11-1/SHA256SUMS)

Android 8 or later. Install over an earlier Lighting build to keep its data. The APK has a separate package from Cinema.

## Inside My OTT

Open **My OTT → Settings → Customize My OTT**. Choose **Effects → Home animation → Sakura**, then decide where to show it. The illustration below shows the mint accent selected in a test. The default is coral.

<img src="studio.png" width="350" alt="My OTT Effects with Sakura on Home, a density selector and independent switches">

From the player, expand the row using the arrow. Tap **Customize My OTT** to choose which actions belong on the main row. Actual actions depend on the stream and device.

![Player controls collapsed](ott-controls.png)

![Expanded controls and a glowing playhead during scrubbing](ott-scrub.png)

[Watch the controls test](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-1.0.11-1/cinema/docs/lighting-1.0.11/controls.mp4) · [My OTT settings guide](../../MY_OTT.md)

## Inside MeeTune

In the portrait artwork player, enable **Animate artwork** and choose **Cinematic** under **Strip effects**. Leave **Cinematic source** on **Playing video, then cover**. A manually selected strip photo or clip takes priority.

![Eye crop using the strip renderer and a moving test illustration](strip.png)

[Watch the illustration test](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-1.0.11-1/cinema/docs/lighting-1.0.11/strip.mp4) · [Framing, backgrounds and sampling](../../JOI.md)

## What was verified

These are Android component captures from Robolectric with native graphics and a controlled clock. The dock uses the actual Compose controls and Java timeline renderer over a plain background. The 75-frame strip test feeds an original moving illustration to the cutout and drawing code. Both clips are silent 25 fps exports. They do not measure hardware frame rate, GPU glass or live video tracking.

| Check | Result |
| --- | --- |
| Mobile tests | 1,127 passed, including 30 Joi cases. The video layout test switches between artwork and controls 40 times each on Android 11 and 14 runtimes. |
| Public Euthopiar integration | 7 passed. Includes guest setup, database, caption selection, drag reversal, disabled tap-to-seek, moving a control, cancellation, failed write and retry. |
| Upstream merge scenarios | 7 passed, including protected files, embedded app, Joi and conflict handling. |
| Model | Separate CPU check of the bundled ML Kit model using a portrait, a plain frame and 50 repeated portrait inferences. The Android capture path remains unverified on hardware. |
| APK checks | Both signed builds passed archive, alignment, signing identity, version, manifest, database, native library, local model and packaged class checks. Both public phone links returned the signed file byte for byte. |

The signed install and upgrade job is on [the test branch](https://github.com/harshsinghalh/meetube/tree/check/meetune-joi-111). GitHub returned HTTP 422 reporting Actions disabled. No phone was attached and this workspace lacked KVM. Installed playback, thermal behavior, high refresh, live stream services and physical-device behavior remain unverified. The public Euthopiar source lacks the private service credentials.

Phone APK SHA-256

```text
b9e479415cdbd7645011e69868e51e00fea0ddd6da93f35fcbd59755b1404f42
```

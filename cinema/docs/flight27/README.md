# Lighting 1.0.27 · playback and audio review

This is an ARM64 review build for Android 10 or later. [Package checks](upgrade.txt) confirm the same app ID, signing certificate, minimum SDK and ABI as 1.0.26, with the version code increasing from 10026 to 10027. An in-place upgrade on a phone remains untested. There is no database migration, automatic server selection, new launcher entry, or change to the release feed.

## What to try

* In **MeeTune**, play a song, change songs quickly, pause halfway through a fade and resume. Open the queue, switch between artwork and lyrics, then seek back during an automatic transition. A new selection should always win. A missing playable source should offer recovery or use an available local copy. A scheduled premiere can still wait for its start.
* Tap the **orb** in a player to start Joyride on supported Android 13+ ARM devices. Finish setup, choose the account and review Android's sharing request. Hold the orb for local Hable. Stop sharing through the system notification or the session controls. Android requires fresh consent for each new capture.
* Use [**MeeSave → Cobalt instance → Configure**](meesave.png) with your own approved HTTPS server. A UUID, an `Api-Key` authorization value, or a compatible Bearer value is accepted. The address starts empty. The health check reads public capabilities. An authorized Save tests actual access. Keeping a saved key applies only to the same normalized endpoint and profile. Uncheck the box to discard a blank entry, or change servers to clear the old key.
* Look for the **StemFusion** mixer on the video player, MeeTune's Now Playing screen, either Joi layout, and the My OTT player. Use **Player buttons** in MeeTube, the player buttons in MeeTune customization, or **Player** in My OTT customization to toggle the individual shortcuts. Sliders apply independently. **Reset mix** restores unity.
* Live estimates use a center channel, transient detector, low-pass filter and stereo remainder on decoded stereo 16-bit PCM. They do not require a microphone. Mono, surround, float and passthrough bypass the live effect. An active MeeTune bit-perfect DAC request also bypasses this processor.
* On a compatible MeeTune device, **Vocal separation** uses the existing optional karaoke model. It needs an explicitly approved model download. Move the balance slider from backing through original to vocals. The separated signal is ramped and derived from time-aligned PCM. When the model falls behind, original audio can return. A stall at startup with queued audio disables the affected generation after eight seconds and drains accepted samples.
* **Open a stem mix** opens the [private four-track player](../../stemfusion/README.md). It reads locally prepared files through the system picker, checks lengths, track order and CRCs, and unlinks temporary audio. Four-channel gain changes happen on the device. Meta Stem Fission inference runs in the companion Python tool on an authorized local WAV. Its large model checkpoints are not distributed inside the APK.

## Why the changes matter

The old player could schedule a delayed stop while loading the next song. The pending stop could then clear the new item. A generation guard now rejects obsolete source work, and the pending switch waits for the fade. A stale crossfade can no longer force track completion after a manual song change, pause or backwards seek. Engine restart resets stale audio gain. Control refreshes coalesce per frame and queue polling is bounded. These changes address specific reproducible faults. Network errors, unavailable streams and audio device routing can cause similar symptoms.

Joyride runs in its own Android process under the app's existing UID. The host checks profile eligibility through a private receiver. The sharing activity obscures sensitive UI in Recents and discards stale permission results. If the service rejects a recognized optional session field, open **Session details → Review basic voice sharing** after cleanup. This sends a fresh, one-use request without those optional fields. The tip dismissal hides the reminder only. Android still prompts before capture. Platform and account denials are preserved. No user access tokens, cookies or screen grants are transferred from another application.

HTTP 201 and a connected WebRTC data channel confirm signaling progress. They do not prove Skydive accepted the session. A first-message schema failure needs a recognized validation field to diagnose. The [upstream prototype](https://github.com/fundotinc/joyride/blob/v0.1.30/kernel/service/src/inc/fun/joyride/skydive/SkydiveSignaling.java#L20-L26) flags pending Android support and identifies as macOS for evaluation. Lighting reports Android. A genuine platform rejection requires service support. See the [session guide](../../joyride/README.md).

[Cobalt upstream](https://github.com/imputnet/cobalt/tree/main/api#readme) offers no public, pre-hosted application API or universal developer key. The isolated test fixture creates a temporary key. It cannot authorize an unrelated phone or server. Use the [deployment guide](../../aurora/COBALT_DEPLOYMENT.md) for instance administration.

## Rollback and privacy

Reset each mix or hide its shortcut, turn off vocal separation and remove the optional pack in MeeTune, disconnect the Cobalt instance, and stop Joyride. Android settings control app permissions and accessibility access. A previous build cannot usually be installed over a higher version code. For a software rollback, rebuild the prior reviewed source with a higher version code and the same signing identity. Preserve installation data.

Use authorized audio only. The Meta and PupuM2D MIT notices are included in the [companion directory](../../stemfusion). The optional model has separate distribution terms. Device listening, live account acceptance and physical-device frame timing are release gates.

## Verification scope

The signed ARM64 [installer checksum](SHA256SUMS) corresponds to application ID `io.github.harshsinghalh.meetube.lighting`, version code 10027. The app was assembled using the existing Lighting signing identity and the single-ABI packing workflow. The Lighting release build, release lint, v3 signing and 16 KiB ZIP alignment checks passed. The [packaging log](package.txt) contains the application and certificate fingerprints. The [runtime inventory](../../aurora/evidence/android.cdx.json) matched the checked-in inventory byte for byte. Packaging checks compared 17 native libraries and 3,277 non-native payloads against the unsigned build and verified the packaged Joyride components, backup exclusions, ABI and runtime. As in 1.0.26, two large AETHER analysis weights load on demand.

The [welcome screen](launch.png) is from the signed installer in TinyDroid under QEMU, CPU rendering at 360 × 720 with networking disabled and a 120 Hz target. [Startup data](startup.txt) shows **86 late pictures out of 102**. The stationary five-second sample recorded 3 pictures. This failed the timing target. It cannot establish a phone frame rate or prove playback.

| Check | Evidence and limits |
| --- | --- |
| [Gradle test inventory](gradle-tests.json) | 214 cases reported with zero failures, errors or skips across the selected host suites. Mobile debug reported 107, common debug 7, Joyride release 95 and My OTT release 5. The count includes an optional film exporter that returns without recording when JOI_FILM is unset. |
| Tap feedback | A test that alternates 500 play and pause actions initially failed because the next action still had the previous label. The control now updates its icon and accessible action synchronously and schedules the rest of the refresh once per frame. The 500 actions and the separate portrait lyrics regression passed on rerun. These are simulated taps, with no timing assertion. |
| Song replacement and crossfade | The same ten simulated controller tests failed nine assertions on the previous source and passed on the patch. The 100-switch case prepared the final source once, versus 101 prepares before. Tests drive an ExoPlayer proxy and a simulated main looper. |
| Joyride | [132 Node checks](bridge-host.txt) passed, including synthetic HTTP 201 followed by a channel validation error and 12,000 synthetic frame rotations. These timings cover the JS bridge and exclude screen capture, network and media codecs. |
| Cobalt | The [isolated client test](cobalt-isolated.txt) used Cobalt 11.7.1, TLS, an ephemeral key and owned fixture data. Anonymous submission was denied. Video, MP3 and WAV output passed verification. No real service URL or developer account was used. The registry count is not evidence of live platform support. |
| Stem Fission | Nine Python checks passed, including upstream model execution with **synthetic, untrained checkpoints** on generated noise. The official trained weights returned HTTP 403 at the network proxy. Neither separation quality nor speed with those weights has been verified. |
| Live mixer | [Host measurements](mixer-host.txt) use an x86-64 OpenJDK process, one active processor, 5,000 warmup blocks and 60,000 timed blocks per case at 48 kHz, with other build work running. For a 10 ms buffer, live DSP exceeded 10 ms on 29 blocks and the prepared mix exceeded it on 50. No file I/O, model inference, Android audio sink or physical speaker is timed here. |

To repeat the mixer diagnostic, run these commands at the repository root using JDK 21.

```sh
bench=$(mktemp -d)
javac -d "$bench" cinema/stemfusion/MixerBench.java mobile/src/stmobile/java/com/newtube/mobile/stems/StemMix.java
java -XX:ActiveProcessorCount=1 -Xms48m -Xmx48m -cp "$bench" com.newtube.mobile.stems.MixerBench
```

## Android UI test renders

These are native views rendered under Robolectric with fixture data. Only the [launch image](launch.png) above comes from the installed signed package. The sharing screen below shows the pre-session UI and does not imply a connected account.

| [Joi controls](joi.png) | [StemFusion mixer](mixer.png) | [Joyride](joyride.png) |
| --- | --- | --- |
| ![Joi player with the mixer at upper left and orb at upper right](joi.png) | ![Four sliders with reset and open actions](mixer.png) | ![Joyride sharing reminder and start action](joyride.png) |

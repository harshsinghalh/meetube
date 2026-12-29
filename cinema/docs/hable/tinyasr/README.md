# Lighting 1.0.21 preview

This build is for evaluating the post-Start diagnostic and optional offline speech. The cause on the reporting phone is **undetermined**. Stable update channels are unchanged. Start from the [1.0.20 source](https://github.com/harshsinghalh/meetube/tree/b299a385742565e2547335149e89806a9ce22c23) when comparing behavior.

## If Skydive declines Start

On an ARM Android 13+ device, open **Settings → Hable → Joyride · Skydive**. Use your own browser sign-in. Start a new attempt only when you intend to share the screen, grant access and allow control on a permitted surface. Stop from Joyride or its notification. Never share a browser link, credentials, permission grant or full log.

After a refusal, open **Session details** in the Joyride menu. Review the local summary before choosing **Copy diagnostics**. It contains a local attempt number, app build, Android API, CPU family, stage names, elapsed times, HTTP status when known, a local cause category and cleanup state. A missing answer or matching creation event matters even after browser sign-in. If cleanup is pending, look again after the attempt closes. **Return to local Habble** opens a separate local path without replaying a rejected instruction.

<img src="screens/joyride-details-360.png" width="320" alt="Joyride session details with a transport error and explicit copy, return and close buttons">

This Android host-rendered [example](results/trace-fixture.txt) uses a synthetic HTTP 400. Its status, timing and ABI are fixture values. No such response has been observed on the reporting phone.

### What failed locally

* Three Java tests and one JavaScript test reproduced incorrect classifications on fixtures. A connection error that echoed the request's Android field was labeled a platform refusal. The original classifier also conflated generic throttling with usage limits and gave malformed input a policy meaning. [Java fixtures](../../../joyride/app/src/test/java/inc/fun/joyride/SignalingStatusTest.java) and [JS fixtures](../../../joyride/tests/skydive-session.test.mjs) cover the correction. Unknown refusals retain a local way out.
* The attempt history is bounded to the current attempt. The activity, foreground service, signaling and peer use the same attempt. Permission results are checked against the pending attempt. A retry after HTTP 401 is limited to one refresh for the current account. A stale callback cannot activate a new attempt. Cleanup and permission checks are independent of the displayed error.
* [SessionTraceTest](../../../joyride/app/src/test/java/inc/fun/joyride/SessionTraceTest.kt) exercises 1,000 state-machine lifecycles and 10 shuffled callbacks per lifecycle. The 127 passing Node tests include 12,000 synthetic rotation cycles. Neither test opens an authenticated WebRTC session. The service may still decline an Android client or an account. The phone remains the authority on the first failing stage.

## Using offline speech

Open **Settings → Hable → Offline speech · TinyASR**. Select English or Hindi and download its pack. For Hinglish, install both. Enable **Voice commands** separately, then **Test microphone**. The test never controls a player. The wake phrase is optional and needs enrollment. Wait for **Listening** before speaking a command. Tap the active orb to type if speech is unavailable.

<img src="screens/hable-offline-360.png" width="305" alt="Speech language selector and model controls"> <img src="screens/hable-compare.png" width="270" alt="Reviewing two speech readings in the glass command bar">

The default Android provider is unchanged. TinyASR uses a short in-memory recording, checks for microphone ownership changes and clears the application buffers after the turn. It never sends the recording to Skydive. Android speech, online playback and remote control have separate network requirements. [Build, licenses and model storage](../../../tinyasr/README.md) describe the pinned runtime. A missing library leaves the [manual fallback](screens/hable-unavailable.png) available.

**Review before sending.** Both mixed decoders receive the same audio, one language per session. If the readings differ, check both scripts, edit as needed or type instead. Conflicting readings never issue two actions. A negation or an incomplete result can require a fresh command. Persistent choices still have a second confirmation. On the unlocked launcher a small explicit tap can confirm a supported operation on the same docked player. No transcript is displayed over another app.

## Speech measurements

| Input | English | Hindi | Mixed |
| --- | ---: | ---: | ---: |
| Baseline text parser, including negative cases | 29/34 | 6/34 | 6/34 |
| Current text parser, including negative cases | 34/34 | 34/34 | 34/34 |
| eSpeak NG synthetic speech, correct action and values | 0/28 | 1/28 | 0/28 |
| VITS synthetic speech, correct action and values | 19/28 | 22/28 | 0/28 |
| VITS with Hindi pronunciation of Romanized Hindi, strict agreement | — | — | 0/28 |

Each language has 28 actionable examples, six ambiguous or negative examples and six dependent on player context. The text score excludes the 18 context-dependent cases. Synthetic action counts exclude those 18 and the 18 negative cases. Abstentions on actionable commands count as misses. The audio scores measure parsed final transcripts before UI review, endpoint vetoes or player dispatch. The mixed column requires both passes to match. No recording of the user was made.

* The VITS English run had eight misses and one incorrect literal search. The Hindi run improved from 17 to 22 on the same recordings after accepting a split spelling of subtitles and a regional form of seconds. This is tuning-set performance. The eSpeak run included one wrong English proposal and 53 empty passes out of 160.
* In the additional 40 mixed clips, Hindi words were rendered in Devanagari for synthesis while English words remained in English. The English decoder produced one correct standalone proposal and the Hindi decoder three correct and one incorrect search. No pair agreed on a correct action. The original strict draft filter withheld all 40 mixed pairs on this set. [Replay through the final word accumulator](results/indic-replay.txt) offered manual comparison on 34/40 pairs. Comparison only exposes the original readings. It does not improve recognition accuracy. These voices are imperfect proxies for bilingual speech.
* [A second replay](results/context.json) used only a local vocabulary of feature and product names. It reduced synthetic word error from 14.71% to 11.76% for English and from 27.78% to 25.93% for Hindi. The counts of correct actions stayed the same in all three groups. Product bias is disabled in the app.
* The proposed held-out accuracy and latency targets have **not** been demonstrated. Results are in [text](results/typed.csv), [eSpeak](results/espeak.json), [VITS](results/vits.json), [pronunciation comparison](results/indic.json) and the per-case observation files in [results](results/). Word and character errors preserve script, which also penalizes transliteration.
* [Wake test](results/wake.csv) used four synthesized voices and four noise levels. The enrolled synthetic voices matched 46/48 positive and 0/416 negative trials. Both misses were on one noisy voice. These are repeated clips, with no continuous microphone or per-hour claim.
* The [host event replay](results/vits-replay.txt) observed zero duplicate final results across 160 decoder passes. The host JNI tests exercised [invalid inputs, UTF-8, concurrent shutdown and 1,000 cancellation cycles](results/safety.log). The [model round trip](results/roundtrip-p.log) interrupted each download before retrying, verifying and loading both packs. Static Android native drivers produced events for ARM64 under QEMU and x86_64. The 32-bit Android runtime under QEMU aborted on a denied personality operation before model inference. This is a test-environment limitation.

## Rendering and release checks

[The host renderer](results/glbench.log) exercised four scenes, three sizes and 12 directed transitions spanning 240 frames without a GL error. It used Mesa llvmpipe and included readback while other workloads ran. The target is 8.33 ms. Full density missed it in 1,198/1,200 samples with median 37.785 ms. Reduced density missed 1,199/1,200 with median 30.541 ms. Both missed the target. A real display trace, speech latencies during playback, sustained heat, battery cost and accessibility on a physical phone remain open.

The [51-case ledger](results/verification.csv) records 12 passed, 20 partial, 17 blocked, 2 unrun and 0 fully exercised cases marked failed. The speech and frame targets failed their synthetic and software probes. The corresponding phone acceptance cases require additional evidence.

See [Android host test counts](results/android-tests.csv), [update conflict checks](results/sync.log) and [GitHub download verification](results/download-verification.txt). Each published APK, the checksum manifest and the second ARM64 URL were downloaded back and compared byte for byte. Test inputs, authentication data, raw recognition events, speech files and the private handoff have been excluded.

## Installation and reproducibility

The matching 1.0.20 x86_64 baseline could not be installed in the read-only Android 10 AVD under software emulation. Android's system server repeatedly restarted. Even after checking all three services, the package service disappeared, the system storage allocator threw an exception and a later install ended in a broken pipe. [Final attempts](results/upgrade.txt) show the failure before any app launch. Upgrade and populated-data retention are unverified. This is no reason to uninstall a working copy.

The local test sequence used the pinned native build and the [host drivers](../../../tinyasr/README.md). The Android host tests used the mobile debug test variant, the Joyride and My OTT release test variants and local fixture inputs. The UI files above are host captures of Android views. They do not show a live account, phone microphone or network session.

### Regression results

* **274 Android host tests passed** with no failures, errors or skips across 63 suites. The [suite inventory](results/android-tests.csv) counts the final result per suite from multiple invocations. It includes 126 mobile tests including Habble and player checks, 53 Joi and FastJoin tests, 79 Joyride tests and 16 My OTT tests. The earlier Joi and media suites ran before the final Send icon fix. The affected interaction and rendering tests ran again afterward.
* [HablePanelStressTest](../../../../mobile/src/test/java/com/newtube/mobile/ui/hable/HablePanelStressTest.java) opened and dismissed 200 panels. It checked the typed command, speech comparison, pending confirmation and negated command paths at four portrait widths. Half the cycles resized to landscape while open. No stale click enabled lighting. The first run asserted attachment before Android's test looper applied the window update. The passing test drains queued UI work on show and dismiss and still requires both attachment and detachment. This checks view resizing and dismissal, with OS rotation and input method handoff still open.
* [127 Node tests](results/node-test.txt) and [integration checks](results/integration-checks.txt) passed. The latter include 15 update and merge cases. The simulated 12,000-cycle bridge timing excludes codecs and the network. The simulated session lifecycle uses seed 187 with one in-flight attempt. It does not measure open capture devices.
* These checks cover specific boundaries. They cannot rule out every security issue. There was no live sign-in, external service load test, account manipulation or private audio in the published results.
* An [offline recovery run](results/pack-recovery.txt) exercised [both real packs](../../../tinyasr/check/PackRecovery.java) on the host using disposable copies. Each language rejected a missing voice detector, a modified model and a modified detector with unchanged byte counts. Unfinished staging left the original selection intact. Activation, switching back to the working slot and deletion passed. Device storage exhaustion and concurrent Android process death during installation remain open.

### Build identity

Source tag `lighting-preview-1.0.21-1` and binary tag `lighting-apk-1.0.21-1` refer to different trees. Version 10021 uses the existing application ID `io.github.harshsinghalh.meetube.lighting` on Android 10 or later. The ARM64 10020 and 10021 downloads [share the APK v3 signing certificate](results/arm64-signatures.txt) with SHA-256 `32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055`.

| Build | Bytes | SHA-256 |
| --- | ---: | --- |
| arm64-v8a | 104021729 | `800daf601862521370214efce3ab78359a3f361a9f727ebfee3bc61e0e382f4b` |
| armeabi-v7a | 98676483 | `70e4380de66153836b57ca0a26220e394bac3d18e068826a837b99818d15ba45` |
| x86_64, 4 KB pages | 95915468 | `d7af73ff5db0025e2a68a769d5b128aff46f5160e5c8b6c8f06ea14916f61c68` |

[Final package checks](results/package-checks.txt) cover manifest and backup policy, version, signer, ABI, DEX and ZIP alignment. The [native payload comparison](results/native-payloads.txt) checked the executable segments after symbol stripping against the universal release. All 3,260 retained non-native entries matched per ABI. The same two optional AETHER Automix assets download on first use. ARM64 passed 16 KB alignment. The x86_64 package still needs a 4 KB system because of a legacy dependency.

### Signed ARM64 launch

<img src="screens/signed-arm64-setup.png" width="260" alt="Signed preview at the first MeeTube setup step in TinyDroid">

[Guest timing excerpt](results/tinydroid.txt) from the ARM64 APK above in [TinyDroid](https://github.com/zhinea/tinydroid) under software emulation. Networking was disabled. The first setup screen drew at 53.754 seconds on the guest clock. The guest logged 185 skipped frames, 61/61 late startup pictures and 2/3 late pictures during the short, mostly static sample. This is a **failed smoothness result** for this environment. CPU emulation, software graphics and other build work heavily affected it. Requested 120 FPS does not establish display rate. The capture shows launch only. A real Android package install, live playback, microphone capture, user sign-in, account entitlement and continuous phone frame timing remain unverified.

### Cross-architecture speech check

[Ten offline static driver runs](results/cross-abi.csv) used four VITS clips. Two were English and one was Hindi. A mixed clip ran through both decoders separately. [The C driver](../../../tinyasr/check/stream.c) feeds 320-sample hops to each statically linked Android runtime. Test files, case order and software load are specific to this test. Each process starts cold. The times include model load, emulation on ARM64 and competing workloads. They do not predict speech latency in the app.

All ten runs emitted committed words. Four of five x86_64 and ARM64 pairs matched exactly. The Hindi pass on MIX-01 differed by a trailing period on repeat comparison. Case and punctuation normalization left zero differing words. The mixed command was still missed. Similar output across architectures is a consistency check and says nothing about command accuracy on a user's voice.

### Profiling target

An [ARM64 benchmark APK](results/profileable.txt) was also built locally. Inspection of its compiled manifest confirmed shell profiling and a separate `io.github.harshsinghalh.meetube.debug` package. The release-like benchmark uses debug signing and contains the TinyASR runtime. It was not published. Build success and a profiling flag provide no timing evidence. To reproduce the target after preparing the same modules and native libraries, use the [ARM64 filter](../../../tinyasr/check/arm64-benchmark.gradle) to disable conflicting split configuration for this invocation.

```sh
./gradlew -Plighting -PembeddedOtt -PembeddedAether -PsideBySide=check \
  -I cinema/tinyasr/check/arm64-benchmark.gradle :mobile:packageStmobileBenchmark
```

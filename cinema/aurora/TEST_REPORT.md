# Aurora review test report

**Release decision is hold.** Builds and locally controlled tests establish the boundaries below. There is no sign-off on a commercial release. See [limitations](KNOWN_LIMITATIONS.md), [security](SECURITY_REVIEW.md) and [performance](PERFORMANCE_REPORT.md).

## Build configurations

- Integration baseline d7bbd592, mobile Stmobile release Java compilation with the Lighting, AETHER and My OTT flags passed in 1m 59s on a warm Gradle workspace. No baseline phone performance trace exists. The [architecture record](ARCHITECTURE.md) identifies the upstream, fork, toolchain and submodules.
- The [host CI command](check.sh) covers the focused source checks, Android host compilation, software rendering and debug checksums. It is distinct from the [Lighting workflow](../../.github/workflows/my-ott.yml), which includes embedded components. Local builds used the existing offline artifact caches, generated native libraries, embedded source preparation and a temporary Maven repository populated from Maven Central. No local repository, test certificate, signing material or private service configuration is part of the source change.
- Release flags include `-Plighting -PembeddedAether -PembeddedOtt -PemulatorAbi -Pksp.incremental=false`. The Gradle release task is `:mobile:packageStmobileRelease` with `:mobile:copyRenamedApksForStmobileRelease` excluded to avoid duplicate copies. The resource and ABI steps use the fork's `cinema/tools/lighting_resources.py`, `cinema/aether/phone.py`, Android zipalign and the existing Lighting signer. Use the repository workflow with provisioned inputs on a protected runner for an independent clean rebuild.
- The host suite used JDK 21, Gradle 9.6.1 and Robolectric. Its API 28 cases cannot parse a Lighting manifest with a minimum of API 29. The first combined invocation had 135 such initialization failures. The subsequent [host run](evidence/host.csv) used the compatible mobile flavor and ran MeeSave, artwork, icon, workload, profile, MeeTune and playback suites. Across 93 classes, 444 passed, 2 skipped, 0 failed. The two skipped embedded lyrics tests passed [with embedded AETHER](evidence/embedded.csv) in the earlier Lighting run. The host emitted software image decoder warnings and resource ID diagnostics. Host suites cannot establish successful image decoding on a phone. The broad run preceded the final screen-width correction and dependency refresh.

## Test surfaces

| Boundary | Exercised | Further evidence needed |
|---|---|---|
| Source, manifest and update isolation | [Structural checks](evidence/structural.txt), 15 sync cases, launcher and export guards, both inventories, upstream service list | GitHub CI from clean checkout, update over an installed signed version, database upgrade, account switching and rollback on hardware |
| MeeSave | Parsing, user actions, preference isolation, simulated MediaStore and service ownership, interruption, cancellation, selection, unsupported processing, source filtering and file checks | Real device foreground lifecycle, pause and reboot, notification denial, low storage, complete download → library → playback path |
| Cobalt | [Client and backend](evidence/core6.txt), 4 backend unit tests, 323 registry cases, TLS and rejected unauthorized request, SHA-verified MP4, MP3 and WAV through the Java provider, generated test media only | Real approved instance, public service authorizations and per-platform tests. Review [all gaps](COBALT_FEATURE_PARITY.md) |
| Faults | [30 post-restart transfers](evidence/soak2.txt), expired tunnel, rate limit, redacted events | Continuous full-day workload, cgroup limits and egress policies |
| Artwork | All 944 reference frames measured. Deterministic 16-second loops, cached scenes and eviction tests, playback skin with simulated transport, clock and renderer tests, narrow settings and controls | Imported hardware loops, long audio playback, seeking, actual device frame traces, power and thermal testing |
| App icon | 74 selections or recoveries per API 30 and 34 simulation across 37 aliases, plus stale car service recovery. Existing assets only | Physical Pixel, Samsung, Xiaomi, Oppo and Auto refresh behavior |

## Captures

These are Android Views drawn by the production code under Robolectric with controlled content. The queue and library rows are isolated test records. They establish UI behavior only. All artwork fixtures in these captures were drawn for this project. No source videos or commercial artwork were packaged.

| Screen | Host evidence |
|---|---|
| Save | [Midnight](evidence/meesave-native-1.png) · [320 px light](evidence/meesave-native-2.png) · [AMOLED](evidence/meesave-native-3.png) |
| Disconnected Cobalt | [Midnight](evidence/meesave-cobalt-1.png) · [Light](evidence/meesave-cobalt-2.png) · [AMOLED](evidence/meesave-cobalt-3.png) |
| Queue and library | [Failed item](evidence/meesave-queue-failure.png) · [Library item](evidence/meesave-library.png) |
| Now Playing | [Autumn](evidence/aurora-now-playing-autumn.png) · [Ocean](evidence/aurora-now-playing-ocean.png) |
| Artwork settings | [Midnight](evidence/aurora-settings-Midnight.png) · [Sky](evidence/aurora-settings-Sky.png) · [AMOLED](evidence/aurora-settings-AMOLED.png) |
| Unedited procedural loop samples | [Autumn](evidence/aurora-autumn-renderer-test.mp4) · [Ocean](evidence/aurora-ocean-renderer-test.mp4) |

The silent loop exports are 480 deterministic renderer frames each. Playback speed is an encoding parameter. They are not device screen recordings. The evidence set lacks device recordings for media download, offline playback, transitions, lyrics, icons and network recovery.

## Follow-up checks

After the review changes the [focused Gradle suite](evidence/focused.csv) passed all 49 tests across 12 classes in the mobile host. This overlaps the broad suite. It includes the width guard, failed queue display, profile boundaries, profile cache cleanup, processing opt-in, private ID classification, Android Auto recovery and overlapping transfer workload. The API 34 capture waits for the real selector animation to settle before checking bounds. The test-only sleep-free virtual looper does not measure touch latency.

The [SABR media streaming suite](evidence/streaming.csv) completed all 51 tests across four classes after upgrading protobuf-javalite. Under concurrent workload the first attempt passed 50 and timed out in SabrMediaPeriodTest.fragmentedWebmAudioAndVideoUseStockExtractors. The same suite passed on rerun without changing assertions or the five-second deadline. Scheduling sensitivity under contention remains a risk.

The follow-up [Lighting host run](evidence/lighting.csv) passed 51 of 51 across 13 classes with embedded AETHER, including both lyrics tests. This reran the same 49 focused checks in the second configuration. The counts should not be added together as unique tests.

The [My OTT release suite](evidence/ott.csv) passed all 28 cases in 12 classes with no skips. The Gradle task `:ottApp:testReleaseUnitTest` took 8m 24s. Cases cover the guest launch, profile watchlists, update isolation, audio and caption pins, player controls and top bar, assistant caption independence, compact and landscape studio behavior and stream metadata rules. They use controlled evidence and do not verify real provider availability or on-device smoothness.

The subsequent [backend suite](evidence/backend-unit.txt) passed six cases including the two new monitor scope tests. Its registry check exercised the same 323 lookups as the earlier four-test run.

## Signed package and offline Android checks

[Verification output](evidence/release-verification.txt) · [SHA-256 file list](evidence/SHA256SUMS) · [First launch](evidence/launch.png) · [External share into MeeSave](evidence/share.png)

The signed application code is from [a703b2e9](https://github.com/harshsinghalh/meetube/commit/a703b2e9654b09ce21f531f205442d4cd3a7fb58). Subsequent commits concern tests, captures and documentation. Gradle packaged the Lighting release in 3m 20s on a warm workspace, including the Android vital release lint task. The baseline only compiled Java, so these durations are not directly comparable. The resource check validated 2,734 paths and matched 3,020 optimized entries to the unsigned package. Release compilation, successful signing and the checks below do not establish successful installation over an earlier release on a physical phone.

| Lighting review APK | Bytes | Native libraries compared | Runtime exercised |
|---|---:|---:|---|
| ARM64 | 104,747,437 | 17 | Startup and text share in TinyDroid |
| ARMv7 | 99,402,191 | 17 | Package validation only |
| x86-64 | 96,641,176 | 15 | Package validation only |

All three use version code 10026, minimum SDK 29, target SDK 37, a common signing certificate and a verified v3 signature. Each passed the packaged Joyride checks, ZIP alignment, ASR JNI check and the [phone verifier](../aether/verify_phone.py). All 3,276 expected non-native entries per APK match the optimized unsigned release byte for byte. For native libraries we compared loadable payloads, with 16 KiB segment alignment on ARM64 and a 4 KiB floor on ARMv7 and x86-64. As in the [existing phone packaging](../aether/phone.py), the two AETHER Automix weight files are deferred until first use. Their acquisition on a fresh phone remains untested. No signing material is included in this report.

The two screenshots above came from running the signed ARM64 APK. They were visually inspected. The [launch log](evidence/launch-tinydroid.txt) reached MobileSetupActivity and the welcome page. In a separate guest the [external caller](tests/share-driver/README.md) sent the synthetic URL to the exported text receiver. The [share log](evidence/share-tinydroid.txt) reached MeeSaveActivity with the URL in the input field and the Save action available. Both return codes were zero. No download was requested. The guests had no network and the app's existing startup connectivity check could not resolve its target. Neither the Android chooser nor connectivity was tested by this handoff.

### Repeating the smoke test

Use separate, empty, network-isolated guests. The test used QEMU x86-64 TCG, one virtual CPU, 1,800 MiB guest memory, no network device and Linux 6.12.117. Inside each guest, [TinyDroid](https://github.com/zhinea/tinydroid) 0.11.1 supplied an Android 11 compatibility layer. The Linux x86-64 TinyDroid executable SHA-256 was `4f46d1d1a8d43a4d2c49d26ff1ec0a1e3229326f7bc352037edbfe011836399f`. Check the ARM64 digest against the file list first. Stage that APK as /test.apk and the test-only release-targeting driver as /driver.apk. Run the commands in separate guests using a fresh TinyDroid image each time.

```sh
./tinydroid --no-game --gl cpu --fps 120 --budget 450 --size 360x720 --dpi 160 /test.apk \
  --script "jank on; wait 150000; mem; until Activity 300000; wait 15000; shot /shot.png; jank off startup; jank on; rate 5000; jank off sample; mem"
./tinydroid --no-game --gl cpu --fps 120 --budget 450 --size 360x720 --dpi 160 --app /test.apk --app /driver.apk \
  --script "wait 23000; app org.aurora.testshare; wait 130000; shot /shot.png; mem"
```

Inspect the activity and screenshot in each case. A successful process exit alone cannot tell whether an intended screen was drawn. TinyDroid's compatibility and timing limits are significant. See [performance results](PERFORMANCE_REPORT.md).

## ARM64 debug interaction checks

The [debug package](evidence/debug.txt) built successfully in 13m 46s with the same embedded components, debug signing and an ARM64-only ABI filter. It is a separate debuggable package. The build used an init script to disable ABI splits for this debug run and set the default NDK filter to arm64-v8a. The Gradle task was `:mobile:packageStmobileDebug`. Warnings included existing localized format strings and packaging two unstripped native libraries in debug. APK Signature Scheme v2 and four-byte ZIP alignment passed. Use the signed release variant for ordinary review.

The [debug-targeting share driver](tests/share-driver/README.md) and the debug APK ran in a separate offline guest. I inspected the resulting screens. The initial [shared link](evidence/debug-guest-entry.png) remained editable. Taps reached [Queue](evidence/debug-guest-queue.png) and [Library](evidence/debug-guest-library.png), both empty. On the Save tab [Cobalt](evidence/debug-guest-cobalt.png) showed no instance connected. Save and Check status were disabled and Configure remained available. The [return screen](evidence/debug-guest-return.png) retained the visible URL prefix and Cobalt selection after two more cycles. Because the text field is narrower than the URL, the screenshot alone cannot verify the full URL. The [log](evidence/debug-guest.txt) records timing and memory samples. All inputs were synthetic and no media transfer was initiated from the app.

### Rapid navigation and rotation

A second offline debug guest executed the [stress script](tests/share-driver/navigation.py). It selected Cobalt, then scheduled 120 tab taps in 40 Queue → Library → Save cycles with 180 ms waits. I checked the [initial](evidence/nav-stress-initial.png), [post-tap](evidence/nav-stress-after.png), [landscape](evidence/nav-stress-wide.png) and [restored portrait](evidence/nav-stress-restored.png) screenshots. Landscape revealed the entire original synthetic URL. The two portrait PNGs immediately before and after the rotation round trip matched byte for byte. The selected provider and disconnected state persisted. Landscape shows only the top of the scrollable form. This run did not test scrolling, the keyboard or background process death.

The [guest log](evidence/nav-stress.txt) ends with a zero exit code. This supports restoration of the final UI state. It cannot establish that every individual transition was rendered. Frame timing missed the target in this run.

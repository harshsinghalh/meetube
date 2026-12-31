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

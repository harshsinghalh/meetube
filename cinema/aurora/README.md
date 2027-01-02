# Project Aurora · Lighting 1.0.26

**Review candidate for Android 10 and newer.** Native MeeSave and opt-in animated album covers are integrated into the Lighting fork. The project is awaiting device qualification, backend remediation and rights review. There is no automatic promotion to the public update channel.

[Draft pull request #1](https://github.com/harshsinghalh/meetube/pull/1) · [Signed app source](https://github.com/harshsinghalh/meetube/commit/a703b2e9654b09ce21f531f205442d4cd3a7fb58) · [Release checksums](evidence/SHA256SUMS) · [Package validation](evidence/release-verification.txt)

The integration uses Lighting 1.0.25, which includes upstream MeeTube 3.9.5 Epic, and targets Cobalt API 11.7.1. The APKs are supplied separately for private review. Keep the existing installation and data if Android reports a signature conflict. Do not uninstall to work around a failed update.

| Question | Evidence |
|---|---|
| Where are the new screens and how do I try them? | [Release notes](RELEASE_NOTES.md) |
| What changed in the app, submodules and build? | [Architecture, upstream versions and target matrix](ARCHITECTURE.md) |
| How are jobs, privacy, publication and playback handled? | [Transfer implementation](TRANSFER.md) |
| Which Cobalt features are mapped or missing? | [Service and feature inventory](COBALT_FEATURE_PARITY.md) · [isolated deployment](COBALT_DEPLOYMENT.md) |
| What do the two references change in Now Playing? | [Frame analysis, scheduling and cache](MOTION_ARTWORK_ENGINE.md) · [Autumn](evidence/aurora-now-playing-autumn.png) · [Ocean](evidence/aurora-now-playing-ocean.png) |
| What about launcher icons? | [Existing aliases and crash recovery](ICON_SWITCHING.md). Cobalt variants omitted by request. |
| What was measured? | [Test cases, screenshots, package checks](TEST_REPORT.md) · [Performance](PERFORMANCE_REPORT.md) |
| What remains before distribution? | [Security](SECURITY_REVIEW.md) · [Licenses](LICENSE_COMPLIANCE.md) · [Known gaps](KNOWN_LIMITATIONS.md) |
| How do I maintain or undo the change? | [Rollback and updates](ROLLBACK_GUIDE.md) |

## What ran

- The signed ARM64 APK reached [first launch](evidence/launch.png) and received an [external text share](evidence/share.png) in offline TinyDroid guests. ARMv7 and x86-64 passed package verification. All three have the same signing certificate.
- The native client retrieved generated media in the isolated Cobalt lab. A separate 30-transfer restart test recorded a median of 362.42 ms and p95 of 801.61 ms. No public provider has been certified. The pinned backend has open dependency advisories, including a critical version match.
- [Autumn](evidence/aurora-autumn-renderer-test.mp4) and [Ocean](evidence/aurora-ocean-renderer-test.mp4) are silent 16-second renderer exports using original test artwork. Both use the production drawing code. Hardware playback, refresh rate and the download-to-offline-player journey still need device qualification. The CPU-simulated launch and [rapid tab run](evidence/nav-stress.txt) missed the smoothness target. The selected provider and URL survived [rotation](evidence/nav-stress-wide.png) in the debug check.
- The [test report](TEST_REPORT.md) separates the 444 passing mobile host cases and two skips from the overlapping focused reruns, embedded lyrics, network playback and My OTT checks. No commercial clearance or public update is implied.

## Review walkthrough

1. In Settings open MeeSave. Paste a supported public link you have permission to save. Confirm the provider and quality preferences. The native route keeps MeeTube's existing picker and presets. The Cobalt field starts blank, and no public services are certified.
2. Open Queue for progress or selections. Explore Library to play or manage completed files. Android shared storage is visible to other apps with access.
3. In Settings open Appearance, then Animated Artwork. Enable album motion. Try the preview, choose an effect and play music. The song menu can override the default or import an authorized local loop. The existing volume control preference applies on tall full-control layouts.
4. To roll back the visual changes, disable animated artwork. Clearing the artwork cache removes private copies only.

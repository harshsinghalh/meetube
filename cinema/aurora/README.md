# Project Aurora · Lighting 1.0.26

**Review candidate for Android 10 and newer.** Native MeeSave and opt-in animated album covers are integrated into the Lighting fork. The project is awaiting device qualification, backend remediation and rights review. There is no automatic promotion to the public update channel.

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

## Review walkthrough

1. In Settings open MeeSave. Paste a supported public link you have permission to save. Confirm the provider and quality preferences. The native route keeps MeeTube's existing picker and presets. The Cobalt field starts blank, and no public services are certified.
2. Open Queue for progress or selections. Explore Library to play or manage completed files. Android shared storage is visible to other apps with access.
3. In Settings open Appearance, then Animated Artwork. Enable album motion. Try the preview, choose an effect and play music. The song menu can override the default or import an authorized local loop. The existing volume control preference applies on tall full-control layouts.
4. To roll back the visual changes, disable animated artwork. Clearing the artwork cache removes private copies only.

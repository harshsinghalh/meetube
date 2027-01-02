# Project Aurora engineering record

This change targets the Android mobile fork. The integration base is [Lighting 1.0.25](https://github.com/harshsinghalh/meetube/commit/d7bbd5921ff4b6488c89c4c4ecde32dc19648e5a) on `meetune/hable-studio`. It already contains [MeeTube 3.9.5 Epic](https://github.com/yashoncode/meetube/commit/5d6e4c2b3411da27b22789ae96a30635119a59cb). Git confirmed ancestry. Applying the same upstream release again would duplicate changes. The review branch keeps Lighting’s identity, app data and version sequence. Its release variant is `io.github.harshsinghalh.meetube.lighting` version 10026. No database migration or replacement of existing downloads is required.

## Sources and boundaries

| Location relative to repository | Role |
|---|---|
| `settings.gradle`, `mobile/build.gradle`, `cinema/cinema.gradle` | Android application, host flavors, optional embedded AETHER and My OTT, speech JNI and Lighting overrides. Gradle 9.6.1, JDK 21, Java 17 source, compile and target 37. |
| `SharedModules` at `05e0adfd0e5378223cef2dc6aec5ef50dc464f9c` | Shared UI support, utilities and build constants. |
| `MediaServiceCore` at `a407a65e985031a5c45702c63f1c9fcae427909d` | YouTube API and service interfaces. No Cobalt authentication crosses into this submodule. |
| `common` | Optional link action on the existing VideoDownloads handler and VideoMenuPresenter for browse and search. Hosts without a handler retain existing behavior. |
| `mobile/src/stmobile/java/com/newtube/mobile` | Android mobile source root for the paths below. No new Gradle module or Android runtime dependency is needed. |
| `downloads/` | Original DownloadRegistry, DownloadPicker, DownloadMenu and MobileDownloadService own native selection, full quality controls, offline items and native queue. |
| `meesave/` | Native activity, private service, constrained text share receiver, protocol, authenticated network client, job ledger, transfer, verification, muxing and MediaStore publication. See [transfer details](TRANSFER.md). |
| `ui/settings/`, `ui/playback/`, `ui/meetune/` | Native entry points and existing players, including the Joi skin, album and song actions where the existing item is supported. No bulk Cobalt album extraction. |
| `ui/aurora/` | Artwork options, local cache, classification, renderer, scheduler and settings. See [artwork engine](MOTION_ARTWORK_ENGINE.md). |
| `ui/common/AppIcon.java` | Existing aliases, Android Auto service icons and recovery. See [icon switching](ICON_SWITCHING.md). |
| `cinema/aurora/backend/` | Isolated HTTPS service, fixture and operational controls. Cobalt API 11.7.1 pinned at `a636575b09de1fc55d9b8cd98cac88f5f2f16b42`. See [inventory](COBALT_FEATURE_PARITY.md) and [deployment](COBALT_DEPLOYMENT.md). |

The [Android inventory](evidence/android.cdx.json) resolves 373 components and records Maven/project edges plus hashes for locally declared libraries. Key runtime versions are Media3 1.11.1, OkHttp 5.4.0, Glide 5.0.9, Kotlin stdlib 2.4.20 and ONNX Runtime 1.28.0. The [backend inventory](backend/backend.cdx.json) covers both container images. These inventories are scoped to their inputs. They cannot certify the provenance of all code embedded inside third-party binaries.

## Decisions and contracts

1. **Leave extraction opt-in.** MeeSaveEntry normalizes one text URL. Eligible YouTube item IDs open the original native picker by default. Other recognized URLs require the user’s explicitly configured HTTPS instance and a Save action displaying the destination. No fallback sends a failed native request to Cobalt. Recognition means the host occurs in the upstream registry. Runtime availability is checked by the instance.
2. **Keep the two queues separately owned.** MeeSaveUiLibrary consumes snapshots of the native registry and the Cobalt ledger. Both list history, progress and available actions for the active profile. DownloadProvider describes one cancellable extraction and transfer session. The native picker remains a separate user flow because it owns account state and quality selection. A future provider must supply its own capability, permission and output validation rules.
3. **Publish only verified media.** Partial bytes stay private. MediaFiles uses pending MediaStore rows. Audio goes through MeeTune’s local track route, videos use the existing PlaybackPresenter and a local URI, and images use the OS viewer. Sharing grants read access to one content URI. Color grading remains a playback operation. No transcoding is performed on-device by default.
4. **Protect playback.** Each foreground transfer service leases MediaWorkload while alive. The artwork budget considers this signal, thermal state, battery, memory, display and missed callbacks before adding decorative work. A running transfer limits the artwork tier to Efficient or lower, avoiding an additional video decoder. This is a local rendering policy. It cannot reserve platform codecs, thermal capacity or audio bandwidth.
5. **Keep user choices reversible.** Animated artwork is initially off. Turning it off returns control to the existing Canvas settings. Cobalt ships disconnected. No aliases, default icons, deep links, existing schemas or embedded player package names were replaced.

## Targets

| Target | Behavior | Validation boundary |
|---|---|---|
| Lighting phones and tablets | Android 10+ with embedded AETHER and My OTT. New UI uses native Views and the existing Liquid Glass design system. | See [tests](TEST_REPORT.md). |
| Other Android mobile flavors | Existing minimum retained. MeeSave is gated to API 29+. No broadened storage permission. | Separate build and runtime qualification still needed. |
| Android Auto | Existing audio browsing and matching icon service. No animated driving screen. | No physical head-unit test. |
| TV and desktop | No renderer, share activity or downloads service injected. Shared handler hooks have default no-op implementations. | Not built here. |
| My OTT | Existing playback stays isolated. No unverified provider, protected stream or authenticated session is exposed to extraction. | Requires per-title entitlement integration before download actions can be offered. |

## Review ledger

Android integration, source control, launcher reliability and release evidence are coordinated centrally. Specialized implementation work covered backend and licenses, mobile transfer and media safety, and artwork/rendering. Cross-review found a GIF label mismatch, visibility of irrelevant format options, stale selection risk during queue refresh, inactive configuration controls, credential error mapping, a wildcard math import collision and lock screen legacy artwork lookup. Fixes and remaining test gaps are recorded in this directory. No release tag, public download server or app update feed is created by this change.

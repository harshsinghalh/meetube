# Lighting 1.0.23 · MeeTube 3.9.5 Epic

[Android downloads](https://github.com/harshsinghalh/meetube/releases/tag/lighting-1.0.23-1) · [Original change list](https://github.com/yashoncode/meetube/releases/tag/v3.9.5) · [Update guide](../../lighting/UPDATES.md)

## In the app

Open **Settings → Lighting updates** from MeeTube or MeeTune. MeeTube's About page and greeting menu also route to this screen. Daily checks are optional. An original developer release can appear before a compatible Lighting package exists. Only an integrated build becomes downloadable.

Try **Settings → Profiles** to add profiles. Hold the You tab to switch. Kids hides the host shortcuts to My OTT and Hable. Kids and Incognito disable Hable background listening. These are MeeTube profiles. AETHER, My OTT and other extensions can still keep independent accounts, caches and preferences. Do not rely on a profile as device-level isolation or guaranteed filtering.

The player gains 16 video looks, manual adjustments, speed dragging, translated captions, line limits, and a two-language CC button. The video-color pass can combine with MeeVision. Set the player look to Original to evaluate MeeVision alone. Other changes include player menu and bottom bar customization, additional translations, sound enhancement, silence skipping, embedded lyrics and continued MeeTune playback when removed from recents.

## Source integration

The original release was published on 29 December 2026 at 17:59 UTC. The second merge parent is [5d6e4c2b](https://github.com/yashoncode/meetube/commit/5d6e4c2b3411da27b22789ae96a30635119a59cb), with both upstream [submodule revisions](../../lighting/upstream.json). The first parent is Lighting [8cd121b2](https://github.com/harshsinghalh/meetube/commit/8cd121b21f1d88e115533081c1c57eb6f3bffdcc).

The [preflight report](merge-review.json) records 384 incoming paths, 25 touched by both sides and three textual conflicts. The glass view uses a downscaled backdrop and full-resolution lens with fallback if shader creation fails. The MeeTune pill handles AETHER transport before handling a queue left running after closing. The greeting overlay uses the upstream centered scrolling layout. Lighting's Media3 1.11.1 requires Inspector for embedded lyric metadata. That API difference surfaced during compilation.

The original developer's updater cannot replace the host. The app chooses a newer Lighting build, reads the exact CPU-specific checksum, checks its package identity, signer, version, minimum Android level and required host components, then hands off to Android. If a direct download fails, the client can try a GitHub asset and a three-part transfer. The pinned signer authenticates the APK. A hash from the same distribution host alone would only detect a mismatch.

## Verification

![Lighting update screen under test](update-screen.png)

The image is an Android 14 Robolectric render of the new screen with a simulated 1.0.22 installation and 1.0.23 offer. It illustrates channel selection with fixture data. The 1.0.22 APK itself has the older update screen.

* [Android suite results](android-tests.csv) include all 38 test files changed by the original release. The update tests cover 10,000 unrelated or malformed entries, drafts, previews, CPU selection, incomplete files, mismatched digests, missing payloads and 100 simulated transfers across the download paths.
* [Pipeline checks](integration-checks.txt) cover local Git conflicts, branch preservation, tag movement, version regression, altered binaries, wrong signers, split reconstruction across 73 lengths and 15 existing sync scenarios. These are targeted regression checks.
* [Package checks](apk-validation.txt) and [SHA-256](SHA256SUMS) identify the exact signed files. ARM64 targets 16 KB alignment. x86_64 requires 4 KB pages. Automatic mix models remain available on demand as in the prior build.

Across two Android Gradle test selections, 281 distinct tests in 62 suites passed with zero skips. Repeated suites count once. The second run exercised the update screen and channel preferences with simulated network responses, checked the Kids shortcut restriction, and included startup failover, editor interactions, wake controls, lock behavior and the integrated playback UI. The host graphics runner emitted repeated image-decoder warnings also observed on the prior build. Passing assertions do not prove every image will decode or draw correctly on a phone.

### Frame timing

[Measured host results](host-timings.txt) use Robolectric's native software canvas in a shared cloud VM while the release compiled. The 120 Hz budget is 8.33 ms. Host scheduling and software rendering are different from Android hardware composition.

| Interaction | Samples | Median | 95th percentile | Over 8.33 ms |
| --- | ---: | ---: | ---: | ---: |
| MeeVision comparison drag | 3,600 | 17.85 ms | 56.53 ms | 3,286 |
| Hable appearance change | 240 | 38.71 ms | 102.66 ms | 240 |
| Joi editor page switch | 120 | 34.52 ms | 125.52 ms | 120 |
| Isolated Joi control drawing | 14,400 | 0.24 ms | 3.16 ms | 182 |

The complete screens missed the target on this host. The isolated measurement excludes screen composition. No physical Android device was connected. Live account sessions, field network playback, an Android installer upgrade with saved data, and 120 Hz delivery on a phone remain unverified.

### Signed APK startup

[Startup capture](arm64-startup.png) · [TinyDroid sample](tinydroid.txt)

The signed ARM64 APK reached MobileSetupActivity under TinyDroid 0.11.1 in a single-core QEMU guest running CPU rendering with networking disabled. The run exited with code 0. Network lookups failed in this guest. The setup screen drew correctly in the screenshot. The virtual 120 Hz setting did not deliver that rate. All 85 startup pictures and all three pictures in the idle sample were late. This is a launch smoke test on an emulated CPU with a largely static screen. It does not measure interactive phone performance, account access or installation over an existing app.

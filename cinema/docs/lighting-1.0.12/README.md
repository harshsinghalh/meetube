# Lighting 1.0.12 for Android

Android 10 or newer. Install over Lighting 1.0.11 to retain its data. Cinema and the standalone players keep their own libraries. Android 8 and 9 users can keep [1.0.11](../lighting-1.0.11/README.md).

[Download for 64-bit ARM phones](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.12-1/MeeTube-Lighting-1.0.12.apk) · [32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.12-1/MeeTube-Lighting-1.0.12-armeabi-v7a.apk) · [Checksums and offline installers](https://github.com/harshsinghalh/meetube/tree/lighting-apk-1.0.12-1)

## Design an album or playlist

Open an album or playlist in MeeTune. Choose **••• → Joi editor**. Scroll the bottom row to reach all five tabs. Tap **Done** to save that page. **Cancel** discards the draft. Use the curved arrows to undo and redo.

<img src="editor0.png" width="260" alt="Joi artwork tools and album preview"> <img src="editor1.png" width="260" alt="Joi title and logo tools"> <img src="editor2.png" width="260" alt="Five color roles, automatic palette and color picker">

- **Artwork** chooses the crop, filter, exposure, contrast, movement, depth and image.
- **Title** switches between text and a custom logo. Adjust wrapping, font, size, spacing, glow, transparency, alignment and visibility.
- **Colors** has separate controls for primary text, secondary text, buttons, lyrics and background. A single role can return to automatic color.
- **Fonts** changes each text role separately. **Background** controls the wash, feathering, focal point and zoom.

<img src="editor3.png" width="260" alt="Choosing a typeface for primary text"> <img src="editor4.png" width="260" alt="Artwork wash, focus and automatic background">

In the editor's **•••** menu, choose **Automatic colors and animation** for an artwork-driven design. **Also set as default** makes the saved style available on other pages. A custom title, cover or logo stays on its own page. Pick **Use current defaults** to follow the shared design again.

Drag across the glass selector to switch pages, or hold **Home** to choose Home, Library or Search. The Joi dock remains available in MeeTune settings. In the locked MeeTube player, tap once to show the timeline and unlock control. Tap again to hide them or wait three seconds.

## Listen with AETHER

Go to **MeeTune → Settings → AETHER** to launch the included [AETHER 3.2](../../aether/README.md). The choices include startup, the opening film, high refresh and reduced motion. Return through **MeeTune** in AETHER settings. Each player maintains its own library, accounts and queue. The phone download offers two optional Automix models on first launch through settings. The larger offline build includes the models. The Intel test build uses software analysis without native ONNX inference.

## Customize My OTT

From the main MeeTube settings or from My OTT settings, choose **Customize My OTT**. Changes apply only to My OTT. Search for a control by name. Select **Effects → Home animation** for Sakura, snow or stars. Choose Home only or all browsing screens to keep video clear. **Appearance → Optimize glass during transitions** reduces work during navigation. English captions are preferred when available. Use **My OTT → Settings → Playback → Default subtitle language** to change that preference.

<img src="studio.png" width="325" alt="Independent My OTT settings with Sakura and glass">

![Expanded My OTT controls and Sakuga timeline during a drag](ott-scrub.png)

## Updates and source

Choose **Settings → Lighting updates**. Optional daily checks run when the app opens. Android asks before installation. The app checks the Lighting package name, signing certificate, version and minimum Android version. Upstream releases are shown separately. A new vendor version enters Lighting after integration and testing.

This build merges [MeeTube 3.9.0](https://github.com/yashoncode/meetube/commit/e209d8bcf46d830ca2e6121e366a6d9b9aeb2f5f), including party playback, first-run preferences and the extended search glow option. See the [changelog](../../../CHANGELOG.md), [Joi player guide](../../JOI.md), [public Euthopiar integration](../../MY_OTT.md) and [build instructions and third-party notices](../../aether/README.md).

## Verification

This is a preview build. The images above were drawn by the Android views and Compose using Robolectric native graphics and a test illustration. They show the editor and player components. A synthetic clock can check gesture behavior at a specified input rate. Actual display cadence depends on Android, the screen, power settings and load.

| Check | Result |
| --- | --- |
| MeeTube and MeeTune | 1,175 passed, including both editor widths, saved designs, cancellation, lock behavior and update selection with 4,999 release entries |
| SABR media transport | 51 passed |
| Public Euthopiar integration | 7 passed, including caption persistence, settings, controls and the shared Sakuga renderer |
| AETHER source modules | 680 passed |
| Drag stress | 14,400 simulated 120 Hz inputs through the Joi rail and timeline, including drag cancel and reversal. Another 1,200 through the My OTT Compose scrubber verified a single seek per completed gesture |
| Sakuga | 500 rapid seeks on each of two browser Canvas configurations. No retained effects or network requests |
| Merging | Eight local scenarios including a conflicting edit, protected paths and separate vendor code |
| Packaging | Signing identity, version, alignment, ABI, embedded component declarations, database schema, native libraries, model hashes and DEX checks |

Run the source build as documented under [AETHER](../../aether/README.md). Run the mobile suites with `./gradlew :mobile:testStmobileDebugUnitTest :sabr-media3:testDebugUnitTest`. The [instrumentation harness](../../tools/joi-check/) exercises a signed upgrade, local playback and embedded screens on a disposable Android emulator.

No physical phone was available. The local unaccelerated emulator did not complete the signed upgrade test. Installed playback, live catalog services, heat under sustained load and 120 FPS on a supported device remain unverified. The public Euthopiar build does not include private service credentials.

### Integrity

| Installer | SHA-256 |
| --- | --- |
| ARM64 | `f79a46aaac622e340998f8522730db5a90acfaa84c681631d5c22df29a2f8f91` |
| ARM 32-bit | `b69489f2acecb5b75b382ee8826a811351449b12434b237e81d2910b654bc65f` |
| Offline ARM including models | `c0c6efe975b3cb4d3526d0604e92070cf1b799e54409e38e77d6cfd455ff484a` |

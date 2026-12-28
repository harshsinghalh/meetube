# Lighting 1.0.18 • Liquid glass controls

**Test build for Android 10+.** The full-page stress run exceeded the 8.33 ms budget. There is no verified installed-app frame rate. The stable update channel and main branch are unchanged.

[Download for ARM64 phones](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.18-1/MeeTube-Lighting-1.0.18.apk) · [Other processors and SHA-256 checksums](https://github.com/harshsinghalh/meetube/tree/lighting-apk-1.0.18-1) · [Source revision](https://github.com/harshsinghalh/meetube/commit/74a07a02c41ce5b4852604086d1800bea8d06cd1)

## Visual review

These images were rendered by the app's own Android view code in Robolectric using native graphics. They use test artwork. See the [paired screenshots](../lighting-1.0.17/README.md) for the original and revised layouts, including My OTT in landscape, the smaller phone view, and all the earlier stress measurements. These renders cannot establish animation smoothness, streaming behavior or GPU compositing on a phone.

| Artwork | Title | Colors | Fonts | Background |
|---|---|---|---|---|
| [![Artwork](after/editor0.png)](after/editor0.png) | [![Title](after/editor1.png)](after/editor1.png) | [![Colors](after/editor2.png)](after/editor2.png) | [![Fonts](after/editor3.png)](after/editor3.png) | [![Background](after/editor4.png)](after/editor4.png) |

| Joi player | Hable | MeeVision | My OTT |
|---|---|---|---|
| <img src="after/album0.png" width="194" alt="Joi album and player dock"> | <img src="after/hable-settings-405.png" width="194" alt="Hable glass selector and orb"> | <img src="../lighting-1.0.17/after/vision-Looks.png" width="194" alt="MeeVision comparison preview and grid"> | <img src="../lighting-1.0.17/after/studio.png" width="194" alt="My OTT glass settings with Sakura preview"> |

All 21 repeated image files were [byte-identical](screens.csv) across 1.0.17 and 1.0.18. They include the five editor tabs at 405 × 876 and 320 × 568, four album states and seven Hable captures. The My OTT and MeeVision images come from 1.0.17. Their production code did not change between the two builds.

## What changed after the first stress run

The initial pass updated the shared glass styling, navigation rim, paused strip behavior, Joi tools, Hable controls, MeeVision layout and My OTT customization tabs. The first full-page stress run then exposed the cost of switching editor tabs.

In 1.0.18, opening a tab builds the top-level tool panel once per draft. Returning reuses it, including the artwork thumbnail views. The cache is limited to five panels and belongs to the open dialog. Only one panel is attached. Edits, history changes and new palette values invalidate cached controls. A test asserts object reuse, changes the title wrap setting, moves between tabs, checks undo and redo, then cancels without writing defaults. Hable also skips requesting a layout pass when an orb color or position choice leaves its size unchanged.

## Verification

* **1.0.17** passed 1,660 host tests including 15 My OTT release tests. The [prior report](../lighting-1.0.17/README.md) records the scope and original traces.
* **1.0.18** passed [31 targeted host tests](test-suites.csv) with zero skips. These covered the Joi editor and album, Hable, and three complete view stress cases. The repeat profile run uses the same three cases. It does not increase the count. Android release packaging, the release lint gate, integration checks, APK verification and 11 simulated upstream merges or conflicts also passed. The complete 1,660-test suite was not rerun on 1.0.18.
* **Signed APKs** use version code 10018 and the existing Lighting certificate with SHA-256 digest `32fdbc9099baba6726b2e3d133d611d3539445df5e9d6eb71f86b6384d425055`. All three variants matched for 3,235 non-native payload files, including nine DEX files. The packaged editor code contains the new panel cache. The [download log](downloads.txt) covers the ARM64 primary and alternate URLs, the 32-bit ARM and x86_64 packages and the checksum file.

## Frame budget

Every test input below triggered a complete 405 × 876 content view draw to a software bitmap on the host. Android 14 framework classes ran in Robolectric. A monotonic clock scheduled input at the next available 120 Hz interval without catch-up bursts. The simulated Android clock advanced by 1/120 of a second per event. Late samples are counted even when functional assertions pass. No warm-up data was removed. See the [test implementation](../../../mobile/src/test/java/com/newtube/mobile/ui/meetune/GlassScreenStressTest.java) and [method](../lighting-1.0.17/README.md#what-the-timings-measure).

| Host draw trace | Samples | Median ms | p95 ms | p99 ms | Max ms | Over 8.33 ms | Late including wakeup |
|---|---:|---:|---:|---:|---:|---:|---:|
| [hable-choice](traces/hable-choice.csv) | 240 | 14.710 | 25.519 | 41.743 | 98.147 | 226 (94.17%) | 232 in 5.06 s |
| [joi-pages](traces/joi-pages.csv) | 120 | 156.038 | 320.341 | 639.117 | 1207.299 | 120 (100.00%) | 120 in 23.17 s |
| [vision-drag](traces/vision-drag.csv) | 3,600 | 8.082 | 23.600 | 56.726 | 634.483 | 1,646 (45.72%) | 2,077 in 54.94 s |

The median Joi page switch decreased from **278.11 ms to 156.04 ms** in these two runs. All 120 switches still exceeded one refresh interval. Hable exceeded the draw budget 226 times out of 240. MeeVision exceeded it 1,646 times out of 3,600. The test deliberately switches entire tabs and saves settings far faster than a normal tap sequence. It does not measure intermediate animation frames. The first run shared the host with emulator startup, and the second with APK packaging. Even the unchanged MeeVision workload varied. These figures are observations from two runs, with no claim of a corresponding phone speedup.

The renderer logged “Failed to create image decoder with message 'unimplemented'” in both full-view runs, 440 times in 1.0.17 and 14 in 1.0.18. The defaults preview uses a bundled vector asset. The paired image checks use local fixtures. The warnings prevent treating this test as proof of reliable artwork decoding on a real device.

### Time spent per stage

A separate run measured each stage for the same three tests. The values are medians in milliseconds. The first stage includes programmatic control clicks or gesture dispatch and the corresponding callbacks. Layout runs when requested. Drawing includes clearing the bitmap. Each row links to the raw measurements. Medians of individual stages do not necessarily add up to the median total.

| Trace | Input and callbacks | Layout | Drawing | Total |
|---|---:|---:|---:|---:|
| [joi-pages](profile/joi-pages.csv) | 1.442 | 1.918 | 108.451 | 112.151 |
| [hable-choice](profile/hable-choice.csv) | 0.495 | 0.002 | 11.636 | 12.259 |
| [vision-drag](profile/vision-drag.csv) | 0.243 | 0.002 | 6.958 | 7.289 |

Most of the measured Joi time was spent drawing on the host. This path explicitly applies a rounded clip path to the preview on a software canvas. Hardware-accelerated Android uses outline clipping instead. To reproduce the traces with stage columns, set `JOI_CAPTURES` to an existing writable directory and run the Lighting mobile unit tests with `--tests '*GlassScreenStressTest'`. Run `python3 cinema/docs/lighting-1.0.18/draw_times.py` to recompute the first table. The [earlier report](../lighting-1.0.17/README.md) also includes the two dock and timeline traces.

## Why there is no 120 fps claim

The Android 10 x86_64 emulator used software CPU emulation and SwiftShader. [Android system output](android.txt) shows a requested SurfaceFlinger period of 8,333,333 ns, four system process restarts and unresponsive Android services. Startup diagnostics observed thread counts through a debugger, which affected Android watchdog behavior. The 1.0.17 installation attempt encountered an Android storage service error and a subsequent 810-second install retry timed out. The final version query did not return a version code. [The emulator still showed “Phone is starting”](avd-startup.png). It was stopped and its original configuration restored.

There is no successful installed-app benchmark for either build. No physical phone, KVM or hardware graphics accelerator was available in this workspace. Neither successful host assertions nor the configured refresh interval demonstrates sustained on-device performance. Installation, playback, thermal behavior, battery use and frame presentation still need verification on hardware.

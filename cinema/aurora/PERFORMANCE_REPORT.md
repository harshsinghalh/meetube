# Project Aurora performance report

## What was measured

The Linux x86-64 cloud runner reports Intel Xeon Platinum 8370C at 2.80 GHz. It has no physical Android display, speaker or sensor instrumentation attached. Builds, software rendering and device simulation share the host. Results below apply to the indicated workloads only.

| Workload | Samples | Median | p95 | p99 | Maximum |
|---|---:|---:|---:|---:|---:|
| Autumn preview, host native Canvas | 240 | 4.645 ms | 6.134 ms | 9.317 ms | unrecorded |
| Ocean preview, host native Canvas | 240 | 4.349 ms | 5.546 ms | 10.536 ms | unrecorded |
| Local HTTPS resolution and verified MP4 transfer after restart | 30 | 362.42 ms | 801.61 ms | unrecorded | 904.98 ms |

[Raw host output](evidence/refined.txt) · [Isolated backend output](evidence/soak2.txt) · [Android protocol core on the JVM](evidence/core6.txt)

**Rendering.** JDK 21, Robolectric Android 14 native graphics, software ARGB_8888 Canvas, 405 × 522 pixels. ArtworkAndroidTest.rendererDrawCost draws the original preview at Ultra, intensity and density 100, and samples 240 phases after 24 warm-ups per scene. The figures include the preview drawing, exclude composition, vsync, real input, media decoding and presentation, and vary with host load. Both p99 values exceed an 8.33 ms frame interval on this host. They cannot establish a particular device frame rate. There is no pre-Aurora equivalent for these new previews.

**Timeline.** The clock test advances 3,456,000 synthetic timestamps. It tests phase scheduling and gating, including 864,000 due draws. It cannot reveal eight hours of audio dropouts, battery drain, memory growth or thermal limits. The two encoded loops use an assigned 30 fps timebase. See [capture methodology](MOTION_ARTWORK_ENGINE.md).

**Network.** The pinned containers used an internal-only network with synthetic media. The 30-request run lasted 232,910 ms including the 8-second cadence and followed a deliberate API restart. The bytes were checked against a digest. The results include resolution and transfer of a tiny 13,921-byte MP4. They do not model a public origin or a full movie. No public provider received load. The 24-hour run remains open. See [deployment](COBALT_DEPLOYMENT.md).

## Required device gates

1. Install a baseline and the review build with identical content and settings on dedicated physical devices. Record OS, SoC, actual refresh modes, active display mode and thermal status. Record at least ten cold and warm starts of each. The baseline build duration measures compilation only.
2. Record FrameTimeline and audio underruns under static, Autumn, Ocean, imported video and reduced-motion playback with lyrics, seeking, background transitions and concurrent transfers. Capture median, p95, p99, missed deadlines and long frames separately at each actual display mode. Check for less than 1% jank and compare with the baseline.
3. Measure process PSS, GPU work, codec ownership, storage, CPU, battery and thermal changes across at least eight hours. Confirm that reduced motion, battery saver, minimized player and pressure callbacks stop or lower decorative work. Exercise memory warnings, rotation, activity recreation, decoder fallback and loss of audio focus.
4. Verify high refresh and playback stability on real hardware before increasing defaults. Compare Canvas with hardware alternatives under the same trace. No GPU comparison, 120 Hz qualification or absence of regressions is established by this report.

## Repeated measurements

The [Gradle runs](evidence/host-timings.txt) used the same test and changed host load. The broader run recorded Autumn 2.682/3.493/6.891 ms and Ocean 2.461/2.950/3.762 ms (median/p95/p99). In the later focused run, concurrent release compilation raised the observed Autumn figures to 7.871/22.013/34.975 ms and Ocean to 4.020/6.139/13.822 ms. This spread matters. In particular the loaded Autumn p95 exceeded even a 16.67 ms budget. Capture device frame deadlines before qualifying any tier.

The follow-up Lighting host recorded Autumn 2.796/7.055/22.505 ms and Ocean 2.539/4.373/23.707 ms for median/p95/p99. The same device gates apply. Frame delivery, GPU work and audio continuity were outside this host workload.

The day-long isolated backend job was started with 10,800 post-restart transfers using a fixed eight-second schedule. The fixture gives test certificates two days of validity and keeps the final interval open through the end of the 24th hour. Only the completed 30-request run is used for the latency table. The longer run needs a successful exit and the full final count to qualify.

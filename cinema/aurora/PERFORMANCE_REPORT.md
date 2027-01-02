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

## Final signed APK under CPU simulation

The [launch](evidence/launch-tinydroid.txt) and [share](evidence/share-tinydroid.txt) captures are functional smoke tests. The Android 11 compatibility layer ran inside two separate one-vCPU software-emulated Linux guests on the shared build host during compilation and signing. Each requested 120 Hz in a 360 × 720 CPU-rendered window. There was no physical display, device GPU, video or audio playback. TinyDroid's timestamps and process measurements apply only to this guest setup.

| Window | Pictures | Reported late | Work median | Work p95 | Worst |
|---|---:|---:|---:|---:|---:|
| Launch through setup capture | 71 | 69 | 453.35 ms | 5352.18 ms | 26450.53 ms |
| Subsequent five seconds on setup | 3 | 3 | 63.75 ms | 385.18 ms | 385.18 ms |

The guest missed the frame target. The launch window includes cold startup. The following five seconds were largely idle and too sparse for meaningful tail statistics. TinyDroid reported 49% CPU during that sample. Two launch-run process PSS readings were 13,934 and 14,078 KiB. In the share guest, Choreographer reported 288 skipped frames before the compatibility launcher drew, then 41 near the first MeeSave frame. PSS there was 16,770 KiB. Do not attribute the launcher's 288 skips to MeeSave or treat simulated process sizes as a measurement of Android hardware. No conclusion about sustained device FPS or memory stability follows from these readings.

## Isolated backend process sample

During the longer local test, [the lab sampler](backend/watch_lab.py) recorded [13 snapshots per service](evidence/backend-resources.csv) over 120.104 seconds at approximately ten-second intervals. All restart counters stayed at zero during this window. The Docker daemon reported similar host-wide CPU and memory figures for all services, so the table uses Linux process trees. RSS can double-count shared pages. CPU includes child time reported by Linux and is relative to one core. Each row has 12 CPU intervals. The maximum is the highest interval average, which can miss short peaks. The independent transfer client runs outside the API service tree.

| Service | Summed RSS in KiB | Median CPU | Maximum CPU |
|---|---:|---:|---:|
| api | 114,892–115,440 | 0.594% | 4.291% |
| edge | 14,648–14,648 | 0.100% | 0.200% |
| fixture | 13,324–13,452 | 0.049% | 0.100% |

The workload was a 13,921-byte synthetic video every eight seconds, with no public network and no overlapping transfer clients. The sample cannot establish long-term memory behavior, production capacity or cgroup enforcement. Keep the full-day run separate from these short measurements.

## Debug tab interactions

The [navigation run](evidence/debug-guest.txt) requested 120 Hz with CPU rendering in an offline 360 × 720 TinyDroid guest. The measured interval began on the shared Save screen and included Queue, Library, returning to Save and switching to Cobalt. Of 104 pictures, 26 were late. Work per picture was 10.13 ms median, 209.29 ms p95 and 486.40 ms maximum. Touch to next picture averaged 114.7 ms with a 251.1 ms maximum. Process PSS was 16,890 KiB after that interval and 17,418 KiB after two more trips through the tabs. This debug measurement missed the smoothness goal. The two PSS snapshots do not establish a leak or a stable plateau.

## Full-day run checkpoint

After the intentional API restart the [isolated edge snapshot](evidence/backend-in-progress.json) covered approximately 4 h 35 min. The proxy returned HTTP 200 on all 2,062 observed transfer responses, each with 13,921 bytes. It also returned 2,063 successful responses on the resolve route, which includes a health check. No container restart was reported in this window. At this load the proxy's nearest-rank p50/p95 was 11/57 ms on resolve and 3/15 ms on transfer. These two route latencies exclude client overhead and hash verification and must not be added to estimate an end-to-end percentile. Only aggregate route, duration, byte counts and status were retained. The client checks hashes during the run and prints its verified count on successful completion. This checkpoint has no final count. The full 10,800-transfer gate stays open.

The [rapid switching run](evidence/nav-stress.txt) scheduled 120 tab taps after choosing the disconnected provider. Each tap was followed by a 180 ms wait, with another six seconds at the end. Input processing added time to these waits. The measured guest interval lasted about 73 seconds. TinyDroid marked **332 of 3,080 pictures late** (10.78%). Work was 8.94 ms median, 31.02 ms p95 and 340.41 ms worst. Main-thread work averaged 13.15 ms, including 12.54 ms of painting. Mean touch-to-next-picture was 66.1 ms with a 114.9 ms maximum. PSS was 18,390 KiB before the cycles, 16,106 KiB afterward and 19,154 KiB after rotation. These figures warrant a hardware trace of painting and composition before attributing the slow frames to a particular app component. The debug CPU guest missed the target of less than one percent late frames. Neither a device refresh rate nor an improvement over the previous release is established.

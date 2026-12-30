# MeeTune performance preview · Lighting 1.0.25

This Android 10+ preview targets pauses during navigation, playback and editing. It keeps the existing app ID and player choices. The previous source revision was `d2da64f9` on `meetune/hable-studio`.

## What changed

- **Home, Search and Explore.** The first usable Home rows are delivered before optional moods and history. Later replies are tied to the active feed. The search field discards outdated results during debounce. Explore cover stacks use a separate worker pool, deduplicate requests and wait for prefetched cards to attach.
- **Library and Downloads.** Saved and pinned checks use a metadata index that changes with the backing preferences. Long grids create small windows of cards. Progress updates target the affected songs. Recycled shelves release their previous pager listeners.
- **Artwork and playback.** Cover glows reuse a bounded mask cache. The player samples ambient video on a background worker and discards stale frames after a switch. Mini-player updates coalesce, and hidden views stop unnecessary work.
- **Joi and lyrics.** Controls retain their selection and identity while settings change. The editor reuses tool panels and combines rapid preview updates. Lyrics use indexed cue lookups and reuse highlight buffers. Tests cover backward seeks and repeated timestamps.

The Android 13 and 14 navigation options retain their existing motion and battery preferences. Joi uses its own motion preference and the Android animation setting. The common MeeTube chip control can choose simpler effects on lower-powered phones.

## Scope of verification

These are local host checks with the Lighting build configuration and embedded AETHER. The [test list](android-tests.csv) uses the latest result for each class and method. The broad run selected the MeeTune unit and UI classes, the editor portion of GlassScreenStressTest, and relevant playback, lyrics and Joi tests. It did not exercise every Android screen.

The stress cases include 1,000 navigation selections, 500 artwork transport actions, 200 editor open/change/cancel cycles, 250 ordered Home deliveries, 10,000 index lookups against a 5,000-song fixture, 100,000 lyric position lookups, and 1,000 pause/resume cycles. Inputs are simulated. Media fixtures and fake callbacks do not establish live streaming availability.

On the Android 13 host fixture, the following counts are actual switch views constructed for a page. Rows with actions or choices no longer create hidden switch controls.

| Page | Previous | Preview |
| --- | ---: | ---: |
| Settings | 16 | 0 |
| Joi | 56 | 27 |
| Customization | 11 | 0 |
| Effects | 5 | 5 |

[Raw settings measurements](settings.csv) include the first pass and three repeats. Page IDs are 1, 18, 3 and 17 respectively. Creation time depends on JVM warm-up and concurrent jobs.

## Timing and the remaining editor issue

The editor **did not meet the 8.33 ms budget**. Its layout step got faster in a same-process comparison, but total software rendering time increased. The change is still a preview.

| Editor operations, 960 switches per version | Previous | Preview |
| --- | ---: | ---: |
| Median input and callback | 1.02 ms | 1.19 ms |
| Median measure and layout | 0.97 ms | 0.50 ms |
| Median software draw | 8.08 ms | 8.84 ms |
| Median complete switch | 10.59 ms | 11.01 ms |
| 95th percentile complete switch | 35.99 ms | 55.87 ms |
| Complete switches over 8.33 ms | 597 | 654 |

The [editor comparison](editor-comparison.csv) reused the same five-tab control sequence and asserted that the selected label stayed visible. The previous versions of JoiEditor, JoiAlbum, JoiArtwork and JoiToolIcon from `d2da64f9` were renamed in a temporary test source set. Both versions used the same surrounding app and Robolectric process in each experiment. Test order was old/new/new/old/new/old/old/new for runs 0–3 and reversed for 4–7. Each run switched tabs 120 times. These are pooled medians and percentiles including initial visits. Component medians do not sum to the total median.

An additional [panel experiment](panel-experiment.csv) compared keeping hidden controls attached with detaching them between visits. Across 480 switches per path, the attached variant reduced the median from 6.12 to 5.60 ms but increased the 95th percentile from 36.68 to 42.36 ms. The preview retains detached panels to limit slow outliers and keep hidden controls outside the active hierarchy.

The [separate host runs](host-timings.csv) show why these measurements require context. The previous standalone run (`before`) measured 19.26 ms per full editor change at the median. The concurrent build and suite (`after`) measured 34.97 ms, and the later isolated run (`paired`) measured 40.40 ms. All 120 complete switches exceeded 8.33 ms in each of those three runs. The editor numbers include dispatch, any requested layout and a full software bitmap draw.

For the isolated navigation rail and timeline drawing exercise, 7 of 14,400 samples exceeded 8.33 ms in the later run, compared with 9 in the baseline and 189 during the concurrent build. This advances a simulated Android clock at 120 Hz. It does not measure display presentation, video decoding or GPU composition. Robolectric logged image decoder warnings during the UI fixtures. Android device measurements are still needed.

## Test history

The broad pass completed 184 tests with one failure. The slow-inference karaoke test reached its five-second wait for a fourth worker callback during a concurrent build. Its simulated playback clock is independent of the real time the engine uses to choose retry distances. The same test passed 12 direct JUnit repetitions and the complete 10-test karaoke class passed on two reruns. The timeout and engine were unchanged. That first failure remains relevant when testing on a busy phone.

A follow-up layout test initially expected Android 14 USB output to be tappable on Android 13 and used a generic host without Library import and export. The test now verifies the disabled USB control and uses the MeeTune activity for page coverage. It checked [18 settings pages at two widths](layouts.csv), including 332 row-label measurements at 320 and 405 dp combined. Pages with custom widgets can have zero standard row labels. The final combined set has **185 distinct tests passed** after reruns, with no skips. The counts describe the selected tests, including the new layout test.

## Packaging and launch

The three [APK hashes](SHA256SUMS) cover ARM64, ARMv7 and x86-64. Checks verified version 10025, the existing Lighting certificate, Android v3 signing, ZIP alignment, native libraries, and 3,276 byte-identical non-native entries per APK against the built payload. The release resource check compared 3,020 optimized entries. The frame-reporting, profiling, distribution and sync tool suites passed 21 tests in total.

The offline TinyDroid launch ran the signed ARM64 file under single-core CPU emulation with a 120 Hz target. [The setup screen appeared](launch.png) and the test exited successfully. Its scheduler reported 81 of 81 startup pictures late and 4 of 4 late in the following sample. This exercise verified startup only. There was no GPU, network, music playback or actual high-refresh display in that VM.

## Visual checks

These Android test renders use synthetic Home data. The four dock states show the selection during a drag and a completed switch. They are static captures and provide no evidence of display refresh rate.

[Home](meetune-home.png) · [Dock selection states](meetune-dock.png)

## Reproduction

- Use the Lighting flavor with embedded AETHER and run `:mobile:testStmobileDebugUnitTest`. Select the classes from the test list. For the two timing tests, set `JOI_CAPTURES` to a writable directory and select `JoiFrameStressTest` and `GlassScreenStressTest.switchEditorPagesAndKeepActiveToolVisible`. Both use Android 14 Robolectric with native software graphics at 405 × 876. The settings tests use Android 13.
- To measure actual display timing on a connected Android 12+ phone, select its serial with `ANDROID_SERIAL` and run `bash cinema/tools/profile_lighting.sh results 45 music timeline` from the repository root. During capture, repeat the same Home scroll, search/filter changes, Library switch, seek, lyrics and editor interactions on each build with the same display mode. Check FrameTimeline for presentation gaps and missed deadlines. The target interval is 8.33 ms at 120 Hz and 11.11 ms at 90 Hz.
- No physical phone was attached here. On-device frame pacing, thermal behavior, live account streaming, Bluetooth and vendor-specific video paths remain unverified.

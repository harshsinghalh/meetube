# MeeTune animated artwork

## Scope and rollback

Aurora is opt-in in the Android mobile player. Open **Settings → Appearance → Animated Artwork**, the MeeTune customization page, or the track menu. Enable **Animate album covers** to activate the new renderer and local source policy. The track menu adds a per-track scene and a document picker. Choose **Default** to return one track to the global scene. Choose **Static** or **Reduce motion** to keep the still cover. Disable **Animate album covers** to restore the original MeeTune Canvas source choices. Reset restores defaults and retains imported videos. **Clear artwork cache** removes the private copies and their track mappings.

The changes live in `mobile/src/stmobile/java/com/newtube/mobile/ui/`. `settings/AppPages`, `meetune/MeeTuneSettings` and `meetune/MeeTuneSongMenu` open `aurora/ArtworkSettings`. The settings sheet uses the shared `GlassTheme` and `HableViews` controls. It supports Midnight, Sky and AMOLED backgrounds, accessibility headings, system text scaling, cutout and system bar insets, keyboard focus and reduced motion. Settings apply without restarting playback. All visible copy in the new sheet is currently English.

## Reference analysis

The supplied portrait clips were used only for analysis. FFmpeg decoded each frame to a 180 × 390 RGB grid for region comparisons. The table gives mean absolute channel differences between successive frames on the 0–255 scale, averaged over each region and all frames. The source recorders’ status bars, media, text and artwork are excluded from the application and the test fixtures.

| Source suffix | Frames | Last timestamp | Subject | Left environment | Title strip | Transport | Lower background mean RGB |
|---|---:|---:|---:|---:|---:|---:|---|
| 4484 | 486 | 8.09 s | 0.881 | 1.229 | 4.263 | 0.146 | 86, 59, 46 |
| 4474 | 458 | 7.65 s | 0.834 | 3.008 | 0.360 | 0.089 | 15, 28, 46 |

The portrait keeps the face near the center while leaves pass in front of the side margins. Warm rust and ochre fade into brown behind the scrolling title. In the ocean clip, a dark figure and a horizontal white structure stay stable against changing highlights. A deep blue gradient joins the water to the control area. Both examples run edge to edge, with white title text around 58% of the height, subdued artist text, progress around 66%, centered transport around 77% and volume below. The app retains the selected MeeTune layout, type, existing control callbacks, queue and lyric timing. The preview illustrations are original native drawings of a sunlit valley and a sailboat. The short recordings do not establish the duration of either underlying artwork loop.

## Rendering and handoff

* `playback/MeeTunePlayerSkin.FadeImage` draws the existing Glide cover. `aurora/AuroraArtwork` adds isolated visual layers before the existing edge mask. Classic and Joi share the same owner. Video songs and spinning records retain their own presentation. The mini-player receives its usual static cover. The lyrics and queue pages suspend the overlay.
* `ArtworkScene` samples 24 × 24 CPU-readable cover pixels using a center-crop estimate. A 16-entry LRU keyed by bitmap generation and aspect stores the classification, masks and palette. It keeps no reference to Glide’s bitmap. Blue and warm coverage determine a conservative scene choice, otherwise ambient. This heuristic can misclassify similarly coloured objects or skies. The scene menu supplies an explicit override. There is no semantic segmentation, person detector or recovered depth map.
* `ArtworkRenderer` reuses paths, paints, normalized shaders, a seeded pool of 48 leaves and up to 96 wave highlights. A 16-second periodic clock combines phase offsets, integer harmonics, wind, angular velocity, opacity envelopes and simulated depth. Leaves fade before wrapping. Large near leaves use a soft radial pass. The center has reduced leaf opacity. Water glints follow intersecting waves within blue neighborhoods outside a protected central region. The source pixels remain fixed. This effect cannot recreate arbitrary moving water from a flat picture. Imported motion artwork can provide that movement.
* Optional bass modulation uses the existing `MeeTuneEq.bands` data with smoothed attack and release. Missing or unsupported playback levels give zero modulation. The renderer requests no microphone or audio capture access.
* On ordinary changes, `AuroraArtwork` can dissolve the previous bounded 512-pixel copy for 300 ms. Finger-driven swipes keep their gesture animation. `ArtworkWash` reuses each Joi gradient shader for an eased 360 ms handoff, skipping the blend if the foreground text colour changes. MeeTune’s own blurred ambient crossfade remains in place. The new renderer never animates playback controls. Track and clip generations invalidate obsolete callbacks.
* The existing hardware-accelerated Android View/Canvas pipeline and Media3 texture keep rendering in the player’s coordinate system. This avoids another surface, web runtime or version-specific shader language. No comparison on physical GPUs has established a fastest backend. The new renderer itself performs no pixel readback from a video surface. Existing Joi strip and Canvas ambience features have independent sampling paths.

## Local clips and privacy

A local MP4 selected with Android’s document picker takes priority, followed by a user-selected Joi content video, then the procedural still cover and the unchanged still fallback. A track’s existing Canvas-off switch prevents video artwork. While Aurora is on, the player and optional `playback/MeeTuneLockScreen` skip the legacy remote Canvas search. The lock screen can reuse an already resolved local loop. Otherwise it retains the still cover and its existing wallpaper and lyric controls. Ordinary cover images retain the app’s existing network behavior. No approved official artist motion feed has been established. Official lookups, remote motion downloads and a Wi-Fi-only switch remain unavailable. The system document picker can access cloud-backed documents if the user chooses one.

`ArtworkStore` processes an explicit content URI off the UI thread, uses a temporary file in the profile’s private cache and limits a copy to 32 MiB. The imported file needs an ISO BMFF signature and Android-readable MP4 metadata, a duration of 0.5–30 seconds and dimensions up to 1920 × 1080 or the portrait equivalent. A content digest deduplicates imports. Track preferences use hashed IDs. Imported files are rechecked against their digest before playback. A shared file stays while referenced, subject to least-recently-used eviction. The cache defaults to 128 MiB with 64, 128, 256 and 512 MiB choices. Android may evict files at any time. The picker grants are temporary and are never persisted. Per-track imports are hidden in modes that prohibit background work.

`meetune/MeeTuneCanvas.Clip.localArtwork` hands the verified file to the existing muted, audio-track-disabled, repeat-one Media3 player. Its first decoded frame fades over the still cover. A failed decode returns to the cover. No track audio is routed through the artwork player. Local files can have unsupported codecs or mismatched first and last frames. There is no promise of gapless video on every hardware decoder and no second decoder for crossfading. The app does not transcode or redistribute imported artwork.

## Scheduling and verification

`AuroraArtwork` uses Choreographer timestamps. Auto targets display-aligned steps up to 60 Hz, high up to 120 Hz and efficient up to 30 Hz. Actual rates depend on refresh, rendering work and system policy. A sustained cluster of delayed display callbacks triggers a temporary reduction. Battery saver, moderate thermal pressure and memory warnings reduce work and skip video. Critical memory, severe thermal pressure, reduced motion and system-disabled animations select static artwork. Normal playback pauses stop the clock by default. Focus loss, detachment, minimized playback, locks and hidden pages suspend decorative redraws. The player also checks `MediaWorkload.busy()` to scale decorative work down during active transfers. This policy is scoped to artwork rendering.

The host tests live under `mobile/src/test/java/com/newtube/mobile/ui/`. `aurora/ArtworkSceneTest` exercises deterministic timings, masking, colour decisions and policy. The clock test advances 3,456,000 simulated display timestamps and checks 864,000 scheduled draws. This is an arithmetic test and provides no evidence of eight hours of audio playback. `aurora/ArtworkAndroidTest` covers the settings UI, drawing, bounded stream copies and eviction. `playback/AuroraPlaybackTest` exercises the player view with a simulated transport. Set `JOI_CAPTURES` to an existing output directory for host-rendered images. Host Canvas timing measures CPU-side draw calls and excludes the display compositor, real media decode and device thermal behavior.

### Reproducing the procedural loops

For the opt-in sequence test, point `AURORA_FRAMES` at a local directory and run `ArtworkAndroidTest.deterministicRendererReturnsToFirstFrameAndHasMotion`. The test writes `autumn.argb` and `ocean.argb` as 640 × 400 big-endian ARGB. Each file has 480 original frames sampled at equally spaced phases of one 16-second loop. Allow about 984 MB of temporary disk space or create named pipes and start FFmpeg readers first. Encode without editing or audio.

```sh
for scene in autumn ocean; do
  ffmpeg -f rawvideo -pixel_format argb -video_size 640x400 -framerate 30 \
    -i "$AURORA_FRAMES/$scene.argb" -an -c:v libx264 -threads 1 -preset veryfast -qp 1 -x264-params ipratio=1.0:pbratio=1.0 \
    -pix_fmt yuv420p -movflags +faststart "aurora-$scene-renderer-test.mp4"
done
```

These deterministic fixture sequences exercise the real Android renderer on a host software Canvas. The encoded playback rate is set by the export. It measures neither device refresh rate nor app playback performance.

Before a stable release, verify physical 60, 90 and 120 Hz devices, headphones and speaker continuity, daylight and dark contrast, TalkBack, the system file picker, codec failure, corrupt imports, profile changes, process death, rotation, decoder recreation and sustained playback under thermal and download load. Capture real frame deadlines, audio underruns, CPU/GPU, memory and power measurements. Device verification and the official provider integration remain open.

### Loop boundary check

[Frame differences](evidence/loop-steps.json) compare the last frame with the first, alongside every consecutive pair. The original ARGB render outputs have a mean absolute RGB step of 0.21079 at the Autumn wrap and 0.07481 at the Ocean wrap, both below each scene's 99th percentile. An initial CRF 16 export added larger luma jumps at its first keyframe. The reviewed exports use a low constant quantizer with equal frame-type factors and the same 480 source frames. Their boundary changes of 0.30032 and 0.19279 also fall below their respective p99 step sizes of 0.39801 and 0.20062. Raw RGB and decoded grayscale are separate metrics on an 8-bit scale. This measures visual discontinuities, independent of timing or codec restarts.

With Python, NumPy, FFmpeg and ffprobe installed, run `python3 measure_loops.py` from this directory for the MP4 measurements. Pass the original test output directory as the optional first argument to compare raw RGB too. The bulky raw arrays are generated on demand.

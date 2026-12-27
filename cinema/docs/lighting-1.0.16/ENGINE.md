# MeeVision and Hable integration notes

[Source and license inventory](INVENTORY.md) · [Preview report](README.md)

## Playback coverage

The table records code connections. A connected player still needs real decoding and display verification. Original is the default on first install. The physical-device columns remain open for every row. No frame, audio or reference is sent to a new analysis service.

| Playback entry | Original / manual / adaptive | Surface and lifecycle | Protected or HDR | Evidence and remaining check |
|---|---|---|---|---|
| MeeTube watch, fullscreen, Shorts player, local and downloaded video | Connected to all three | MobilePlaybackActivity owns a persistent texture, resizes and rebinds after output switches. Vision.end releases the session. | Reject detected incompatible tracks | Java build and binding tests. Verify first activation, Shorts paging, seek, speed, ABR and HDR transitions on device |
| MeeTube mini-player and PiP | Inherit the video player | Texture handoff can pause adaptive sampling without focus. Last grade may remain. | Same track gates | Device handoff and PiP NOT RUN |
| Home inline preview | Connected | HomePreviewPlayer owns the raw Surface. Send output dimensions when size changes | Same track gates | Device scrolling and preloading NOT RUN |
| Shorts peek | Connected | ShortsPeekPlayer uses its own TextureView | Same track gates | Offscreen and fast swipe NOT RUN |
| MeeTune music video, including Joi | Connected | Main video player and skin canvas. Secondary decoration uses JoiArtwork and JoiStripLoop PlayerViews | Same track gates | Check canvas reuse and track transitions on device |
| MeeTune artwork, beat graphics, audio playback, voice, car service | Original only | No decoded video being graded | No pixel sampling | No effect on still album covers. No video pipeline should be prepared for audio |
| My OTT movies, episodes and local player intents | Connected | HostHooks.video in PlayerScreen binds Android PlayerView on create and update | Same track gates | Guest compiles. Real subtitle overlay, stream changes and background resume NOT RUN |
| My OTT hero and trailer | Connected | HostHooks.grade on the separate TextureViews | Same track gates | Decoder and scroll behavior NOT RUN |
| My OTT YouTube web player | Original only | Web iframe outside Media3 | No reads | BLOCKED by remote renderer |
| Embedded AETHER video, artist hero and onboarding | Original only | Prebuilt guest owns video instances | No reads | BLOCKED without a guest-side player bridge |
| Remote cast playback | Original only | Remote device owns the image | No reads | BLOCKED without receiver support |

## Signal and ownership

- `Vision.bind` works on the main looper. One weakly keyed session per Media3 ExoPlayer receives tracks, seeks, playback state, drops and release callbacks. Rebinding changes the sampled view. `bindRaw` additionally supplies dimensions for a Surface supplied directly to the renderer.
- The first opt-in on a selected, compatible video stops and prepares the player to satisfy Media3's effects contract. Expect a possible rebuffer or reset of a live position. Following changes use the same program. Bypass in an initialized pipeline still passes through Media3. No decoder, ABR or playback speed preference is modified.
- DRM configuration, encrypted tracks, tunneling, Dolby Vision, recognized HDR, BT.2020 and reported >8-bit tracks are excluded. Unspecified metadata is treated as SDR. Streams with wrong or changing metadata still need device checks. Never try to capture secure output. A render error can require reopening playback with Original.
- Processing assumes display-ready SDR primaries. The compiler linearizes an sRGB approximation, works in Oklab and linear RGB, protects plausible skin colors, and returns to display values. This is an artistic rendering pipeline. There is no calibrated camera input transform, professional monitor calibration or HDR mastering. The two film-named profiles use original parameter recipes. No stock or film measurements are claimed.
- `Cube` reads bounded red-fastest RGB tables with optional per-channel domains and trilinear interpolation. Tables with 2–65 samples per axis are resampled onto 17³, 33³ or 65³ grids. `VisionEffect` packs an RGBA8 texture atlas, bilinearly samples each adjacent blue slice, then interpolates between them. Clarity and sharpness are separate neighbor operations. A .cube file cannot encode these spatial operations.
- Adaptive decisions use 48 × 27 PixelCopy samples from the displayed video. That feedback can include the previous grade. Tone quantiles, clipped and saturated fractions, skin and hue estimates mix six recipes. The scene-change check resets temporal smoothing, including on entry to monochrome. The estimates describe image statistics only. No model weights ship with this feature.
- Sampling is scheduled about every 1.15 seconds during visible playback or 2.4 seconds in reduced mode. Only one copy and analysis may be outstanding per session. Generation checks reject late completions. Battery saver, thermal state and bursts of dropped frames influence the next compile. Severe thermal state bypasses color until cooling. Frame timing and power effectiveness remain unverified.
- The app-private no-backup directory holds one active versioned look, generated IDs and LUT files. Atomic replacement and a file observer allow the host and guest process to see the same setting. There is no profile per channel. A plain JSON recipe cannot reference a private file. Save a custom LUT or matched result as a .cube instead.
- Document selection uses the Android picker. Still images use a bounded sRGB proxy and a separate full-size PNG export with a device memory cap. Video matching samples frames, aggregates a single reference look and applies a fixed grade through Media3 Transformer. AVC and HEVC availability, output resolution and bitrate depend on the device encoder. The app checks exported duration, presence of video and expected audio before copying to the selected location. Keep the editor open during export.
- The editor is intentionally foreground-only. MP4 export does not promise multiple audio tracks, timed text, chapters, metadata preservation, per-shot mastering, background recovery or a bit-identical audio track. Original documents should be kept. Test with expendable files first.

## Assistant and navigation

A two-finger double tap is recognized by the active activity window. The first chord reaches the normal view dispatch path. The second release cancels the child gesture when detected. Locked playback, keyguard and PiP block opening. Private dialogs and a guest that owns its own activity window may have different dispatch paths. Accessibility services may reserve gestures.

The lens is an Android Canvas drawing using a moving light point and microphone or speech levels. The cursor only indicates activity. It cannot control other apps. Voice is off by default. The foreground wake detector uses three training examples and is experimental. Automatic recognition requires Android 12 or newer with the local speech service. Manual system speech is a separate opt-in and may use the selected provider's network. Partial words never execute commands.

The integrated Android variant uses Euthopiar's AnimatedCaptionCue, takes a first-read style snapshot and writes Hable changes into its own file. Speech partials and submitted text use that renderer. While editing, the standard text field remains visible. The navigation rim is a native overlay with touch feedback, optional continuous shimmer and system animation checks. It draws inside the control perimeter and never receives a click target.

## Reproduce checks

Use the repository's pinned embedded guest preparation and signing setup. No private signing material belongs in this tree. Build with JDK 21 and Android SDK 37. For the guest test bridge, compile mobile debug before copying the timeline renderer.

```sh
./gradlew -PembeddedOtt -PembeddedAether -PemulatorAbi -Plighting :mobile:assembleStmobileDebug
./gradlew -PembeddedOtt -PembeddedAether -PemulatorAbi -Plighting :mobile:packageStmobileRelease
./gradlew :common:testDebugUnitTest :sabr-media3:testDebugUnitTest :mobile:testStmobileDebugUnitTest
./gradlew -I cinema/tools/ott-renderer.gradle -PembeddedOtt -PembeddedAether -PemulatorAbi -Plighting :ottApp:testReleaseUnitTest
python3 cinema/tools/check.py
python3 cinema/tools/sync_test.py
python3 cinema/tools/vision-check/check.py
```

The last script uses NumPy, Mesa EGL and desktop GL dispatch to an OpenGL ES context. It compiles the production Java vectors with the resolved AndroidX archives and discards temporary files. Set MAVEN_LOCAL_REPO when using a local Maven mirror.

For a disposable emulator, build the separate harness with `bash cinema/tools/joi-check/build.sh /tmp/vision-probe`. Sign it with the matching development certificate, install it, then invoke `adb shell am instrument -w -r -e stage vision io.github.harshsinghalh.meetube.lighting.joitest/check.JoiProbe`. It uses the installed app, a calibration chart, Android accessibility actions and screen captures. The harness never ships in the playback APK.

For performance work, use `ANDROID_SERIAL=<device> bash cinema/tools/profile_lighting.sh <new-folder> 120 both timeline` on Android 12+ with FrameTimeline support. Record device, OS, GPU, refresh mode, codec, resolution and actual stream details. Capture Original, Manual and Adaptive with the same unprotected clip and starting thermal state. Repeat with the assistant active, continuous shimmer enabled and reduced motion. Compare present times, dropped frames, startup, seek, A/V drift and temperature. UI frame stats do not establish video presentation or shader GPU time. Run GPU counters separately where supported. Include sustained 24-hour playback before considering a stable release.

### Additional checks on the signed build

Use an empty throwaway Android 10+ emulator. The separate test APK seeds a local playlist, creates test documents and writes app preferences. It refuses a real device. The test fixture uses a generated tone and abstract gradient. Install the test APK with the Lighting signing certificate and run individual stages with the same instrumentation command as above, replacing `vision` with the selected stage.

* `hable-album` saves a screenshot during the command. A 45-second safety check can reject the submission if the emulator stalls. Inspect the returned `outcome` value even if shell execution succeeds.
* `hable-direct` captures Hable during the settings check first. It uses a fresh two-finger double tap for each typed command and measures gesture-to-submit time. It still checks the Joi editor's Cancel control, the settings round trip, the player state and the playback clock. The app and its safety checks stay unchanged.
* `hable-controls` checks playback separately. It still dispatches the same two-finger gesture to the real player window, then locates the focused dialog through Android WindowInspector. It enters text and clicks Go through the views. It skips screenshots and accessibility queries during the command and leaves the production session guard in place. No microphone, wake word or touch hardware is involved.
* `vision-lut` requires a fresh profile with no saved look. It replaces document picker activities with Android ActivityMonitor results pointing to new MediaStore content. The installed editor reads the .cube, saves and reloads the selection, processes an opaque 192 × 108 PNG and resets the grade. The test independently checks every RGB channel and alpha in the exported document and checks that the imported entry survives reset. The picker UI, permissions across third-party storage providers and actual film rendering require separate checks.

### Recreate the Evening sample

From the repository root with JDK 21, run the following. The generator checks the exported file against the unencoded table and resamples at the default grid. The shader check runs the same desktop comparison using this file. Defaults and existing libraries are untouched.

```sh
work=$(mktemp -d)
src=mobile/src/stmobile/java/com/newtube/mobile/ui/vision
javac -d "$work" "$src/Cube.java" "$src/Scene.java" "$src/Look.java" cinema/tools/vision-check/SampleLook.java
java -cp "$work" com.newtube.mobile.ui.vision.SampleLook "$work/Evening.cube"
python3 cinema/tools/vision-check/check.py "$work/Evening.cube"
```

### Continuous integration

The player compatibility workflow includes the Hable, MeeVision and Prism test filters. The added shell script `bash cinema/tools/vision-check/verify.sh` compiles the sample generator, checks a bundled grade and an external LUT against the GLES implementation, and builds the unsigned Android probe. Run after dependency resolution with Mesa, NumPy and FFmpeg installed. These commands passed locally. No GitHub Actions run on this branch was verified.

### Testing local clips without publishing source media

Run the clip check on two to twelve ordinary unprotected SDR files with JDK 21 and FFmpeg. This test samples the first 180 frames at a rate of one sample per 1.15 seconds. It reads only the video stream, passes the 48 × 27 RGB samples to the production adaptive logic, and builds the default 33³ table on each update. It compares Original with every sampled pixel, then checks independent playback contexts by interleaving streams in reverse order. Finally, it tries four static matching modes for every ordered pair of recordings with 17³ tables. Output consists of aggregate counters. No frames are saved.

```sh
work=$(mktemp -d)
src=mobile/src/stmobile/java/com/newtube/mobile/ui/vision
javac -d "$work" "$src/Cube.java" "$src/Scene.java" "$src/Look.java" cinema/tools/vision-check/ClipCheck.java
java -Xmx256m -cp "$work" com.newtube.mobile.ui.vision.ClipCheck reference.mp4 target.mp4
```

This is a host test with original frames as input. PixelCopy on Android may return previously graded frames. The clip check does not test that feedback, codec timing, similarity to an artistic reference, long-term thermal behavior or motion on a phone.

# My OTT in MeeTube Lighting 1.0.14

[View the Android test captures from this build](docs/lighting-1.0.14/README.md)

Tap **My OTT** in the top bar. The embedded version opens the original Euthopiar 1.9.9 Android interface. Choose **Continue as Guest** and follow the profile, region, appearance and playback setup. You can also reach My OTT from Settings or by holding the MeeTube logo.

Hold the **My OTT** shortcut for **Customize**, local videos and the optional standalone companion. You can get to the same controls through the Local videos and updates row inside Euthopiar Settings.

## Customize inside the streaming app

Open **Settings → Customize My OTT** or tap the chevron in the player action row and choose **Customize My OTT**. Swipe the section names horizontally. Search by a setting or a choice in portrait, for example “Sakura”. Choose **Save** to apply changes, **Cancel** to discard them or **Reset this section** to restore the section defaults before saving.

| Section | Controls |
| --- | --- |
| Appearance | Background, accent, sheets, blur, navigation style, labels, header, tab motion and glow |
| Effects | Home animation, where it appears, density, speed, liquid glass, progress, search, typing, history, sound and haptics |
| Posters | Size, corners, borders, titles, ratings and badges |
| Player | Caption, audio and server pins, always-visible CC shortcut, timeout, button size and shape, tooltips, time display, motion, refresh and ten main-row choices |
| Timeline | Color, thickness, playhead, buffer, tap to seek, time bubble, offset and Sakuga effects |
| Lighting | Independent edges, gradients, spread, precision, brightness, cuts, corners, sparkles, intensity, color, response, falloff and sampling |

The chevron stays outside the scrolling controls. Moving an action off the main row sends it to the expanded row. Actions still depend on the capabilities of the stream, player and device. Snow, Sakura and Stars default to Home only when enabled. **All browsing screens** extends the effect to discovery, details, search, library, downloads and profile. Playback stays clear.

The display and interaction settings belong to My OTT. It does not import preferences from MeeTube or MeeTune. Streaming pins stay in Euthopiar's DataStore. A private same-app provider accepts only changed, validated settings from the embedded process and persists them to the My OTT style store. Some options are shared with the My OTT local player. Catalog styles and dock customization target the embedded UI.

## Playback pins

1. Open the audio, captions or sources drawer during playback. Tap a row to use it now, or tap **Pin** beside the row to make it the preference for future playback. Tap **Pinned** to clear it. You can also pin captions off.
2. Open **Customize My OTT → Player** to search for a language, change either language, remove a saved server, or enable **Always show caption button**. Choose **Save**. The shortcut remains accessible when playback controls fade. It hides while locked, in picture-in-picture, or when other overlays need the space.
3. A fresh installation prefers English captions when available. **Stream default** clears the language preference. Pins are independent and apply across titles in this installation. Starting an episode resets temporary selections and reads the saved preferences together.

Pick a server from an actual stream. My OTT stores a stable provider name and subserver when available. Ephemeral URLs, unlabeled servers, cloud streams and cached files are excluded. If the preferred option is missing or unhealthy, normal fallback applies. A late preferred server does not interrupt a fallback that has already shown its first frame.

## What runs on the phone

The build compiles the public Euthopiar Compose frontend, navigation, player, local Room database, DataStore settings, downloads and catalog client. The app uses Euthopiar’s public GitHub Pages catalog. Artwork and titles depend on the service, your region and network. The welcome gallery displays the title and year when a poster fails to load. Catalog listings do not include playback rights. Only use sources and media you have permission to access.

The embedded build starts in guest mode. Private Google, Supabase, TMDB, Simkl, Trakt and subtitle credentials are absent. Account sync, private vault services and features that depend on these credentials may be unavailable. This is a public-source integration. Commercial redistribution rights and third-party service terms require separate review.

The public source runs in a dedicated Android process named `:myott`. The entry activity and both download services are private. No launcher aliases, authentication redirect handlers or installer providers are imported. A separate process isolates the player and startup code but shares the app’s Android UID and permissions. Only enable sources you trust.

## Video and effects

- In landscape, play a video in Fit mode with room on the sides. The two margins follow the content independently. Full-width video leaves no room for light.
- Hold **My OTT** and tap **Customize** to change the lights, motion, seek effects and high refresh preference. These controls apply to the built-in player. Header themes and compact layout apply to the local video screen. Reopen the player after changing settings.
- For local media, choose **Add video** and select a document. Use **All**, **Continue** and **Watched** to find it later. The document stays on your device.
- The optional standalone app can still hand a stream to MeeTube using **Cast → External players → System App Chooser → My OTT**. Confirm the host before playback. The receiver does not save third-party URLs or headers.

## Effects and captions

The long-press menu on the host shortcut remains available for local library settings and quick changes to shared effects.

- **Home animation** adds Snow, Sakura or Stars. Pull past the top of Home to refresh a catalog with a hero banner. The sound switch uses MeeTube’s short refresh effect and follows Android’s ringer mode.
- **Liquid glass** gives the player dock the same surface and touch response as its expansion arrow. The appearance settings, system version and GPU determine whether live refraction or the fallback material is used. Swipe the action row to reach additional controls on a small display.
- **Progress glow** and **Red playback line** are independent. **Animate timeline while dragging** adds a directional trail, thumb compression and release animation. Turn off **Sakuga particles** to remove sparks. Reduced motion suppresses animated timeline effects.
- **Search glow**, **Typing glow**, **Red watched line on thumbnails** and **Icons on time pills** affect the search field and viewing history. **Settings sheet** changes the Customize window the next time it opens.
- For a tighter edge light use **Light spread → Focused**. **Soft** and **Diffuse** progressively blend a larger area. In MeeTube the equivalent setting lives under **Cinema**. A video filling the screen has no side margins.
- Streaming prefers English subtitles where supported. Use **Settings → Playback → Default subtitle language** inside My OTT to choose another language, Stream default or Off. Use the captions icon to change the current track. **Local video captions** in Customize controls files and external player handoffs separately. Neither option creates subtitles for media without them.

## Updates

Version 1.0.14 is a manual preview outside the in-app channel. To check the normal channel, hold **My OTT** and choose **Customize → Check built-in My OTT updates**. This checks the most recent 30 GitHub releases for a newer Lighting 1.0.x release, including prereleases. You approve the download and Android confirms installation. The package name, signer, version and minimum SDK must match. The built-in code updates with a signed MeeTube Lighting APK. **Check companion updates** is only for the optional independent `com.euthopiar` installation. It checks the stable release channel, package, version and pinned signing certificate before opening Android’s installer. An update to either package cannot replace the other one. The two installations keep separate profiles and settings.

## Reproducing the build

Use the project JDK 21 and SDK setup from [TESTING.md](TESTING.md). The integration is opt-in so the standard builds can run independently.

```sh
python3 cinema/tools/check.py
python3 cinema/tools/sync_test.py
python3 cinema/ott/prepare.py
./gradlew :mobile:testStmobileDebugUnitTest
./gradlew --max-workers=4 -Dorg.gradle.jvmargs=-Xmx10g -Pkotlin.compiler.execution.strategy=in-process -Plighting -PembeddedOtt -PemulatorAbi -Pksp.incremental=false :ottApp:testReleaseUnitTest :mobile:assembleStmobileRelease
python3 cinema/ott/verify.py
```

For ARM devices omit `-PemulatorAbi` to build the ARM universal package. Use the x86_64 split with that flag for emulators. Both packages use the same release signer and version.

The adapter reads only the pinned [upstream commit](https://github.com/TheARCreactorGUY/Euthopiar/tree/21057f853bbbb8066ae6097751d5c221523ddc63). To build from a local Git mirror, pass `--repo /path/to/Euthopiar`. The extracted sources, bundled upstream libraries and scoped resources stay in the ignored `cinema/build/euthopiar` directory. The adapter does not execute upstream Gradle scripts or read private service keys. Review the pin, native binaries, permissions and source transformations together before changing the revision.

The sync script merges on a separate branch and stops on protected paths, conflicts or missing integration points. The workflow checks the public source and the companion signer when GitHub Actions is available. The checks do not change GitHub branch protection or merge code automatically.

### Reproducing the player captures

From the root of a prepared checkout, use the commands below to exercise the Compose controls with the host's real timeline renderer. The optional Gradle init script copies the compiled renderer into the test classpath only. The frame input comes from the included silent video. Use an empty output folder.

```sh
export JOI_CAPTURES="$PWD/cinema/build/samples"
mkdir -p "$JOI_CAPTURES/film"
ffmpeg -ss 2.5 -i cinema/src/main/res/raw/tide.mp4 -frames:v 1 "$JOI_CAPTURES/scene.png"
JOI_FILM="$JOI_CAPTURES/film" ./gradlew :mobile:testStmobileDebugUnitTest --tests '*JoiPlayerTest' --tests '*MyOttTest' --tests '*LightStripRenderTest' --rerun
./gradlew -I cinema/tools/ott-renderer.gradle --max-workers=4 -Dorg.gradle.jvmargs=-Xmx10g -Pkotlin.compiler.execution.strategy=in-process -Plighting -PembeddedOtt -PemulatorAbi -Pksp.incremental=false :ottApp:testReleaseUnitTest --rerun
ffmpeg -framerate 25 -i "$JOI_CAPTURES/dock%d.png" -an -c:v libx264 -crf 14 -pix_fmt yuv420p -movflags +faststart "$JOI_CAPTURES/controls.mp4"
ffmpeg -framerate 25 -i "$JOI_CAPTURES/film/view%d.png" -an -c:v libx264 -crf 15 -pix_fmt yuv420p -movflags +faststart "$JOI_CAPTURES/meetune.mp4"
```

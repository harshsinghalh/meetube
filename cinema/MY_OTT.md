# My OTT in MeeTube Lighting 1.0.9

[View the Android test captures from this build](docs/lighting-1.0.9/README.md)

Tap **My OTT** in the top bar. The embedded version opens the original Euthopiar 1.9.9 Android interface. Choose **Continue as Guest** and follow the profile, region, appearance and playback setup. You can also reach My OTT from Settings or by holding the MeeTube logo.

Hold the **My OTT** shortcut for **Customize**, local videos and the optional standalone companion. You can get to the same controls through the My OTT row inside Euthopiar Settings.

## What runs on the phone

The build compiles the public Euthopiar Compose frontend, navigation, player, local Room database, DataStore settings, downloads and catalog client. The app uses Euthopiar’s public GitHub Pages catalog. Artwork and titles depend on the service, your region and network. The welcome gallery displays the title and year when a poster fails to load. Catalog listings do not include playback rights. Only use sources and media you have permission to access.

The embedded build starts in guest mode. Private Google, Supabase, TMDB, Simkl, Trakt and subtitle credentials are absent. Account sync, private vault services and features that depend on these credentials may be unavailable. This is a public-source integration. Commercial redistribution rights and third-party service terms require separate review.

The public source runs in a dedicated Android process named `:myott`. The entry activity and both download services are private. No launcher aliases, authentication redirect handlers or installer providers are imported. A separate process isolates the player and startup code but shares the app’s Android UID and permissions. Only enable sources you trust.

## Video and effects

- In landscape, play a video in Fit mode with room on the sides. The two margins follow the content independently. Full-width video leaves no room for light.
- Hold **My OTT** and tap **Customize** to change the lights, motion, seek effects and high refresh preference. These controls apply to the built-in player. Header themes and compact layout apply to the local video screen. Reopen the player after changing settings.
- For local media, choose **Add video** and select a document. Use **All**, **Continue** and **Watched** to find it later. The document stays on your device.
- The optional standalone app can still hand a stream to MeeTube using **Cast → External players → System App Chooser → My OTT**. Confirm the host before playback. The receiver does not save third-party URLs or headers.

## Updates

Hold **My OTT** and choose **Customize → Check built-in My OTT updates**. This checks the most recent 30 GitHub releases for a newer Lighting 1.0.x release, including prereleases. You approve the download and Android confirms installation. The package name, signer, version and minimum SDK must match. The built-in code updates with a signed MeeTube Lighting APK. **Check companion updates** is only for the optional independent `com.euthopiar` installation. It checks the stable release channel, package, version and pinned signing certificate before opening Android’s installer. An update to either package cannot replace the other one. The two installations keep separate profiles and settings.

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

The adapter reads only the pinned [upstream commit](https://github.com/TheARCreactorGUY/Euthopiar/tree/21057f853bbbb8066ae6097751d5c221523ddc63). To build from a local Git mirror, pass `--repo /path/to/Euthopiar`. The extracted sources, bundled upstream libraries and scoped resources stay in the ignored `cinema/build/euthopiar` directory. The adapter does not execute upstream Gradle scripts or read private service keys. Review the pin, native binaries, permissions and source transformations together before changing the revision.

The sync script merges on a separate branch and stops on protected paths, conflicts or missing integration points. The workflow checks the public source and the companion signer when GitHub Actions is available. The checks do not change GitHub branch protection or merge code automatically.

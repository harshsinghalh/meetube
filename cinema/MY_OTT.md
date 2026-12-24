# My OTT in MeeTube Lighting

Open **My OTT** in the top bar. If the shortcut is hidden, hold the MeeTube logo and choose **My OTT**, or open **Settings → My OTT**. Tapping the logo still opens MeeTune.

<img src="docs/my-ott-ember.png" alt="My OTT home in Ember with an empty library" width="290"> <img src="docs/my-ott-lagoon.png" alt="Compact Lagoon theme with an example video in progress" width="229">

Android host-test renders of the actual views, using an empty library and a test entry on the compact screen.

## Euthopiar

1. On Android 8 or later, tap **Get Euthopiar**. Review the size, confirm the download and follow Android's installer. If prompted, allow installation from this source only if you trust it.
2. Tap **Open Euthopiar** to use the official companion. Sign in, browse and manage your watchlist there. Euthopiar owns its catalog, plug-ins, accounts and sync.
3. To send a compatible stream to MeeTube, use **Cast → External players → System App Chooser → My OTT** in Euthopiar. Confirm the host before playback. The name in Android's chooser may include MeeTube Lighting. Return with Back.
4. In landscape, the side lights fill the gaps when the picture is narrower than the screen. Use **My OTT → Customize** for each side, strength, response, colour, falloff, automatic brightness, scene cuts, diffusion, sampling and sparkle. Turn off **Side lighting** to keep black margins.

The native player accepts HTTP(S) video, HLS and DASH intents. It accepts the user agent, origin and referrer headers only. For DRM, cookies, special authorization or an expired link, use the original player. Live connections, device decoders and Android audio focus can affect playback. MeeTube does not persist these stream addresses or send watch progress back to Euthopiar. It cannot change effects in another app's player.

## Videos on this phone

Choose **Add video** and pick a video in Android's document picker. Use **All**, **Continue** and **Watched** to find it. Progress is recorded when leaving playback. The options menu restarts a video or removes it from My OTT. Removing a library entry leaves the file on the device. If a file moves, add it again.

Choose one of six landscape themes, a compact header, a black background or wind particles in **Customize**. The Sakuga controls cover play, pause, seek, particles and lettering. Motion follows the system animation setting. The high refresh option requests a display mode and does not convert video frame rates. Battery, thermal, device and WebView constraints can limit effects. Resetting appearance preserves your video list.

## Updates and integration checks

Use **Check for updates** to query the [official stable release channel](https://github.com/TheARCreactorGUY/Euthopiar/releases/latest). My OTT requires the official project, a matching asset name and version, an acceptable size and SDK, the package `com.euthopiar` and the pinned release certificate. The checked [v1.9.9 contract](https://github.com/TheARCreactorGUY/Euthopiar/blob/21057f853bbbb8066ae6097751d5c221523ddc63/app/src/main/java/com/euthopiar/ui/player/ExternalPlaybackHelper.kt) uses a certificate whose subject is Android Debug. Its SHA-256 fingerprint is `c6f1c6d87dad2f044c286d4c4e54a62268964838507ce4e20cf46eb75df1d376`. The pin identifies that release's signer. It does not audit third-party code.

An existing installation must match the certificate and have a lower Android version code. The system installer handles approval and final signature verification. Changes to the signer, filename, version format or external playback contract require review. No updater runs silently. This path cannot install MeeTube updates. Euthopiar can also update independently. The MeeTube Lighting APK needs its own signed upgrade.

My OTT is part of the Android flavor. Its local preferences are `myott_style` and `myott_library`. No copy of the companion APK or its code is merged into the build. The only public My OTT activity accepts network video intents with a confirmation screen.

Run these checks before merging upstream changes.

```sh
python3 cinema/tools/check.py
python3 cinema/tools/sync_test.py
python3 cinema/tools/check_euthopiar.py
./gradlew :mobile:testStmobileDebugUnitTest
```

The fork's sync script creates a separate merge branch and stops on conflicts, changes to protected paths or missing connections. The existing Cinema workflow uses these checks on pull requests to main when Actions is available. They do not enforce repository branch protection. For the positive certificate fixture, export the DER certificate from the verified upstream APK and set MYOTT_PUBLIC_DER to its path before running tests. No private key is needed for host tests.

The My OTT compatibility workflow checks the public package identity, launcher, SDK and certificate on feature branch pushes, on manual runs and weekly once the workflow is on the default branch. It never installs or merges a downloaded file. The local checker accepts an APK path as an alternative to checking the latest release with GitHub CLI. A change in an upstream contract needs a human review.

## Lighting 1.0.8 verification

The Android host suite passed 1,112 tests with no skips, including seven My OTT and 20 Joi cases. My OTT coverage includes 500 document updates, six themes across Android 11 and 14, stream input checks, signing and rollback decisions, separate preferences and a reset that preserves the library. The compatibility checker also verified the downloaded Euthopiar 1.9.9 APK. Five local Git sync fixtures passed. The bundled Sakuga effects completed 500 rapid seeks in each of two headless Canvas configurations.

These are host tests. They do not establish hardware frame delivery, playback with a live Euthopiar account or the installation result on a particular phone.

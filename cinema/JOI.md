# Joi in MeeTune

[Download MeeTube Lighting 1.0.6](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.6-1/MeeTube-Lighting-1.0.6.apk) · [Checksum](https://github.com/harshsinghalh/meetube/blob/lighting-apk-1.0.6-1/SHA256SUMS)

Install over **MeeTube Lighting 1.0.5** to keep its settings and phone library. Android treats MeeTube Cinema as a separate app. The Lighting build has in-app updates disabled.

## Listen and customize

1. Tap the logo on MeeTube Home to open MeeTune. Open an album or a playlist with songs. Swipe up or tap the artwork to see its tracks.
2. Hold the artwork to choose an image or a silent video from the Android document picker. The app remembers the selected file for that album or playlist. Choose **Use the original artwork** to undo it.
3. Play a track. Tap the lyrics button, then tap a timed line to jump to it. The list button opens the queue. Tap the right-hand time to switch between total and remaining time.
4. In MeeTune, open **Settings → Customizations → Joi**. You can also reach **Customize Joi** from the album menu. Turn off **Joi interface** to restore the original layout. **Reset Joi settings** keeps your artwork and other MeeTune preferences.

| Area | Choices |
| --- | --- |
| Album | Full-width or rounded cover, crop focus, three detail strip designs or none, three widths, motion, speed, video, title, chips and credits |
| Navigation | Music and Library shortcuts, floating dock, scrolling labels, long-press Home for Explore |
| Now Playing | Portrait controls, shared album artwork, audio details, output, favourite and playlist buttons, shuffle, repeat, lyric size |
| Appearance | Four typefaces, cover-based colour or five fixed colours, three glass opacities, high contrast and haptics |

The album star pins a page in the phone library. The song star uses MeeTune's favourite action. The plus button in Now Playing opens the existing playlist picker. If supported by the account, the album plus saves to the music service. Signed-out saves stay on the phone.

The portrait layout uses the current track, its actual audio format, available timed lyrics and existing playback session. The source service determines which metadata and motion covers are available. The artwork strip crops the selected image or poster. No reference recordings, third-party album art or simulated lossless badges ship with this feature. Landscape, the queue and full-screen lyrics retain MeeTune's existing layouts.

## Build and test

Run from the repository root with JDK 21 and the Android SDK configured as described in [TESTING.md](TESTING.md).

```sh
./gradlew :mobile:testStmobileDebugUnitTest
./gradlew -Plighting -PemulatorAbi :mobile:assembleStmobileRelease
```

The universal release includes ARM64, ARMv7 and x86-64. Sign with the original Lighting certificate to install it over an earlier Lighting build. Keep the keystore outside the repository.

The Robolectric tests use native graphics with generated sample images. They exercise the real album, dock, mini-player and player views with a controlled playback clock. They check 10,000 colour samples, 500 player layouts, 280 album layouts, 30 dock changes per Android version, 100 phone-playlist layout switches, lyric seeking, queue navigation, preferences and artwork fallback switches. These checks do not exercise physical audio hardware or a streaming account.

For a separate emulator check, run `bash cinema/tools/joi-check/build.sh /path/to/empty-folder` with FFmpeg and build-tools 36 installed. Sign `tests-unsigned.apk` with the same certificate as the app. On a disposable API 30 or 34 emulator, run [run.sh](tools/joi-check/run.sh) from a folder containing `old.apk` (Lighting 1.0.5), `new.apk` (1.0.6) and `tests.apk`. The check changes the emulator's display settings, installs the upgrade, adds a temporary offline playlist, checks the audio clock, exercises play, pause, lyrics and minimization, and saves screenshots in `results`. It requires an empty library.

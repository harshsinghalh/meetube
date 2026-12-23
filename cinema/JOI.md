# Joi in MeeTune

[Download MeeTube Lighting 1.0.7](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.7-1/MeeTube-Lighting-1.0.7.apk) · [Alternate download](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.7-1/MeeTube-Lighting-1.0.7.apk) · [SHA-256](https://github.com/harshsinghalh/meetube/blob/lighting-apk-1.0.7-1/SHA256SUMS)

Install over **MeeTube Lighting** to keep your settings and phone playlists. Android treats MeeTube Cinema as a separate app. The Lighting build has in-app updates disabled.

## Play a song

1. Open **MeeTube Lighting**, tap the MeeTube logo and enter MeeTune.
2. In portrait, play a song from Home, Search, Library or a playlist. The default screen shows the artwork, detail strip, playback controls and a mini-player. A song can open this way even when the service has no album page for it.
3. Tap the bottom song title, detail strip or **Music** for the full transport. Tap the down arrow to return to the artwork. Hold the arrow to minimize playback. A swipe down minimizes the player into MeeTune.
4. Tap the lyrics icon for lyrics. A tap on a timed line seeks to it. The list button opens Up next. Tap the right-hand time to switch between remaining and total time. In landscape the transport sits beside the art or list.
5. The artwork screen has its own shortcuts. Swipe horizontally on the mini-player for another track or hold it for the queue. Hold the detail strip to customize Joi. Hold Home to open Explore.

Choosing a new song from a list opens your preferred starting screen. Track advances preserve the screen you are on. Video songs use the transport with their video. Ordinary MeeTube videos keep their watch page.

## Change the look

Open **MeeTune → Settings → Customizations → Joi**, use the sliders button in the floating navigation or open **Customize Joi** from the player's menu. Choose one of five artwork presets or mix your own settings. A preset changes the starting layout, colours, strip and controls. It preserves custom files, text size, contrast and motion preferences.

**If you still see the classic player**, check Android App info for **MeeTube Lighting 1.0.7**. In the player's menu choose **Player appearance → Open songs in → Joi artwork**. This also re-enables Joi if you switched it off earlier. Alternatively, enable **Joi interface** and **Now Playing** in Joi settings and choose **Open songs in → Artwork and mini-player**. Start a song from a list in portrait.

| Area | Choices |
| --- | --- |
| Album | Edge-to-edge or rounded cover, crop, animated strip, strip width, motion, speed, video, title, chips, credits and initials |
| Navigation | Music and Library shortcuts, floating dock, glass navigation on the main tabs, scrolling labels |
| Playback | Default opening screen, mini-player progress and swipes, cover taps, artwork shape, fade, transport size, shared album art, audio details, output, favourites, playlist action and playback modes |
| Lyrics | Size, typeface including pixel lettering, space between lines |
| Appearance | Interface typeface, automatic or fixed colours, glass opacity, high contrast and haptics |

Hold an album or playlist cover to choose a photo, silent video loop or separate strip image with the Android document picker. Restore the cover and strip individually from the same menu. **Reset Joi settings** preserves these files and other MeeTune settings. Switch off **Joi interface** to restore the original layout.

The album star pins a page on the phone. The song star uses the existing favourite action. The plus button opens the playlist picker. A check on the song means it belongs to a phone playlist. The button still opens the picker. Remote playlist membership is not inferred.

Playback uses the current track, actual audio format, available lyrics and existing audio session. Art, metadata, timed words and motion covers depend on the source. Custom files must remain accessible. The app does not include the reference recordings, their artwork or simulated audio quality labels.

## Build and test

Run from the repository root with JDK 21 and the Android SDK configured as described in [TESTING.md](TESTING.md).

```sh
./gradlew :mobile:testStmobileDebugUnitTest
./gradlew -Plighting -PemulatorAbi :mobile:assembleStmobileRelease
```

The universal release includes ARM64, ARMv7 and x86-64. Sign with the original Lighting certificate to install over an earlier Lighting build. Keep the keystore outside the repository.

The 1.0.7 host run passed all 1,100 tests, including 15 Joi tests, with no skips. The selection test calls the real MeeTune list handler with local songs from each tab and a phone playlist, intercepting playback at the presenter boundary. The transition test opens and closes the lyrics or queue screen 100 times on a high-density phone layout. The landscape test checks the control position on the first layout pass.

The Robolectric tests use Android native graphics and a controlled playback clock. They cover the artwork screen with and without an album, the landscape player, timed lyric seeking, the queue, the floating dock, playlist membership, classic mode and presets. Stress cases include 10,000 palette samples, 1,000 opening-screen layouts across API 30 and 34, 500 transport layouts, 280 album layouts and 100 phone-playlist layout changes. These checks do not exercise physical audio hardware or a streaming account.

For a separate installed-app check, run `bash cinema/tools/joi-check/build.sh /path/to/empty-folder` with FFmpeg and Android build-tools 36 installed. Sign `tests-unsigned.apk` with the app certificate. On a disposable API 30 or 34 emulator, run [run.sh](tools/joi-check/run.sh) from a folder containing `old.apk` (Lighting 1.0.6), `new.apk` (1.0.7) and `tests.apk`. The check changes the emulator display settings, installs the upgrade, adds a temporary offline playlist, verifies the audio clock and exercises the artwork, play, pause, lyrics, queue and minimization controls. It saves screenshots in `results` and requires an empty library.

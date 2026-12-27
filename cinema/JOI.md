# Joi in MeeTune

[Download MeeTube Lighting 1.0.14](https://github.com/harshsinghalh/meetube/raw/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14.apk) · [Alternate download](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14.apk) · [SHA-256](https://github.com/harshsinghalh/meetube/blob/lighting-apk-1.0.14-1/SHA256SUMS)

Install over **MeeTube Lighting** to keep your settings and phone playlists. Android treats MeeTube Cinema as a separate app. Lighting itself updates by installing a signed APK. [My OTT](MY_OTT.md) has a separate Euthopiar companion updater.

## Edit an album or playlist

Open a collection and tap **Joi editor**. Swipe the lower row to reach all tools. Hold the heading to compare your draft with the saved version. For colors, use **Automatic** on an individual role or **More → Automatic palette and motion** to keep custom roles and refresh the rest. Choose **Done** to keep this collection’s changes. See [the editor guide](docs/lighting-1.0.14/JOI.md) and [installed screenshots](docs/lighting-1.0.14/README.md).

## Play a song

1. Open **MeeTube Lighting**, tap the MeeTube logo and enter MeeTune.
2. In portrait, play a song from Home, Search, Library or a playlist. The default screen shows the artwork, detail strip, playback controls and a mini-player. A song can open this way even when the service has no album page for it.
3. Tap the bottom song title, detail strip or **Music** for the full transport. Tap the down arrow to return to the artwork. Hold the arrow to minimize playback. A swipe down minimizes the player into MeeTune.
4. Tap the lyrics icon for lyrics. A tap on a timed line seeks to it. The list button opens Up next. Tap the right-hand time to switch between remaining and total time. In landscape the transport sits beside the art or list.
5. The artwork screen has its own shortcuts. Swipe horizontally on the mini-player for another track or hold it for the queue. Hold the detail strip to customize Joi. Hold Home and tap a destination or slide to Home, Library or Search and release. Choose Explore as the alternate hold action in settings.

Choosing a new song from a list opens your preferred starting screen. Track advances preserve the screen you are on. Video songs can show both the video and the reactive strip in portrait. Tap the strip to open the transport. Ordinary MeeTube videos keep their watch page.

## Change the look

Open **MeeTune → Settings → Customizations → Joi**, use the sliders button in the floating navigation or open **Customize Joi** from the player's menu. Choose one of five artwork presets or mix your own settings. A preset changes the starting layout, colours, strip and controls. It preserves custom files, text size, contrast and motion preferences.

**If you still see the classic player**, check Android App info for **MeeTube Lighting 1.0.14**. In the player's menu choose **Player appearance → Open songs in → Joi artwork**. This also re-enables Joi if you switched it off earlier. Alternatively, enable **Joi interface** and **Now Playing** in Joi settings and choose **Open songs in → Artwork and mini-player**. Start a song from a list in portrait.

| Area | Choices |
| --- | --- |
| Album | Edge-to-edge or rounded cover, crop, animated strip, strip width, motion, speed, video, title, chips, credits and initials |
| Navigation | Music and Library shortcuts, floating dock, glass navigation on the main tabs, scrolling labels |
| Playback | Default opening screen, mini-player progress and swipes, cover taps, artwork shape, fade, transport size, shared album art, audio details, output, favourites, playlist action and playback modes |
| Lyrics | Size, typeface including pixel lettering, space between lines |
| Appearance | Interface typeface, automatic or fixed colours, glass opacity, high contrast and haptics |

Hold an album or playlist cover to choose a photo, silent video loop or separate strip photo or silent video with the Android document picker. Choose a default for every song in Joi settings. An album override takes priority. Restore the cover and strip individually from the same menu. **Reset Joi settings** preserves these files and other MeeTune settings. Switch off **Joi interface** to restore the original layout.

The album star pins a page on the phone. The song star uses the existing favourite action. The plus button opens the playlist picker. A check on the song means it belongs to a phone playlist. The button still opens the picker. Remote playlist membership is not inferred.

Playback uses the current track, actual audio format, available lyrics and existing audio session. Art, metadata, timed words and motion covers depend on the source. Custom files must remain accessible. The app does not include the reference recordings, their artwork or simulated audio quality labels.

## Artwork strip and navigation

In the portrait artwork player select **Strip effects → Cinematic**, enable **Animate artwork**, then choose **Cinematic source → Playing video, then cover**. Use **Play video song** for a song with video. MeeTune samples the video already playing or an active moving canvas. An audio-only stream uses its cover. This feature never fetches a second video. A strip photo or silent clip you picked takes priority. Choose **Original ink sequence** to bring back the illustrated sequence from 1.0.10.

| Setting | What changes |
| --- | --- |
| Subject cutout | People and illustrations, people only, or just the scenery |
| Subject framing | Eyes and face, portrait or upper body |
| Behind the subject | Moving scene colors, a darker moving scene or midnight |
| Video sampling | Up to 5, 10 or 16 analyses a second. Rendering runs separately on Android's animation clock. |

Lighting includes Google's ML Kit selfie segmentation model and uses Android face landmarks when available. The illustration fallback looks for a connected silhouette and paired eye details. It works best with clear, contrasting art. Small faces, groups, profiles and detailed backgrounds can produce an imperfect crop. When detection fails, the scene pans inside the strip. Set **Scenery only** to skip both detectors, or **Cover only** to avoid video sampling.

The player keeps a small frame in memory, never saves or uploads it, and skips secure windows. It ignores late results after a track change, stops following video on pause and releases the detector when the strip is hidden. Android reduced motion and the power or thermal limits at player creation can disable the effect. Album pages retain their independent hand-drawn sequence.


Slide along the Home, Library and Search buttons, then release over a destination. The same gesture works between Music and Library. A long press on Home still opens the chooser. Release over the highlighted item, or lift in place and tap the menu.

## Smoothness on your phone

Use **MeeTune → Settings → Customizations → Joi** to change the strip effect (Cinematic, Ink portraits, Split panels, Prism, Speed lines, Halo or Off), strip sound (Android touch, Soft pop, Bell or off), motion, panel transitions (Quick, Balanced, Relaxed or Instant) and high refresh request. The animated artwork uses the display clock. A compatible screen can refresh at 120 Hz. Actual frame delivery depends on the device and its power mode.

Start a track in portrait. Choose **More options → Check Joi smoothness → Start** from the artwork or controls screen. Leave the phone untouched for about 22 seconds. The app samples six seconds of artwork and then switches among the real panels 15 times. A tap cancels. Use **Copy report** to share the result if desired. The report counts Android window frame callbacks, time to render 95% of measured frames, missing callback samples and, on Android 12 or later, missed deadlines when available. It does not measure physical screen presentation. No song titles or account details are captured.

## Build and test

Run from the repository root with JDK 21 and the Android SDK configured as described in [TESTING.md](TESTING.md).

```sh
./gradlew :mobile:testStmobileDebugUnitTest
```

Use the [integrated build instructions](aether/README.md) to include both AETHER and My OTT.

Choose the separate ARM64 or ARMv7 APK for Android 10 or newer. Use the [x86-64 APK](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.14-1/MeeTube-Lighting-1.0.14-x86_64.apk) on Intel emulators. Sign with the original Lighting certificate to install over an earlier Lighting build. Keep the keystore outside the repository.

The selection test calls the real MeeTune list handler with local songs from each tab and a phone playlist, intercepting playback at the presenter boundary. The transition test opens and closes the lyrics or queue screen 100 times on a high-density phone layout. The landscape test checks the control position on the first layout pass.

The Robolectric tests use Android native graphics and a controlled playback clock. They cover the artwork screen with and without an album, the landscape player, timed lyric seeking, the queue, the floating dock, playlist membership, classic mode and presets. Stress cases include 10,000 palette samples, 1,000 opening-screen layouts across API 30 and 34, 500 transport layouts, 280 album layouts and 100 phone-playlist layout changes. These checks do not exercise physical audio hardware or a streaming account.

For a separate installed-app check, run `bash cinema/tools/joi-check/build.sh /path/to/empty-folder` with FFmpeg and Android build-tools 36 installed. Sign `tests-unsigned.apk` with the app certificate. On a disposable API 30 or 34 emulator, run [run.sh](tools/joi-check/run.sh) from a folder containing `old.apk` (Lighting 1.0.13), `new.apk` (1.0.14) and `tests.apk`. The check changes the emulator display settings, installs the upgrade, adds a temporary offline playlist, verifies the audio clock and exercises the artwork, play, pause, lyrics, queue and minimization controls. It saves screenshots in `results` and requires an empty library.

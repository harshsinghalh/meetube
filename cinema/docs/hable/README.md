# Hable · Lighting 1.0.20 preview

[Universe, glass input and test results](universe/README.md) · [Joyride sign-in and controls](../../joyride/README.md)

The offline visualizer below covers the preceding release. Use the new guide for current Android and desktop behavior.

# Hable · Lighting 1.0.19 preview

[Download the offline visualizer](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/heads/meetune/hable-studio/cinema/docs/hable/Hable-Studio.zip) · [HTML](index.html) · [File checksums](SHA256SUMS) · [Wake test results](wake.csv)

## Turn on “Hey Habble” in Android

1. Open **Settings → Hable** or hold the small glass orb in the player. A single tap opens the assistant. You can also double-tap the screen with two fingers.
2. Enable **Voice commands**, allow microphone access and record **Hey Habble** three times. Use the same natural rhythm you plan to use later. An older recording of “Hable” alone still works for that phrase. Record all three examples again to change it.
3. Turn on **Listen for Hey Habble**. Say the two words together, pause, and wait for **Listening** before giving a command. Try “pause”, “go back ten seconds” or “show English captions”.
4. To keep listening after pressing Home, enable **Listen outside MeeTube** and allow notifications. Open **Allow display over other apps** to see the orb above the launcher. Without that permission, a match posts a notification you can tap. Some apps and phone manufacturers suppress overlays.
5. Use **Stop listening** in the notification to disarm wake detection. **Forget voice examples** also removes the saved voice features. Background mode uses battery and keeps Android’s microphone indicator visible while listening. It pauses while locked and does not start at boot. Removing the app from Recents or force-stopping it ends the current service. Open the app again to start a new permitted session.

Automatic commands require an available Android 12+ on-device speech recognizer and a compatible language pack. A manually invoked command can use the system speech provider if you allow that separately. Typing and the player buttons work without voice enrollment. See [voice privacy](../../../PRIVACY.md).

The quick button uses the existing Hable command handler inside Lighting. It does not require an external assistant or authorize device-wide automation. The Home overlay handles transport commands for the same active docked MeeTube player. Tap it to open app controls for other actions. On a supported player, commands use that player’s own session. The buttons cover MeeTube video, MeeTune’s native and Joi players, embedded My OTT and its local file player. The third-party AETHER interface, Shorts and collapsed mini-player retain their existing controls.

## Android appearance

Choose **Halo**, **Cosmos** or **Liquid**, then pick a palette and size. **Voice edge light** controls the four fading edge gradients. **Animate while active** and the Android animation setting govern motion. The screen center stays clear. Portrait height is adjustable. The landscape center of the orb is at 80% of the available height.

These are native view renders from the Robolectric graphics tests. The player fixture uses a solid background and placeholder title.

![Native designs in Aurora, Ember and Silver](screens/hable-designs.png)

| Appearance | Typed input | Landscape |
|---|---|---|
| <img src="screens/hable-settings-405.png" alt="Hable settings" width="196"> | <img src="screens/hable-portrait.png" alt="Hable over a dark background" width="196"> | <img src="screens/hable-landscape.png" alt="Hable in landscape" width="420"><br><img src="screens/joiLandscape.png" alt="Joi with Hable in the top right" width="420"> |

## Offline HTML

Unzip the download and open **index.html** in a modern browser. The larger art is for inspecting the animation. Android renders its own compact controls. The HTML includes Figtree under the OFL and Three.js r160 under MIT, with both licenses embedded.

![Hable voice studio](screens/studio.png)

- Swipe the selector or use arrow keys. Drag the round designs to rotate them. Tap the orb or **Preview** for a 12-second visual sample.
- **Use microphone** drives a local sound level meter for up to a minute. The browser may require a secure origin. It does not run Android commands, save audio, or send audio over the network.
- For the interactive universe, select **Cosmos → Explore**. Rotate, pinch or scroll, choose one of nine destinations, or use keys 1–9. Reset with 0 and exit with Escape. This view requires WebGL 2.
- Open the sliders to switch palettes, change the size, toggle motion or hide the landscape. Preferences stay in the current browser when local storage is available.

[See a selected destination in Cosmos](screens/explorer.png)

## Verification

[All 51 targeted Android host tests passed](android-tests.csv) with zero skipped cases. This includes 48 Hable and Joi tests and three My OTT tests. Two Android API levels exercise the notification permission rules. A simulated AudioRecord supplies the detector with partial buffers, including a pause between words. The test checks that the service opens the overlay when permitted, sends a notification otherwise, and releases the microphone and both surfaces on return to the app. A separate case exercises 100 foreground and background handoffs.

The first combined My OTT run failed during the top bar exit and the dock transition. All 64 captured dock frames were identical. The dock passed in isolation. The top bar test now advances the same 460 ms of virtual time in 20 ms steps. Each screen uses its own Compose test worker. The combined run produced 102 distinct images in 120 frame captures. It checks the assistant alongside PiP, casting and lock controls, removal when hidden, locked or scrubbing, and 1,200 synthetic pointer updates through the scrubber. These are simulated inputs and renders.

![My OTT expanded dock and moving seek thumb](screens/ott-scrub.png)

All 11 local upstream merge and conflict scenarios passed, including the protected Hable and My OTT files. Eight additional tests cover the frame statistics parser and profiling command using fixed inputs. To exercise those tools on a connected Android 12+ device that supports FrameTimeline, select it using `ANDROID_SERIAL`, start an active Hable session and run `HABLE_MODE=active bash cinema/tools/profile_lighting.sh hable-run 45 hable timeline`. Repeat with the `hable-myott` scope and a fresh output directory while using My OTT.


The [browser checks](browser.txt) exercise pointer and keyboard input, permission denial, a simulated microphone, track cleanup, state restoration, 120 rapid switches and 18 layouts. Run `node cinema/docs/hable/studio.test.cjs` with Playwright installed. Set `CHROMIUM` if Chromium is outside /usr/bin. A switch count is not a frame rate.

The [wake matrix](wake.csv) uses synthetic 16 kHz audio. Each voice has three enrollment examples, three additional wake attempts and 26 other phrases per noise level. Noise is seeded Gaussian noise measured in 16-bit sample units. Each sample is scored using the Android segmenter and matcher. These repeated synthetic inputs cannot predict an individual’s results, environmental false wakes per hour or phone microphone behavior.

| Engine | Wake matches | Other phrases that triggered |
|---|---:|---:|
| Flite | 46 / 48 | 0 / 416 |
| eSpeak NG | 46 / 48 | 0 / 416 |

On Flite, 25 of 36 positive inputs passed initially at noise levels 0, 30 and 100. After trimming faint endpoints and weighting low-energy frames, all 36 passed. Adding level 135 exposed two misses in the Kal voice. A separate eSpeak NG run using different speaking rates, pitch and distractors missed the slow US voice at levels 100 and 135. The threshold stayed unchanged.

Run from the repository root with JDK 21 and FFmpeg with libflite. The second test also requires Python with espeakng-loader 0.2.4, NumPy and SciPy.

```sh
dest=$(mktemp -d)
bash cinema/tools/hable-check/wake.sh "$dest/flite" hey >"$dest/flite.txt"
python3 cinema/tools/hable-check/independent.py "$dest/other"
(cd "$dest/other" && HABLE_TEST_MODE=hey java -cp ../flite com.newtube.mobile.ui.hable.WakeCheck us uk scot alto) >"$dest/other.txt"
awk '$4!=$5' "$dest/flite.txt" "$dest/other.txt"
```

### Still needs a physical phone

Check the microphone, OS notification and overlay permissions, real wake accuracy during media playback, battery use and response timing after moving between MeeTube, My OTT, the launcher and other apps. Verify that calls, locking the screen and pressing Stop release the microphone. On a 120 Hz display, collect FrameTimeline and SurfaceFlinger data while switching players and speaking. No physical-device or 120 FPS result is claimed.

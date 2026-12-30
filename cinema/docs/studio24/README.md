# Lighting 1.0.24 verification

This preview targets Android 10 and later. Joyride requires an ARM phone on Android 13 or later and an eligible signed-in account. The source branch is `meetune/hable-studio`.

## Music

Open **MeeTune → Settings → Joi editor** for defaults or choose **Joi editor** from an album or playlist menu for a single design. The preview supports portrait and split layouts. Hold the title to compare, release to return to the draft, then use **Done** to save. **Cancel** discards changes. The overflow menu contains automatic styling, looks, appearance, presets, scope and reset. In **Fonts**, choose **Lyrics** for a shortcut to the shared studio.

**Lyrics studio** is available in Settings and from the lyrics controls. Classic preserves the host font and animation choices. Verse supports scrolling and tap-to-seek. Stars and Line animate time-coded lyrics. A plain-text song stays in Classic. The display controls adapt to each renderer. Word sync needs word timing data. Turning on **Link with AETHER** shares the renderer and Latin-letter preferences and uses the studio look inside AETHER. Choosing Classic unlinks playback. The song clock, queue, credentials and provider selection remain with the current player.

## My OTT

The progress track and rolling time display subscribe separately to position. Controls use glass surfaces with optional live video blur. Keep **Live video blur behind controls** off on phones where sampling video affects responsiveness.

**Audio & dubs** inspects stream metadata for the title or selected episode, with an option to disable the check in My OTT settings. It uses declared audio tracks, excluding subtitle languages. A language tag does not establish that a voice is original or dubbed. The card can miss tracks when tags are absent, the file index is outside the initial range, an origin requires a redirect or login, or the provider returns late. A refresh rechecks the provider list and respects short-lived probe results.

Only public HTTPS targets on port 443 are eligible for metadata probes. The client limits simultaneous probes to three, bounds reads to 64 KiB per response, checks a same-origin HLS child when applicable, and cancels work on navigation. Results are kept in memory, keyed by URL and headers. A successful check lasts 45 seconds, a rejection 8 seconds, and an inconclusive result 3 seconds. Playback evidence takes priority. The picker hides failures and initially excludes unconfirmed sources. **Show unchecked sources** lets you include options that require playback to verify. No probe guarantees future playback.

## Joyride

The reported failure on build 10023 was a single text event after HTTP 201 and channel opening. It reached the schema handler before session confirmation. The older report did not retain the field or validation code. The new protocol handler attaches to the answer before WebRTC can deliver the first packet. It reports allowlisted validation codes and field names only. It rejects mismatched IDs, and a typed task requires the matching receipt before screen capture. Tasks stay in memory for one attempt. Android sharing consent is required for every session.

If the provider rejects a field, open **Joyride → More options → Use basic Android request** and start again. This is a manual compatibility test. It omits drawing, preview, keyboard, command-extension and reasoning preferences while retaining Android platform identity, transport binding and freshness checks. **Use full Android request** restores those capabilities. A platform denial or account restriction requires provider support. No automatic retry with another identity occurs.

**Local Habble** returns to the originating Lighting screen for local input without sending a remote task. Try **Open lyrics studio**, **Show lyrics**, **Open AETHER**, or playback commands. A Joyride or Skydive prefix still uses the local command grammar. A remote session requires explicit action.

## Measurements and limits

The [host timings](host-timings.txt) are software draws under a shared cloud workload. The budget column counts work taking longer than 8.33 ms. Whole-screen page changes include input, layout and drawing. Isolated canvas draws exclude those other costs. The controls test advances a virtual clock at 120 updates per second during double-speed playback. No physical high-refresh display was attached.

Four public [AndroidX media test manifests](https://github.com/androidx/media/tree/release/libraries/test_data/src/test/assets/media) returned HTTP 206. Downloads took 391–660 ms, including network overhead. Two HLS fixtures exposed English and German audio or German only. Two DASH fixtures did not identify a tagged audio language. These were metadata tests. They did not download segments, use personal provider accounts or measure complete playback startup. The separate 100,000-hit in-memory cache test excludes the network, provider execution, parsing and UI.

The WebRTC test used local ICE, DTLS and SCTP peers, the Kotlin channel decoder and embedded protocol assets in QuickJS and Node. Error packets were synthetic because the original server payload was unavailable. These checks cannot establish that a live Skydive account accepts Android offers. Physical playback, remote authentication and sustained 120 FPS remain unverified.

### Interface checks

These captures use Android test fixtures. The artwork, playback time and screen-sharing disclosure are test states. No account or sign-in details are shown.

| Joi editor | Lyrics type controls | Joyride |
| --- | --- | --- |
| <img src="editor0.png" alt="Joi editor artwork tools and preview" width="240"> | <img src="joi-lyrics-405.png" alt="Lyrics font selector and studio shortcut" width="240"> | <img src="joyride-sharing-360.png" alt="Screen-sharing disclosure with text and local controls" width="240"> |

### Evidence

- [Android unit and UI suites](android-tests.csv) count each test once using its latest result, including targeted reruns. This is a combined report across modules and test invocations.
- [WebRTC loopback](webrtc.txt) covers eight cases. Only the two matching session confirmations activated, with zero device actions.
- [HTTP status, transfer times and sizes](manifest-fetches.txt) include a blocked Apple sample. [Metadata timings](metadata-timings.txt) separate JVM parsing from the network fetches. A cache hit has a different cost from loading an uncached source.
- [APK checksums](SHA256SUMS) cover the three complete installers. Select the installer matching the device CPU.
- [Joyride JavaScript tests](joyride-tests.txt) include an HTTP 201 followed by one validation error, an immediate first message, and 12,000 synthetic metadata cycles. Timings exclude codecs and physical screen capture.
- [Integration and update checks](upgrades.txt) include upstream sync conflicts, private component boundaries and backup exclusions.

### Performance observations

In the full My OTT unit run, 100,000 reads of an existing in-memory result averaged 599 ns each. A separate JVM run averaged 2,387 ns. These are hot-cache averages. An uncached provider needs a round trip and parsing, so neither number establishes 0.1 ms server loading.

The Joi software canvas met the 8.33 ms draw budget in 14,390 of 14,400 samples. All 120 full-page changes in the shared host workload took longer, with a median of 68.77 ms. Robolectric also logged repeated image-decoder warnings during the editor suite. The captured artwork and editor controls rendered, but the suite cannot establish that every image format works on a phone. A 120 Hz device trace is still necessary for frame-rate claims.

### Package and controls

[Package checks](package-checks.txt) compare each signed build to the optimized release. The phone packages keep only the target CPU libraries. As in previous previews, AETHER downloads optional Automix weights on first use. APK Signature Scheme v3 uses the existing Lighting signing certificate.

The expanded dock below is captured after scrubbing. The test draws the control area over a plain background without video. It also changes the audio button position, collapses the row and checks that hidden actions cannot be tapped.

![My OTT expanded controls and timeline at 49 seconds](my-ott-expanded.png)

### Startup check

The [signed ARM64 installer](SHA256SUMS) reached [the welcome screen](tinydroid.png) in an offline Tinydroid run under QEMU with CPU rendering and a 120 Hz target. The [timing excerpt](tinydroid.txt) records 56 late startup pictures and three late sample pictures. The run exited successfully, but it missed the frame target. These are software-emulator timings, with no phone GPU or physical display. The offline client also reported a network error during its startup video check. This run did not exercise provider playback or a signed-in Joyride session.

### Test reruns

The combined Android test report covers 116 MeeTube and MeeTune tests, 28 My OTT tests and 89 Joyride tests. All 233 latest results passed with no skips. The first My OTT run failed a dock action lookup after running two Compose activities in a single Robolectric worker. Isolating the two activities in separate test classes and rerunning their three tests yielded the expected seek position and accessibility actions. This includes 1,200 simulated scrub inputs and a separate 360-update double-speed playback test. These checks cover correctness under frequent updates and do not measure display refresh rate.

### Raw timing samples

The [editor tab changes](joi-pages.csv) had median input dispatch of 3.58 ms, layout of 6.99 ms and software drawing of 52.56 ms. The medians describe separate distributions. The draw step alone exceeded 8.33 ms in all 120 samples. The [isolated test](joi-canvas.csv) draws the navigation rail and Sakuga timeline to a 480 by 128 bitmap. It excludes rendering any page or video. [Habble selection](hable-choice.csv) and [MeeVision drags](vision-drag.csv) were measured in separate runs. All CSV time columns ending in `_ns` are nanoseconds.

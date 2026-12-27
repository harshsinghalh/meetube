# Hable in Lighting 1.0.15

This manual Android preview adds a compact assistant to the existing Lighting app. It uses a small set of local commands. Voice and wake detection start off. The player and normal touch controls remain available when Hable is hidden.

## Try the orb

Tap the small lens on the edge of the screen and type a command. Hold the lens for Hable settings. Drag across the screen to move it for the current view. For a permanent change, use **MeeTube → Settings → Hable**. You can hide it, choose a side and height, turn off movement, and choose a palette and size. The 48 dp touch area stays the same for all three sizes.

| Screen | Examples |
| --- | --- |
| MeeTube | “Search for piano”, “Open MeeTune”, “Open My OTT”, “Open My OTT settings” |
| MeeTube player | “Pause”, “Play”, “Back ten seconds”, “Speed 1.25”, “Show quality”, “Chapters”, “English captions” |
| MeeTune | “Open Joi editor”, “Joi settings”, “Library”, “Open AETHER” |
| Music playback | “Show lyrics”, “Open queue”, “Next song” where available |
| AETHER in MeeTune | Play, pause, next and previous via the existing music bridge |
| My OTT playback | “Go back ten seconds and turn on English captions”, “Use Hindi audio”, “Show servers”, “Pin this server”, “Pin English subtitles” |
| Persistent effects | “Turn on lighting” or “Turn off Sakuga” on a MeeTube screen. Reopen the video to apply the change. |
| Every command panel | “Help” opens Hable settings. “Cancel” closes the panel. “Stop listening” disarms the wake word. |

Only the active screen's commands are available. Pins and lighting preferences require a separate tap on **Confirm**. Availability depends on the source, language tracks, active player and lock state. My OTT handles asynchronous changes and displays its own provider errors. A seek followed by a caption request can seek successfully even if the track is missing. Network-dependent actions such as search still use the app's normal providers.

## Voice and privacy

1. Turn on **Voice commands** and grant microphone permission. Tap **Speak** and wait for **Listening**. Android 12 or newer needs an installed on-device speech recognizer with the appropriate language support for hands-free commands. Recognition language and the command vocabulary are separate. Most commands are English, with several Hindi playback shortcuts.
2. To try the experimental wake word, record three short examples of “Hable” in quiet surroundings. Turn on **Listen for Hable**. A green dot on the lens marks the armed state. Say “Hable” alone, pause and wait for **Listening**, then give the command. Continuous speech can lose the command. Other voices and playing media can activate the panel.
3. On devices without local recognition, type or explicitly enable the system speech fallback, then tap **Speak**. The system service may send command audio online. Wake detection never starts the online fallback. **Speak replies offline** needs a local English voice.
4. Stop listening in the command panel or in Hable settings. **Forget voice examples** deletes the personal templates. Removing microphone permission also prevents new recordings.

Hable uses a short, bounded audio buffer in memory. The app stores only normalized speech features and preferences in its private no-backup directory. Treat those features as sensitive. They are not proof of identity. The assistant has no account, arbitrary tool execution, general question answering, server or screen-sharing path. It does not import Google AI Pro or ChatGPT entitlements. Its mic and animations are tied to foreground app windows. No persistent background wake service is installed.

## How it fits together

* The scope is Lighting's supported Android activities, including the original public My OTT host. Android draws the lens directly with Canvas, cached gradients and a reused path. Only active listening, processing and speaking animate. The colored ribbons follow speech amplitude where the recognizer supplies it. The passive dock stays still.
* The host and My OTT use separate processes. An activity-owned command adapter reaches the My OTT view model only while its player is mounted. A file lock serializes wake recordings. The local command parser rejects unsupported combinations and rechecks the playback session before dispatch. Interim recognition results cannot execute commands.
* The wake matcher is a new speaker-dependent template matcher. It uses 16 kHz audio, 20 ms frames, a short silence boundary, normalized cepstral features and dynamic time warping against three examples. It ships without a downloaded model, key or wake SDK.
* [Joyride](https://github.com/fundotinc/joyride/tree/a4afc71f01ec98d5f09ac5f3c7927a62e9ee77b6) and [Libraries.dev Voice Ring](https://github.com/Jakubantalik/Libraries.dev/tree/3ea7a872c6d1e4ce0176c52925307891dde8d855/packages/voice-ring) informed the interaction and visual direction. The Android lens and desktop control are original implementations. No Siri assets, remote desktop protocol, service credentials or third-party app binary are bundled for Hable.
* The Windows frontend includes a title-bar lens and **Ctrl+Shift+H**. Type a playback, search or navigation command. If the runtime advertises local dictation, review the transcript and submit it. Escape closes the dialog. The desktop surface has no wake detector. Testing the frontend in Chromium does not validate Windows WebView2, the native Tauri binary or the backend.
* To disable the feature, turn off **Show the orb** in MeeTube settings. That also turns off wake detection. Avoid uninstalling Lighting to force a downgrade or fix a signing error. Uninstalling can remove local data. This preview uses a separate manual release channel.

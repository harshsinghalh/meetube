## Install Lighting 1.0.20

**[Download the signed APK for most Android phones (ARM64)](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.20-1/MeeTube-Lighting-1.0.20.apk)**

[32-bit ARM](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.20-1/MeeTube-Lighting-1.0.20-armeabi-v7a.apk) · [x86_64 emulator, 4 KiB pages](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.20-1/MeeTube-Lighting-1.0.20-x86_64.apk) · [Checksums](https://raw.githubusercontent.com/harshsinghalh/meetube/refs/tags/lighting-apk-1.0.20-1/SHA256SUMS)

Use the APK links above. GitHub's automatically generated source archives contain code. Android 10 or later is required. Install over a matching signed Lighting version. If Android reports a signature mismatch, keep your existing installation and data. This preview is outside the stable update channel.

## What changed

* Open Hable in MeeTube, MeeTune or My OTT. With voice off, tap the orb to reveal the glass command bar. Hold the shortcut for settings.
* Choose Universe for four interactive scenes. Assign a scene to listening, working or resting, alternate after 30 seconds, or pin one. The previous three designs are still available.
* Open **Settings → Hable → Joyride · Skydive** on an ARM device running Android 13 or later. Sign in through your browser. Joyride is experimental and needs separate Skydive access. Starting a session can send your screen and microphone to OpenAI and allow control of other apps. Read the [permissions guide](https://github.com/harshsinghalh/meetube/blob/lighting-preview-1.0.20-1/cinema/joyride/README.md) before opting in.
* Account and backup protections changed. Moving devices may require reconfiguring some My OTT preferences. AETHER Automix downloads its optional model files on first use.

[View screenshots, timings and test limits](https://github.com/harshsinghalh/meetube/tree/lighting-preview-1.0.20-1/cinema/docs/hable/universe). Android and offline protocol tests passed. On x86_64 the bundled J2V8 library requires a 4 KiB page emulator. ARM64 passed the 16 KiB ELF alignment check. The CPU graphics benchmark missed the 120 FPS target. Phone performance, real background voice capture and authenticated sharing still need physical device verification.

# MeeTube Windows — Native Desktop Client (`.exe`)

Full-stack **Tauri v2 + Rust + React 18 + TypeScript + Vite** port of **MeeTube & MeeTune** with **Liquid Glass UI fidelity**, **native Windows 10/11 Mica/Acrylic & SMTC integration**, **bundled SQLite persistence**, **multi-client HTTP/2 InnerTube extraction**, and **FFmpeg 4K muxed downloads**.

## Latest Windows Release
Download **`MeeTube_1.0.0_x64-setup.exe`** (NSIS Installer), **`MeeTube_Portable_x64.exe`** (Standalone Portable), and **`SHA256SUMS.txt`** from **[GitHub Releases](https://github.com/harshsinghalh/meetube/releases)**.

## Feature Parity (MeeTube + MeeTune)
See [`../MIGRATION_AUDIT.md`](../MIGRATION_AUDIT.md) for the complete 1:1 Android → Windows parity matrix covering every Gradle module, extraction lane, database table, design token, and screen.

- **MeeTube (Video):** Ad-free InnerTube HTTP/2 playback (`ANDROID`, `ANDROID_VR`, `IOS`, `VISIONOS` HLS, `WEB`), local Range proxy (`127.0.0.1`) with automatic 403 route rotation, SponsorBlock auto-skip/prompt, Return YouTube Dislike, DeArrow titles/thumbnails, chapters, Most Replayed heatmap SVG, captions & synced transcript, comments w/ Timed filter, Shorts w/ ambient glow & virtualization, Theater (`T`), Fullscreen (`F`), Always-on-Top PiP window (`I`), full keyboard shortcuts.
- **MeeTune (Music):** Seamless dual-app switch sharing SQLite session, audio-only Opus/M4A stream mode, **word/line synced lyrics** (LRCLIB + LyricsPlus cascade + offline SQLite cache), 3 skins (`MeeTune`, `Glacier`, `Glastic`), 10-band spectrum visualizer, **7-band Equalizer (`60 Hz–14 kHz`) with all 13 Android presets**, spatial sound (`Off`/`Light`/`Strong`/`Cinema`/`Wide`), loudness normalization, Slowed/Nightcore, and queue.
- **Downloads & Storage:** Multi-stream 4K video+audio lossless FFmpeg muxing, MP3/M4A/Opus extraction, `.vtt` subtitle export, offline Range playback, WAL SQLite at `%APPDATA%\MeeTube\meetube.db`, GitHub Releases updater feed.

## Hable in the desktop source

Open Hable from the title bar or press **Ctrl+Shift+H**. Click the orb, press **Enter** or start typing to open the command bar. Click the orb again to tuck away your draft. **Esc**, a click outside the orb and bar, or **Close Hable** dismisses the assistant and clears the draft. Drag or use arrow keys to rotate Universe, scroll or use **+** and **−** to zoom, and press **Home** with the orb focused to reset.

Open **Orb settings** on the left of the bar to choose a shortcut, select Universe or Original Lens, assign scenes, alternate every 30 seconds at rest, or pin one scene. Appearance choices stay in local storage. Select Midnight, Sky or AMOLED, set the motion profile, reduce transparency or turn off the temporary typing glow. The renderer honors system reduced motion and falls back to Lens if WebGL is unavailable.

Dictation is available when the web runtime supports local recognition. Speech events adjust the scene and brightness without opening a second microphone. Review the resulting text before submitting it. Closing the dialog, changing tracks or switching away from the window stops recognition.

After `npm run build`, run `node tests/hable.cjs` with Playwright and Chromium installed. Set `CHROMIUM` to a local Chromium executable or use Playwright's bundled browser. Set `HABLE_CAPTURES` to save screenshots. The test uses the production web bundle, local API fixtures, simulated speech events, controlled timer callbacks and a silent WAV file. Windows packaging, WebView2 recognizer support, real microphones and display refresh rates require separate verification.

## Verification Proof (Screenshots & Walkthrough Video)
| Home Desktop (1920×1080) | Watch Player + RYD + Chapters + Up Next |
|---|---|
| ![Home](../verification-artifacts/screenshots/01-home-desktop-1920x1080.png) | ![Player](../verification-artifacts/screenshots/02-player-live-video-1920x1080.png) |
| **Shorts + Ambient Glow** | **MeeTune + Live LRCLIB Synced Lyrics** |
| ![Shorts](../verification-artifacts/screenshots/03-shorts-ambient-glow.png) | ![MeeTune](../verification-artifacts/screenshots/04-meetune-synced-lyrics.png) |
| **Downloads 4K Queue** | **Liquid Glass Themes & Settings** |
| ![Downloads](../verification-artifacts/screenshots/05-downloads-4k-queue.png) | ![Settings](../verification-artifacts/screenshots/09-settings-themes.png) |
| **Split 960px Rail** | **Compact 480px Dock** |
| ![Split](../verification-artifacts/screenshots/07-responsive-split-960px.png) | ![Compact](../verification-artifacts/screenshots/06-responsive-compact-480px.png) |

- **Floating Always-on-Top PiP:** [`08-pip-floating-window.png`](../verification-artifacts/screenshots/08-pip-floating-window.png)
- **Walkthrough Demo Video (`1920×1080 @ 30fps`, H.264, `44.6s`, `2.06 MB`):** [`meetube-windows-demo.mp4`](../verification-artifacts/meetube-windows-demo.mp4) (`frame_delta_01=53.11`, `frame_delta_12=48.30`)
- **Extreme Stress-Test Report (`win32` / `meetube-server.exe`):** [`../verification-artifacts/STRESS_TEST_REPORT.md`](../verification-artifacts/STRESS_TEST_REPORT.md)

| Stress Vector (Windows) | Status | Key Telemetry |
|---|---|---|
| 1. 4K60 Playback & Scrubbing Torture | **PASS** | `seeks=50/50`, `quality_switches=20/20`, `rate_switches=15/15`, `page_errors=0` |
| 2. Shorts Rapid Scroll & Memory Leak Soak | **PASS** | `scrolls=100`, `active_video_nodes=1`, RSS `18.6 → 19.2 MB` |
| 3. Concurrency Chaos | **PASS** | `db_locked=0`, `frame_p95=24.5ms`, `api_warnings=0` |
| 4. Network Resilience & Recovery | **PASS** | `invalid_stream_http=502`, `backend_recovered=ok` |
| 5. Responsive Resize Thrashing (30 cycles) | **PASS** | `horizontal_overflows=0` |
| 6. Large Library & Abrupt Crash Recovery | **PASS** | `integrity=ok`, `history=2051`, `subs=210`, `session_restored=True` |

## Build from Source (Windows 10/11)
```powershell
cd meetube-windows
npm ci
npm run build
cargo check --workspace
cargo clippy -p meetube-core --all-targets -- -D warnings
cargo test -p meetube-core
npx tauri build --bundles nsis
```

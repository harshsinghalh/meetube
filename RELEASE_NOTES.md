# MeeTube Windows v1.0.0

Native **Windows Desktop (`.exe`)** full-stack port of **MeeTube + MeeTune** built with **Tauri v2 + Rust + React 18 + TypeScript + Vite + Bundled SQLite**.

## Downloads
- **`MeeTube_1.0.0_x64-setup.exe`** — NSIS Windows Installer (current user, Start Menu & Desktop shortcuts)
- **`MeeTube_Portable_x64.exe`** — Standalone portable Windows x64 executable
- **`SHA256SUMS.txt`** — SHA-256 checksums for verification

## Highlights
- **Liquid Glass UI Fidelity:** True AMOLED `#000000` dark / crisp light themes, `Glass` / `AMOLED` / `Mist` sheets, all **9 Android Accent palettes** (Ember, Sakura, Sunset, Honey, Jade, Ocean, Amethyst, Pearl, Custom), native Windows 11 Mica / Windows 10 Acrylic backdrop, dynamic dominant-color glow, and drifting `Snow` / `Sakura` / `Stars` particles.
- **Dual-App Parity (MeeTube + MeeTune):** Seamless `MeeTube ⇄ MeeTune` switch sharing SQLite history, playlists, subscriptions, and OAuth/guest sessions.
- **MeeTube (Video):** Ad-free HTTP/2 InnerTube playback via Rust local Range proxy (`PhoneSourcePlanner` + signature deciphering + automatic 403 refresh), 9:16 Shorts with virtualized scrolling and ambient glow, SponsorBlock auto-skip/prompt, Return YouTube Dislike, DeArrow titles/thumbnails, chapters, Most Replayed SVG heatmap, captions/transcript, live comments w/ Timed filter, Always-on-Top PiP secondary window (`I`), Theater (`T`), Fullscreen (`F`), and full desktop keyboard navigation.
- **MeeTune (Music):** Audio-only mode, word/line synced lyrics (LRCLIB + LyricsPlus cascade + offline SQLite cache), 3 player skins (`MeeTune`, `Glacier`, `Glastic`), live 10-band visualizer, **7-band Equalizer (`60 Hz–14 kHz`) with all 13 Android presets**, spatial sound (`Off`/`Light`/`Strong`/`Cinema`/`Wide`), loudness normalization, Slowed/Nightcore, and queue management.
- **Downloads & Local SQLite:** 4K video+audio lossless FFmpeg muxing, MP3/M4A/Opus audio extraction, subtitle `.vtt` export, offline library Range playback, WAL SQLite at `%APPDATA%\MeeTube\meetube.db` with 12 tables matching Android parity, and GitHub Releases updater feed.
- **Windows Integration:** System tray minimize-to-tray background playback, native Windows SMTC taskbar controls & hardware media keys, custom frameless titlebar with Snap support.

## Full Documentation & Proof
- Migration parity matrix: [`MIGRATION_AUDIT.md`](MIGRATION_AUDIT.md)
- Stress test report: [`verification-artifacts/STRESS_TEST_REPORT.md`](verification-artifacts/STRESS_TEST_REPORT.md)
- Screenshots & demo video: [`verification-artifacts/`](verification-artifacts/)

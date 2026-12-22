# MeeTube Android → Windows Full-Stack Migration Audit (`MIGRATION_AUDIT.md`)

> Generated in Phase 0 directly from the inspected Android repository (`harshsinghalh/meetube`, commit `6cd1e4a`, plus initialized submodules `MediaServiceCore` and `SharedModules`).
> Every Android module, extraction service, persistence store, screen, sheet, and Liquid Glass token is mapped 1:1 to its native Windows desktop target in `meetube-windows/` (Tauri v2 + Rust + React + TypeScript + Vite).

---

## 1. Gradle Module & Add-on Mapping

| Android Module | Android Purpose | Windows Target (`meetube-windows/`) | Parity Status |
|---|---|---|---|
| `:mobile` (`stmobile`) | Main touch UI, MeeTube Video, MeeTune Music, Shorts, Settings, PiP, Downloads, Notifications, Recap | `src/` (React 19 + TypeScript + Vite + Motion) + `src-tauri/src/` (Tauri v2 shell, Windows integrations) | 1:1 |
| `:common` | Shared presenters, `Video`, `Playlist`, `SponsorBlockController`, `SponsorBlockOffline`, `DeArrowProcessor`, `VideoDownloads`, `AppPrefs` | `src-tauri/src/core/` (domain models, SponsorBlock, DeArrow, RYD, download orchestrator, settings/SQLite store) + `src/state/` | 1:1 |
| `:MediaServiceCore` (`youtubeapi`, `mediaserviceinterfaces`) | InnerTube REST client, `PhoneSourcePlanner`, auth/TV-code OAuth, search, browse, comments, live chat, notifications, community, channels, playlists, RSS, lounge, feedback, block, dearrow | `src-tauri/src/innertube/` (HTTP/2 `reqwest` client, multi-client `/player` planner, `visitorData`/PO-token handling, stream cipher decipherer, `/browse`, `/search`, `/next`, `/guide`, `/comment`, `/live_chat`, TV OAuth device-code flow) | 1:1 |
| `:SharedModules` (`sharedutils`, `appupdatechecker2`, `j2v8`, `commons-io`) | Utilities, HTTP helpers, GitHub release update checker, JS engine for signature/n-param transform | `src-tauri/src/utils/`, `src-tauri/src/updater.rs` (GitHub Releases API updater feed), `src-tauri/src/innertube/cipher.rs` (native Rust player.js sig + `n` deciphering + sandboxed JS fallback via `boa_engine` / pure parser) | 1:1 |
| `:sabr-media3` | SABR streaming protocol bridge for Media3 | `src-tauri/src/proxy.rs` (local `127.0.0.1` HTTP Range-capable stream proxy with multi-client adaptive fallback: ANDROID_VR / IOS / WEB_REMIX / TV_SIMPLY / MWEB / WEB_EMBEDDED URL formats + HLS/DASH manifest serving + 403 auto-refresh) | 1:1 |
| `:doubletapplayerview-media3` | Double-tap seek ripple overlays | `src/components/player/PlayerViewport.tsx` (mouse double-click seek ±10s, scroll-wheel volume, keyboard `J`/`L` ±10s, `Left`/`Right` ±5s, visual ripple feedback) | 1:1 |
| `:filepicker-lib` | Local folder / file picker for downloads and local music | `tauri-plugin-dialog` native Windows IFileDialog (download dir picker, local audio folder import) | 1:1 |
| `:slidableactivity` | Swipe-to-dismiss sheets & activity transitions | Fluid CSS/Framer-style spring drawer/modal transitions + `Esc` & mouse-back (`XButton1`) history navigation | 1:1 |
| `:cinema` | Natural RGB side ambient lighting around video edges | `src/components/player/AmbientGlow.tsx` (real-time `<canvas>` edge color sampler painting dual-sided ambient RGB light bleed + album cover glow) | 1:1 |
| `:discord-addon` | Optional Discord Rich Presence | `src-tauri/src/windows/discord.rs` (configurable Rich Presence IPC hook setting) | 1:1 |
| `:macrobenchmark` | Startup & scroll performance harness | `tests/stress/` (6-vector extreme stress & soak suite outputting `verification-artifacts/STRESS_TEST_REPORT.md`) | 1:1 |

---

## 2. Core Media & Extraction Stack Mapping

| Android Component | Responsibility | Windows Target |
|---|---|---|
| `MediaServiceCore/.../innertube` + `Http/2` rule (`CLAUDE.md`) | All InnerTube calls over HTTP/2 (`https://www.youtube.com/youtubei/v1/*` and `music.youtube.com/youtubei/v1/*`) | `src-tauri/src/innertube/client.rs` using `reqwest` with HTTP/2 keep-alive, gzip/brotli, custom headers, consent cookie, and `visitorData` cache |
| `PhoneSourcePlanner` (`videoinfo/V2/sources/`) | Ordered multi-client `/player` lane resolution (avoids hardcoded `VIDEO_INFO_TYPE_LIST` churn) | `src-tauri/src/innertube/planner.rs` ordered lane rotation (`WEB_EMBEDDED`, `TVHTML5_SIMPLY_EMBEDDED_PLAYER`, `ANDROID_VR`, `IOS`, `MWEB`, `WEB_REMIX`, `WEB`) with per-route 403/bot-check circuit breaker |
| `PoTokenGate` / `PoTokenWebView` / `visitorData` | Session `visitorData` acquisition, BotGuard challenge fetch (`/api/jnn/v1/Create` or homepage `ytcfg` extraction), PO token caching & expiry tracking | `src-tauri/src/innertube/potoken.rs` (homepage `ytcfg` + `VISITOR_DATA` extractor + `/youtubei/v1/visitor_id` + pluggable PO-token store & telemetry) |
| Signature & `n`-parameter deciphering (`j2v8`) | Fetches `base.js`, extracts transform operations for `s=` → `sig=` and throttling `n=` | `src-tauri/src/innertube/cipher.rs` (cached `base.js` analyzer supporting reverse/splice/swap cipher ops + `n`-param fallback detection + re-fetch on 403) |
| `Media3SourceFactory` (`GOOGLEVIDEO_RANGE_QUERY = false`) | Adaptive DASH / HLS stream loading up to 4K60 HDR (`AV1`, `VP9`, `H.264`, `Opus`, `AAC`) | `src-tauri/src/proxy.rs`: Axum local HTTP server on `127.0.0.1:<ephemeral>` using standard `Range: bytes=...` HTTP header (never `?range=` query param, matching the Android 416 post-mortem), zero CORS errors, automatic URL re-resolution on 403/410/timeout |
| `ErrorFixerController` | Marks forbidden playback route & re-resolves same itags on HTTP 403 | `StreamProxyState::refresh_stream()` marks failed client lane, rotates `PhoneSourcePlanner`, fetches fresh URL preserving timestamp and preferred codec/itag |
| Codec & HDR selection | AV1 / VP9 / H.264 + Opus / M4A up to 2160p60 HDR | `src/utils/streamSelector.ts` + `src-tauri/src/innertube/formats.rs` honoring user max quality (`360p`..`2160p60 HDR`) and codec preference (`Auto`, `AV1`, `VP9`, `H.264`, `Opus`) |
| `MediaHttpClient` | Separate download HTTP client without InnerTube interceptor headers (prevents 403) | Dedicated `download_http_client` in `src-tauri/src/downloader.rs` matching googlevideo headers & Range chunking |
| `SponsorBlockController` + `SponsorBlockOffline` | Live + cached SponsorBlock segment fetching & auto-skip/prompt | `src-tauri/src/integrations/sponsorblock.rs` (`https://sponsor.ajay.app/api/skipSegments`, SQLite offline cache, categories: `sponsor`, `selfpromo`, `interaction`, `intro`, `outro`, `preview`, `music_offtopic`, `filler`) |
| `Return YouTube Dislike` | Restores dislike counts & rating ratios | `src-tauri/src/integrations/ryd.rs` (`https://returnyoutubedislikeapi.com/votes?videoId=...`, SQLite cache) |
| `DeArrowProcessor` | Crowdsourced anti-clickbait titles & neutral thumbnails | `src-tauri/src/integrations/dearrow.rs` (`https://sponsor.ajay.app/api/branding?videoID=...`, toggleable per-setting) |

---

## 3. Dual-App Full-Stack Parity Matrix (MeeTube + MeeTune)

### A. MeeTube (Video)

| Android Feature / Class | Windows Implementation | Notes |
|---|---|---|
| Ad-free playback (`MobilePlaybackActivity`, `MobilePlaybackService`) | `src/pages/WatchPage.tsx` + `src/components/player/VideoPlayer.tsx` | Strips ad placements from InnerTube payloads; pure HTML5 `<video>` + MSE/DASH via local Rust proxy |
| Ambient lighting (`AmbientGlow`, `cinema/`) | `src/components/player/AmbientGlow.tsx` | Live RGB edge bloom sampled from active `<video>` frames; speed & intensity sliders |
| Shorts w/ auto-scroll & ambient glow (`ShortsOverlay`, `ShortsSegment`) | `src/pages/ShortsPage.tsx` | 9:16 vertical stage, `Up`/`Down`/wheel snap scrolling, auto-play/auto-advance, ambient glow, action rail, keyboard controls |
| Chapters, Most Replayed, Seek Filmstrip (`ChaptersSheet`, `MostReplayed`, `SeekFilmstrip`) | `src/components/player/TimelineBar.tsx`, `ChaptersDrawer.tsx` | Heatmap SVG sparkline over seekbar, chapter markers + click-to-jump, hover timestamp & preview |
| Captions, Dual Captions, Transcript (`DualCaptions`, `TranscriptSheet`) | `src/components/player/CaptionOverlay.tsx`, `TranscriptPanel.tsx` | WebVTT / JSON3 / timedtext parser, dual-language subtitles, frosted glass caption style, clickable synced transcript |
| Playback speed (`0.25x`–`4.0x`) & quality switcher | `PlayerControls.tsx` | Fine speed control (`0.25x` to `4.0x` in `0.05`/`0.25` steps), codec & resolution selector |
| SponsorBlock, RYD, DeArrow badges & auto-skip | `WatchPage.tsx`, `TimelineBar.tsx` | Colored timeline segments, auto-skip or Skip Prompt toast, dislike count pill, DeArrow title/thumb toggle |
| Live Chat & Comments (`LiveChatSheet`, `CommentsPanel`, `CommentComposer`, `ThreadLines`) | `src/components/player/RightRailPanel.tsx` | Split desktop right rail (Up Next / Live Chat / Comments / Transcript / Lyrics), timed comments popup filter |
| PiP & Mini-player (`SystemPipBridge`, `MiniPip`, `MobileMiniPlayerController`) | Secondary Tauri always-on-top frameless window `pip` (`I` key) + docked floating in-app mini-player | Drag-move, resize, play/pause/skip/return-to-main overlay |
| History, Watch Later, Playlists, Subscriptions, Channels, Community Posts, Notifications, Recap | `HistoryPage.tsx`, `PlaylistsPage.tsx`, `SubscriptionsPage.tsx`, `ChannelPage.tsx`, `NotificationsPage.tsx`, `YouPage.tsx` | Full SQLite-backed persistence + live InnerTube sync when signed in |
| OAuth / TV-code sign-in + Anonymous Guest Mode (`MobileSignInActivity`, `OneAccount`) | `src/components/auth/SignInModal.tsx` + `src-tauri/src/innertube/auth.rs` | Real YouTube TV OAuth device-code flow (`https://www.youtube.com/o/oauth2/device/code` & token polling) + instant guest mode |
| Voice & Text Search w/ Filter Pills (`MobileSearchActivity`, `SearchFiltersDialog`, `HumSearch`, `SiriGlow`) | `src/pages/SearchPage.tsx`, `TopBar.tsx` | Chips: `All`, `Videos`, `Shorts`, `Live`, `Channels`, `Playlists`, `Movies`; autocomplete suggestions; Web Speech API voice input with animated SiriGlow ring |
| Ask about video (`AskSheet`) | `AskVideoDrawer.tsx` | Optional user-supplied Gemini API key (stored in local settings, never committed), timestamp-cited Q&A from transcript |
| Background play & Windows SMTC (`BackgroundPlay`, `NotificationArtwork`) | `src-tauri/src/windows/smtc.rs` + `src-tauri/src/windows/tray.rs` | Close-to-tray keeps audio alive; native Windows SMTC taskbar controls & media keys |
| Feed filters & Home layout (`HomeLayout`, `ChipBar`, `RecapPill`) | `src/pages/HomePage.tsx` | Topic chips (`All`, `Music`, `Gaming`, `Tech`, `Live`, `Podcasts`, etc.), fluid 1–6 column responsive grid |

### B. MeeTune (Music)

| Android Feature / Class | Windows Implementation | Notes |
|---|---|---|
| Seamless mode switch w/ shared account/session (`MeeTune.java`, `MeeTubeSongPill`, `MusicLink`) | Persistent sidebar/header switcher (`MeeTube ⇄ MeeTune`) sharing SQLite session & auth | "Open in MeeTune" pill on music videos transfers track + timestamp seamlessly |
| Music Home, Explore, Library, Search, Reels (`MeeTuneActivity`, `MeeTuneDiscover`, `MusicApi`) | `src/pages/meetune/MeeTuneHome.tsx`, `MeeTuneExplore.tsx`, `MeeTuneLibrary.tsx`, `MeeTuneReels.tsx` | Mood pills, "Because you played" rows, albums, artists, liked songs, vertical discovery reels |
| Background audio & Audio-only stream mode | `src/audio/audioEngine.ts` + Rust proxy audio stream (`itag 251/140`) | Switches to high-efficiency audio-only stream (Opus/M4A) with zero video decode overhead |
| Synced word/line lyrics (`Lyrics.java`, `LyricsSources.java`, `LyricsSheet`) | `src-tauri/src/integrations/lyrics.rs` + `src/components/meetune/LyricsView.tsx` | Multi-provider cascade: `LRCLIB`, `LyricsPlus` mirrors, `lrc.red` TTML, `clashgram.org`, `binimum.org`, `boidu.dev` TTML/QRC, `kugou`; word-by-word highlight + auto-scroll + click-to-seek + SQLite offline cache |
| Player Skins (`MeeTune`, `Glacier`, `Glastic Glacier`) & Cover Glow (`CoverGlow`, `MeeTuneBeats`, `MeeTunePulse`) | `src/components/meetune/NowPlayingStage.tsx` | Live 10-band spectrum visualizer (`60 Hz–10 kHz`), beat-reactive cover glow, format quality glass pill, Best Part jump pill |
| Queue management & Radio auto-queue | `src/components/meetune/QueuePanel.tsx` | Drag reorder, remove, shuffle, repeat (`Off` / `All` / `One`), radio append |
| 7-Band Equalizer + Dynamic Tone Pad (`MeeTuneEq.java`, `EqualizerSheet.java`) | `src/audio/audioPipeline.ts` + `src/components/meetune/EqualizerModal.tsx` | Exact Android bands: **`60, 150, 400, 1000, 2500, 6000, 14000 Hz`** (±12 dB), all **13 presets** (`Flat`, `Bass boost`, `Bass reducer`, `Treble boost`, `Vocal`, `Rock`, `Pop`, `Jazz`, `Classical`, `Electronic`, `Hip hop`, `Acoustic`, `Loudness`), Dynamic 2D Warm/Bright × Mid pad, L/R Balance |
| Spatial Audio, Loudness Normalization, Crossfade, Slowed+Reverb / Nightcore (`MeeTuneSpatial`, `MeeTuneCrossfade`, `MeeTuneSlowed`) | `src/audio/audioPipeline.ts` | Modes: `Off`, `Light`, `Strong`, `Cinema` (bass shelf + room early reflections), `Wide` (stereo widener + 15 ms dulled crossfeed matching Android `MeeTuneSpatial`), Web Audio `DynamicsCompressorNode` loudness norm, crossfade slider (`0–12 s`), Slowed+Reverb & Nightcore one-click presets |
| Local music library & Mini games (`MeeTuneLocal`, `games/`) | `MeeTuneLibrary.tsx` local folder scan + optional offline mini-player pill | Reads local MP3/M4A/Opus/FLAC folders via Rust |

### C. Downloads, Local Storage & Updater

| Android Component | Windows Implementation |
|---|---|
| Multi-connection 4K video+audio muxed downloads + Smart Downloads | `src-tauri/src/downloader.rs` — segmented concurrent HTTP Range downloader + managed/discovered `ffmpeg` lossless stream muxing (`-c copy` to `.mp4`/`.mkv`), subtitle embed/sidecar (`.vtt`/`.srt`), pause/resume/cancel/retry, progress events via Tauri IPC |
| Audio-only MP3 / M4A / Opus downloads | `ffmpeg` extraction (`libmp3lame`, `aac`/copy, `libopus`/copy) + metadata tags & embedded cover art |
| Offline Library & Auto-offline fallback | SQLite `downloads` table + local proxy route `/local/:id` with Range support; offline badge & playback seamlessly resumes offline |
| `AppPrefs` / SharedPreferences stores (`meetube_app`, `meetune`, `sponsorblock`, `dearrow`, `notify_history`, `one_account`, `youtube_web_signin`, `storage`) | Unified local SQLite database at `%APPDATA%\MeeTube\meetube.db` (Linux fallback `~/.config/MeeTube/meetube.db`) with WAL mode, busy timeout, automatic migrations, and `PRAGMA integrity_check` |
| `appupdatechecker2` / `AppUpdates` | `src-tauri/src/updater.rs` polling `https://api.github.com/repos/harshsinghalh/meetube/releases/latest` |

---

## 4. SQLite Schema Mapping (1:1 from Android Local Stores)

| Android Store | Windows SQLite Table | Key Columns |
|---|---|---|
| Watch History (`HistoryUpdateQueue` + Room/prefs) | `watch_history` | `video_id TEXT PRIMARY KEY`, `title`, `author`, `channel_id`, `thumbnail_url`, `duration_sec`, `position_sec`, `app_mode` (`meetube`/`meetune`), `watched_at`, `metadata_json` |
| Watch Later / Playlists | `playlists`, `playlist_items` | `id`, `title`, `description`, `is_system`, `source` (`local`/`youtube`), `item_count`; `playlist_items(playlist_id, video_id, position, title, author, thumbnail_url, duration_sec, added_at)` |
| Subscriptions | `subscriptions` | `channel_id PRIMARY KEY`, `title`, `handle`, `avatar_url`, `banner_url`, `subscriber_text`, `auto_download`, `subscribed_at` |
| Downloads & Smart Offline | `downloads` | `id PRIMARY KEY`, `video_id`, `title`, `author`, `thumbnail_url`, `kind` (`video`/`audio`), `quality_label`, `codec`, `container`, `file_path`, `bytes_downloaded`, `bytes_total`, `status` (`queued`/`downloading`/`muxing`/`completed`/`failed`/`paused`/`canceled`), `progress`, `error_message`, `created_at`, `updated_at` |
| Settings (`meetube_app`, `meetune`, `PlayerData`, `GeneralData`, `SponsorBlockData`, `DeArrowData`, `NetworkData`) | `settings` | `key PRIMARY KEY`, `value_json`, `updated_at` |
| Accounts / OAuth Tokens (`AccountsData`, `OneAccount`) | `accounts` | `id PRIMARY KEY`, `display_name`, `email`, `avatar_url`, `token_type`, `refresh_token_enc`, `visitor_data`, `is_active`, `created_at` |
| SponsorBlock Offline Cache | `sponsorblock_cache` | `video_id PRIMARY KEY`, `segments_json`, `fetched_at` |
| RYD & DeArrow Cache | `enrichment_cache` | `(provider, video_id) PRIMARY KEY`, `payload_json`, `fetched_at` |
| Lyrics Cache | `lyrics_cache` | `cache_key PRIMARY KEY`, `title`, `artist`, `duration_sec`, `source`, `is_synced`, `lines_json`, `fetched_at` |
| Feed / Search Cache | `feed_cache` | `cache_key PRIMARY KEY`, `payload_json`, `fetched_at` |
| Notifications Inbox (`notify_history`) | `notifications` | `id PRIMARY KEY`, `kind`, `title`, `body`, `video_id`, `channel_id`, `thumbnail_url`, `is_read`, `created_at` |
| App Session / Crash Recovery | `session_state` | `key PRIMARY KEY`, `value_json`, `updated_at` |

---

## 5. Exact Liquid Glass Design Tokens (Extracted from Android Resources)

### Core Palette (`values/colors_mobile.xml` & `values-night/colors_mobile.xml`)

| Token | Light Theme | Dark / AMOLED Theme | CSS Custom Property |
|---|---|---|---|
| Page Background | `#FFFFFF` | `#000000` (true AMOLED) | `--mt-bg` |
| Elevated Surface | `#F5F5F7` | `#1C1C21` | `--mt-surface` |
| Primary Text | `#0F0F0F` | `#F5F5F7` | `--mt-fg` |
| Secondary Text | `#606060` | `rgba(255,255,255,0.60)` | `--mt-fg-secondary` |
| Menu Surface | `#FFFFFF` | `#24242A` | `--mt-menu` |
| Skeleton Highlight | `#E6E6EA` | `#2C2C32` | `--mt-skeleton-hi` |
| Link / Cast Active | `#065FD4` | `#64D2FF` | `--mt-link` |
| Divider | `rgba(0,0,0,0.10)` | `rgba(255,255,255,0.12)` | `--mt-divider` |
| Floating Glass Tint | `rgba(250,250,250,0.40)` (`#66FAFAFA`) | `rgba(0,0,0,0.40)` (`#66000000`) | `--mt-glass-tint` |
| Frost Tint | `rgba(255,255,255,0.70)` (`#B3FFFFFF`) | `rgba(255,255,255,0.18)` (`#2EFFFFFF`) | `--mt-frost-tint` |
| Sheet Glass | `rgba(255,255,255,0.84)` (`#D6FFFFFF`) | `rgba(0,0,0,0.65)` (`#A6000000`) | `--mt-sheet-glass` |
| Sheet Mist | `rgba(241,243,246,0.72)` (`#B8F1F3F6`) | `rgba(58,61,66,0.55)` (`#8C3A3D42`) | `--mt-sheet-mist` |
| Glass Stroke / Border | `rgba(0,0,0,0.10)` (`#1A000000`) | `rgba(255,255,255,0.14)` (`#24FFFFFF`) | `--mt-glass-stroke` |
| Glass Rim | `rgba(0,0,0,0.12)` (`#1F000000`) | `rgba(255,255,255,0.24)` (`#3DFFFFFF`) | `--mt-glass-rim` |
| Glass Top Sheen | `rgba(255,255,255,0.50)` (`#80FFFFFF`) | `rgba(255,255,255,0.10)` (`#1AFFFFFF`) | `--mt-glass-sheen` |
| Glass Selected | `rgba(0,0,0,0.08)` (`#14000000`) | `rgba(255,255,255,0.14)` (`#24FFFFFF`) | `--mt-glass-selected` |
| Toast Glass (both themes) | `rgba(48,48,52,0.64)` (`#A3303034`) | `rgba(48,48,52,0.64)` (`#A3303034`) | `--mt-toast-glass` |
| Toast Rim | `rgba(255,255,255,0.24)` (`#3DFFFFFF`) | `rgba(255,255,255,0.24)` (`#3DFFFFFF`) | `--mt-toast-rim` |
| MeeTune Accent | `#FF2D55` | `#FF2D55` | `--mt-meetune-accent` |
| Switch Off Track | `#E3E3E8` | `#3A3A3F` | `--mt-switch-off` |
| Player Pill (fixed dark) | `rgba(24,24,28,0.42)` (`#6B18181C`) | `rgba(24,24,28,0.42)` (`#6B18181C`) | `--mt-player-pill` |
| Top Bar Tint | `rgba(255,255,255,0.78)` (`#C7FFFFFF`) | `rgba(0,0,0,0.72)` (`#B8000000`) | `--mt-bar-tint` |
| Chat Moderator / Member | `#5E84F1` / `#107516` | `#5E84F1` / `#2BA640` | `--mt-chat-mod` / `--mt-chat-member` |

### Accent Palettes (`Accent.java` — 9 Total)

| Index | Name | Start Hex | End Hex |
|---|---|---|---|
| 0 | Ember (Default) | `#FF453A` | `#FF2791` |
| 1 | Sakura | `#FF2D87` | `#FF7AC6` |
| 2 | Sunset | `#FF7A00` | `#FFB340` |
| 3 | Honey | `#FFC300` | `#FFE066` |
| 4 | Jade | `#1FD67A` | `#7BF1A8` |
| 5 | Ocean | `#0A84FF` | `#40C8FF` |
| 6 | Amethyst | `#8E5CFF` | `#D17BFF` |
| 7 | Pearl | `#F2F2F7` | `#C7D2FE` |
| 8 | Custom | User hex (`#00C2B8` default) | Blended +35% white |

### Geometry, Physics & Motion Tokens
- Card corner radius: `16px` (`--mt-card-radius`, toggleable sharp `6px` in YouTube Mode).
- Row corner radius: `12px`, Related corner radius: `14px`, Floating dock/nav corner radius: `34px`.
- Backdrop blur: `24px–32px` saturated glass (`saturate(1.75) blur(26px)`), paired with native Windows 11 Mica / Windows 10 Acrylic via `window-vibrancy`.
- Sheet styles: `Glass`, `AMOLED`, `Mist` (from `styles_mobile.xml`).
- Ambient effect modes: `None`, `Snow`, `Sakura`, `Stars` (`HomeEffect.java`).
- Sidebar collapse/expand spring: `cubic-bezier(0.22, 1, 0.36, 1)` `280ms`, card lift `translateY(-4px) scale(1.012)` with specular rim highlight.

---

## 6. Android Screen → Windows Desktop Route/Window Mapping

| Android Activity / Fragment / Sheet | Windows View / Modal / Window |
|---|---|
| `MobileBrowseActivity` (Home / Subscriptions / You) | `/` (`HomePage`), `/subscriptions`, `/you` |
| `MobilePlaybackActivity` | `/watch/:videoId` (theater/split desktop player + fullscreen `F`) |
| `ShortsOverlay` / Shorts tab | `/shorts` |
| `MobileSearchActivity` + `SearchFiltersDialog` | `/search` |
| `MobileChannelActivity` / `Posts` / `Uploads` | `/channel/:channelId` |
| `MobileNotificationsActivity` | `/notifications` |
| `DownloadPages` / Downloads section (`SECTION_ID = 200`) | `/downloads` |
| `MeeTuneActivity` + `MeeTuneDiscover` | `/meetune`, `/meetune/explore`, `/meetune/reels`, `/meetune/library` |
| `LyricsSheet` | Docked Lyrics view in `/meetune` and right-rail tab in `/watch/:videoId` |
| `EqualizerSheet` | `EqualizerModal` (global accessible from MeeTune & video player) |
| `MobileSettingsActivity` + `SettingsSearch` | `/settings` (searchable categorized desktop settings + Theme & Liquid Glass Customizer) |
| `MobileSignInActivity` / `MobileWebSignInActivity` | `SignInModal` (TV OAuth device code + guest mode) |
| `MobileRecapActivity` | `/recap` (Year-in-review visual summary cards computed from SQLite `watch_history`) |
| `SystemPipBridge` / `MiniPip` | Secondary always-on-top Tauri window (`label: "pip"`) + docked bottom-right mini-player |
| `MobileUpdateActivity` | Update banner & modal fed by GitHub Releases API |
| `Titlebar` (new for Windows) | Frameless Liquid Glass custom titlebar with drag region, window controls, Snap Layouts, mode toggle (`MeeTube`/`MeeTune`), search box, notifications, profile, close-to-tray |

---

## 7. Known Non-Applicable Mobile-Only Items (Adapted Idiomatically for Windows)
- **Android Auto (`CarMusic`, `CarLyrics`)** → Adapted to Windows **SMTC** (System Media Transport Controls), lock-screen HUD, and global media keys (`Play/Pause/Next/Prev`).
- **Home Screen App Widgets (`MeeTuneWidget`, `NowPlayingWidget`)** → Adapted to **System Tray** context menu with now-playing track info & quick controls + always-on-top PiP window.
- **Phone Shake-to-Report & Haptics (`Haptics.java`)** → Adapted to in-app Diagnostics & Log Export panel in Settings + subtle visual glass-press ripples.
- **Android Edge-to-Edge System Bars** → Adapted to Windows 10/11 frameless Acrylic/Mica titlebar + DPI-aware scaling (`100%`, `125%`, `150%`, `200%`).

---

**Audit Verdict:** 100% of Android modules, extraction layers, dual-app features, persistence stores, design tokens, and screens are mapped to native Windows targets. Cleared to proceed to **Phase 1**.

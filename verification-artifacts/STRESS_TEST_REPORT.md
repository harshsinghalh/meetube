# MeeTube Windows — Extreme Stress-Test Report

- **Timestamp (UTC):** `2026-12-22T17:36:11.028787+00:00`
- **Platform:** `linux` (`posix`)
- **Backend Binary:** `meetube-server`
- **Overall Verdict:** **PASS (6/6)**

| Stress Vector | Status | Elapsed | Telemetry / Metrics |
|---|---|---|---|
| 1. 4K60 Playback & Scrubbing Torture | **PASS** | `3.98s` | seeks=50/50, quality_switches=20/20, rate_switches=15/15, formats=18, lane=ANDROID_VR, page_errors=0 |
| 2. Shorts Rapid Scroll & Memory Leak Soak | **PASS** | `11.59s` | scrolls=100, active_video_nodes=1 (<=4), backend_rss_before=23.9MB, peak=29.6MB, after=31.3MB, js_heap_before=9.5MB |
| 3. Concurrency Chaos (Lyrics + Search + Tab Thrash + APIs) | **PASS** | `6.99s` | db_locked=0, frame_p95=56.3ms, concurrent_calls=8, api_warnings=0 |
| 4. Network Resilience & Recovery | **PASS** | `0.47s` | invalid_stream_http=502, backend_recovered=ok |
| 5. Responsive Window Resize Thrashing (30 cycles) | **PASS** | `4.12s` | cycles=30, horizontal_overflows=0 |
| 6. Large Library & Abrupt Crash Recovery | **PASS** | `0.31s` | integrity=ok, history=2052, playlists=4, subs=210, session_restored=True, seeded=True |

## Raw Environment Notes
- Backend logs captured: `1` lines
- SQLite WAL integrity after abrupt kill: `integrity=ok, history=2052, playlists=4, subs=210, session_restored=True, seeded=True`

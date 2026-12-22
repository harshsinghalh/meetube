# MeeTube Windows — Extreme Stress-Test Report

- **Timestamp (UTC):** `2026-12-22T18:03:13.080769+00:00`
- **Platform:** `win32` (`nt`)
- **Backend Binary:** `meetube-server.exe`
- **Overall Verdict:** **PASS (6/6)**

| Stress Vector | Status | Elapsed | Telemetry / Metrics |
|---|---|---|---|
| 1. 4K60 Playback & Scrubbing Torture | **PASS** | `7.45s` | seeks=50/50, quality_switches=20/20, rate_switches=15/15, formats=0, lane=n/a, page_errors=0 |
| 2. Shorts Rapid Scroll & Memory Leak Soak | **PASS** | `7.76s` | scrolls=100, active_video_nodes=1 (<=4), backend_rss_before=18.6MB, peak=19.1MB, after=19.2MB, js_heap_before=9.5MB |
| 3. Concurrency Chaos (Lyrics + Search + Tab Thrash + APIs) | **PASS** | `4.59s` | db_locked=0, frame_p95=24.5ms, concurrent_calls=8, api_warnings=0 |
| 4. Network Resilience & Recovery | **PASS** | `0.62s` | invalid_stream_http=502, backend_recovered=ok |
| 5. Responsive Window Resize Thrashing (30 cycles) | **PASS** | `1.76s` | cycles=30, horizontal_overflows=0 |
| 6. Large Library & Abrupt Crash Recovery | **PASS** | `0.86s` | integrity=ok, history=2051, playlists=4, subs=210, session_restored=True, seeded=True |

## Raw Environment Notes
- Backend logs captured: `1` lines
- SQLite WAL integrity after abrupt kill: `integrity=ok, history=2051, playlists=4, subs=210, session_restored=True, seeded=True`

# Cobalt inventory and MeeSave compatibility

The reference is [imputnet/cobalt at a636575b09de1fc55d9b8cd98cac88f5f2f16b42](https://github.com/imputnet/cobalt/tree/a636575b09de1fc55d9b8cd98cac88f5f2f16b42), API 11.7.1. The earlier [11.2 release notes](https://github.com/imputnet/cobalt/blob/a636575b09de1fc55d9b8cd98cac88f5f2f16b42/web/changelogs/11.2.md) were inspected in source. Requests for the production site and update page were blocked by the environment's HTTP gateway. No public Cobalt backend was used. The audit covers the registry, public wire contract, processing, web feature families and deployment surfaces at this revision. It does not certify a line-by-line review or live provider availability.

**Zero public services are verified for release.** All service names below describe potential recognition or upstream behavior. The sole extractor run used a generated, silent test clip and an internal-only TLS fixture. Authorization, regional availability, service policies, DRM, backend configuration and Android codec support remain independent gates. Do not publish this table as a compatibility promise.

## How to read the tables

| Status | Meaning |
| --- | --- |
| Implemented | Function present with a specific passing test at the stated scope |
| Adapted | Native Android path exists, with stated differences or verification gaps |
| Backend | Runs only on the owner-operated API |
| Unsupported | No matching capability in this client or deployment |
| Blocked | Rights, deployment or testing constraints prevent a claim |

Paths starting with `api/` and `web/` refer to the pinned Cobalt repository. The Android source base is `mobile/src/stmobile/java/com/newtube/mobile/meesave/`. The native target is mobile Android 10+ with app-provided OkHttp, Android JSON, Keystore, MediaStore, a foreground transfer service and platform media APIs. Android TV, Auto and desktop have no new MeeSave UI. Unless a row specifies otherwise, extractors depend on the AGPL-3.0 API image, a permitted reachable service and Cobalt's server-side FFmpeg where conversion is needed. The website code and assets have separate restrictions. See [license review](LICENSE_COMPLIANCE.md).

## Service registry

`backend/registry.py` parses the pinned source declaration, reads friendly names, verifies the checkout revision and three file hashes, and regenerates [registry.json](backend/registry.json) and `CobaltServices.java`. It hardens the recognized host set and records explicit short-link aliases from normalization. Each Java lookup returns the friendly name used by GET. A service must also be present in that instance's response before POST. Path matching remains server-owned by `api/src/processing/url.js`, `service-config.js`, `service-patterns.js` and `match.js`. Narrower HTTPS inputs intentionally exclude regional aliases without a reviewed mapping and links carrying private keys. The registry is a build artifact. There is no runtime code download.

All rows have **adapted host recognition** tested by the Java lookup suite. The service implementations are **backend** functionality and their live verification is **blocked**. Source filenames below are relative to `api/src/processing/services/`. Modes draw on the upstream API matrix cross-checked against route and action selection. V denotes ordinary video, A audio extraction, M muted video. A selector expresses a preference only. A service can lack that stream.

| Registry ID and alias | Source | Possible modes | Specific scope, limitations and test exception |
| --- | --- | --- | --- |
| bilibili | bilibili.js | V A M | Video parts, mobile, TV and b23 links |
| bsky → bluesky | bluesky.js | V A M | Profile post, HLS handling |
| dailymotion | dailymotion.js | V A M | Video and dai.ly, metadata and filename attributes |
| facebook | facebook.js | V M | Public video, reel and fb.watch. No audio guarantee in the upstream table |
| instagram | instagram.js | V A M | Posts, reels, story shapes, stills and multi-item picker |
| loom | loom.js | V M | Share and embed, subtitle preference, audio-only excluded by audioIgnore |
| ok | ok.js | V M | ok.ru video and embed, audio-only excluded |
| pinterest | pinterest.js | V A M | Pin, photo, GIF, video and stories, pin.it |
| newgrounds | newgrounds.js | V A M | Portal and audio paths, rich names |
| reddit | reddit.js | V A M | Posts and v.redd.it. Redirect-only media can lack audio |
| rutube | rutube.js | V A M | Public video, embed, shorts and Yappy, subtitles. No private links |
| snapchat | snapchat.js | V A M | Spotlight and public story selection |
| soundcloud | soundcloud.js | A | Audio and metadata. Reject access-key links |
| streamable | streamable.js | V A M | Video ID or embed. Internal fixture verified redirect shape, proxy bytes, silent MP3 and a local mute plan |
| tiktok | tiktok.js | V A M | Short links, slideshow photos, original audio, H.265 and subtitle preferences where available |
| tumblr | tumblr.js | V A M | Blog post and subdomain forms |
| twitch → twitch clips | twitch.js | V A M | Clip URLs only. No stream capture |
| twitter including X | twitter.js | V A M | Public post, image/video selection, GIF restoration and subtitles. Private bookmarks excluded |
| vimeo | vimeo.js | V A M | Public player and group links. Audio extraction depends on DASH. Password paths excluded |
| vk | vk.js | V M | Public clips and videos, subtitles. Access key and z-wrapper queries excluded |
| youtube including Music | youtube.js | V A M | Watch, embed, shorts, Music and short links. Quality, container, codec, dubbed track and metadata preferences. No private sessions, protected downloads or access guarantees |

## API contract and tests

The schema comes from `api/src/processing/schema.js` and `request.js`. Authentication and routing come from `api/src/core/api.js`, `api/src/security/`, `api/src/processing/match.js` and `match-action.js`. The browser builds requests in `web/src/lib/api/saving-handler.ts`. Android validates through `CobaltProtocol`, `CobaltProvider`, `InstanceKey`, `MeeSaveUiOptions` and `SaveTransfer`. Every schema field is accounted for below. No extractor-specific secret is carried in an Android build.

| Feature or exact wire field | Android integration and limitations | Status and verification scope |
| --- | --- | --- |
| GET / | Checks `cobalt.version` and `cobalt.services`. No automatic migration based on git, startTime or Turnstile metadata | Adapted. Fixture checked exact API and service list |
| POST /, `url` | Explicit public HTTPS input, scoped instance, 1,024-byte UTF-8 limit. Only selected query fields retained. Worker checks capability before resolve | Adapted. Fixture passed strict-schema rejection and oversized-body denial |
| `downloadMode` | auto, audio or mute. Photo and carousel handling depends on server plan | Adapted. Fixture MP4, audio and mute plan |
| `videoQuality` | max, 4320, 2160, 1440, 1080, 720, 480, 360, 240 or 144. max does not guarantee an original master | Adapted. Default verified with synthetic source only |
| `audioFormat`, `audioBitrate` | best, mp3, ogg, wav, opus. 320, 256, 128, 96, 64 or 8 kbps. best may use server-selected container or stream copy | Adapted. Silent MP3 smoke, other outputs require device checks. Piped WAV size fields need special care |
| `filenameStyle` | classic, pretty, basic or nerdy when upstream filename attributes exist. Android strips unsafe path characters and chooses an extension from media inspection. Optional local custom name | Adapted. `create-filename.js`, `MediaVerifier`. Full locale and storage matrix pending |
| `disableMetadata`, `subtitleLang` | Pass metadata preference and available language tag to server. Container and extractor dependent. No independent subtitle file download or guarantee of stripping existing tags in streamed copies | Adapted. Live caption, cover and tag verification pending |
| `youtubeVideoCodec`, `youtubeVideoContainer` | h264, vp9, av1 with auto, mp4, webm or mkv | Adapted. Source review only |
| `youtubeDubLang`, `youtubeBetterAudio` | Optional dub tag and audio quality preference. Availability is service dependent | Adapted. Source review only |
| `youtubeHLS` | Deprecated upstream. Disabled by the supplied server policy | Unsupported by selected deployment |
| `allowH265`, `tiktokFullAudio`, `convertGif` | Server preferences include H.265, longer original audio and restoring animated GIF assets on supported posts | Adapted. No live verification |
| `alwaysProxy` | Always true. External redirects, non-tunnel paths and missing queries are rejected. The server validates tunnel signatures. Direct “open media URL” behavior is unavailable | Adapted. Lab checked redirect response without following it, then proxied transfer |
| `localProcessing` | disabled or preferred. Client never requests forced. The reference accepts a legacy boolean via normalization. Android sends the current enum | Adapted. Lab verified forced variant shape only |
| API key, JWT and session | User-provided UUID or Bearer bound to profile and approved origin. Android Keystore wraps stored credentials. GET and tunnel have no API key. Browser Turnstile exchange on POST /session is absent | Adapted key entry. Backend key success and rejection tested. Bearer unverified. Session creation unsupported |
| `tunnel` and `redirect` | Same-origin HTTPS GET /tunnel capability only. No repeated cross-origin requests. Refresh expired plan once. Signed URLs stay out of the queue | Adapted. Lab byte hash and expiry. Pinned proxy forwards selected headers without a strong ETag, so transfers normally restart |
| `picker` | Enumerates photo, video, gif and optional audio as labeled choices. Select multiple jobs. No remote previews. Limit 50 picker items plus optional audio. Refreshed labels cannot identify every same-type reorder | Adapted. Multi-item Android device verification pending |
| `local-processing` | Uses tunnel array, output type, metadata, subtitle and HLS flags. Android MediaExtractor + MediaMuxer handles compatible MP4 AVC/HEVC and AAC merge, mute and remux without decoding. Unsupported preferred formats may return to the same server | Adapted. `LocalMux` needs device tests. Forced local audio conversion, GIF encoding, cover cropping and HLS are unsupported |
| `error`, 400, 429, 5xx, expired tunnel | Bounded parsing, user-safe errors, manual retry, no silent provider fallback. Upstream code/context details are suppressed | Adapted. Lab tested missing/invalid keys, schema, expiration and rate limiting |
| Tunnel probe and internal streams | `api/src/stream/{manage,internal,internal-hls,proxy,stream,ffmpeg}.js` sign temporary access, stream, remux, merge, convert, filter metadata and process HLS. Android fetches directly without the optional browser probe | Backend. Lab verified proxy, expiration and FFmpeg audio conversion. Internal endpoints blocked at edge |

## Web-only and operational surfaces

| Source in Cobalt | Upstream feature | Android or deployment treatment | Status and coverage |
| --- | --- | --- | --- |
| web/src/routes/+page.svelte, web/src/lib/clipboard.ts | Omnibox, paste, selection | Explicit paste and text share intake. Native provider routing additionally supports eligible MeeTube links | Adapted. UI device evidence pending |
| web/src/lib/download.ts, types/settings/v2.ts | Ask, save, copy URL, share | MediaStore publication and sharing of local content. No copying signed links | Adapted. Legacy browser mode switches unsupported |
| web/src/lib/task-manager and storage | Task scheduling, fetch/FFmpeg workers, retry, progress, scratch storage and cleanup | Profile-scoped atomic journal and one foreground transfer. Search, history, pause/cancel and recovery. No browser OPFS or memory worker | Adapted. Full process-death and device coverage pending |
| web/src/routes/remux, web/src/lib/libav.ts | Standalone file drop, local remux, libav.js and optional WebCodecs | Android remux applies only to compatible download plans | Standalone remux and browser codecs unsupported |
| web/src/lib/api, routes/settings/instances | Custom endpoint, key, instance warning, health and browser session | Explicit HTTPS root and per-profile key. No public default or automatic endpoint switching | Adapted. TLS lab and rejection tests |
| web/src/lib/settings/{defaults,validate,migrate}.ts | Persistence, versioning, advanced debug and local processing options | Separate native preferences and queue schema. No import of web storage or browser debugging UI | Adapted. Browser migration unsupported |
| web/src/lib/i18n, haptics.ts, routes/settings | Language, theme, reduced motion/transparency, haptics, queue auto-open, remux tab, analytics choices | Native glass components and theme choices. New labels are English. No new analytics. Dedicated web accessibility toggles and localization parity remain open | Adapted in part. RTL, large-font and TalkBack evidence pending |
| web/src/routes/{about,updates,donate}, web/static | Site pages, version notices, install manifest, branding, fonts and mascots | No website copy or branding. Existing MeeTube update flow remains separate | Unsupported or excluded for licensing and product scope |
| api/src/core/env.js, api/src/store, docs/api-env-variables.md | Redis, cluster, session rate limits, hot configuration, API keys, optional upstream-specific account settings and proxy control | One isolated worker, static configuration, scoped key files, filtered network required for online use | Backend. Multi-replica state, dynamic env changes, upstream sessions and online egress unverified |
| Dockerfile, docs/run-an-instance.md, protect-an-instance.md | Packaging, limits, operating model | Digest-pinned Compose, HTTPS, health, rejection controls and redacted proxy events | Implemented in isolated lab. See [deployment](COBALT_DEPLOYMENT.md) for limits and open operational gates |

## Version 11.2 changes retained in the audit

The June 30, 2025 changelog enabled preferred processing for capable browsers, introduced the three local-processing modes, expanded response metadata and added cover handling for YouTube and SoundCloud. Native processing remains optional and narrower. Browser cover cropping is absent. The release listed YouTube, Twitter, TikTok, Vimeo, Loom, VK and Rutube subtitle paths. Both upstream matching code and the current schema were inspected. Per-service updates included Vimeo groups, YouTube /v, TikTok shares, VK links, unavailable Pinterest pins, YouTube dub selection and HLS deprecation. It also documents SoundCloud HLS repairs, filename/container choices, older browser and Safari worker fixes, queue layout, translations, RTL notices, dynamic environment loading and the session limit variable rename. Obsolete twitterGif and tiktokH265 fields are excluded. A changelog entry cannot establish present service access.

## Evidence and remaining gates

Run `python3 -B test_backend.py`, `python3 -B registry.py /path/to/cobalt --check` and the [isolated lab](COBALT_DEPLOYMENT.md) from the backend directory. The static registry test executes the generated Java, covering 323 positive and negative lookup cases. Backend smoke verifies the wire contract. A separate [provider test](evidence/core6.txt) ran the production Java protocol and transfer client on a JVM with fixture-only trust and DNS. An authorized live service call, an Android end-to-end transfer into MediaStore and playback, every device and locale combination, every live extractor, all codecs, complete commercial license review and a full-day soak remain separate acceptance gates.

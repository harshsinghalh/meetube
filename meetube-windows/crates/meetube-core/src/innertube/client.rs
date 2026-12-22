use std::collections::HashSet;
use std::sync::{Arc, RwLock};
use std::time::Duration;

use anyhow::Result;
use chrono::Utc;
use regex::Regex;
use reqwest::Client;
use serde_json::{json, Value};

use crate::innertube::cipher::{apply_cipher_ops, parse_player_cipher_ops, parse_signature_cipher, CipherOp};
use crate::innertube::formats::{select_best_audio, select_best_progressive, select_best_video};
use crate::innertube::planner::{ClientLane, PhoneSourcePlanner};
use crate::innertube::potoken::PoTokenStore;
use crate::models::{
    CaptionTrack, ChannelInfo, Chapter, CommentItem, HeatmapPoint, PlaybackStreams, StreamFormat,
    TranscriptCue, VideoCard,
};

pub struct InnerTubeClient {
    http: Client,
    pub media_http: Client,
    pub planner: PhoneSourcePlanner,
    pub potoken: PoTokenStore,
    cipher_ops: RwLock<Option<Vec<CipherOp>>>,
}

impl InnerTubeClient {
    pub fn new() -> Result<Self> {
        let http = Client::builder()
            .http2_keep_alive_interval(Duration::from_secs(10))
            .http2_keep_alive_timeout(Duration::from_secs(20))
            .timeout(Duration::from_secs(15))
            .pool_max_idle_per_host(16)
            .cookie_store(true)
            .build()?;

        // Separate MediaHttpClient without InnerTube interceptors/cookies (matches CLAUDE.md rule)
        let media_http = Client::builder()
            .timeout(Duration::from_secs(30))
            .connect_timeout(Duration::from_secs(8))
            .pool_max_idle_per_host(24)
            .build()?;

        Ok(Self {
            http,
            media_http,
            planner: PhoneSourcePlanner::new(),
            potoken: PoTokenStore::new(),
            cipher_ops: RwLock::new(None),
        })
    }

    pub fn http(&self) -> &Client {
        &self.http
    }

    async fn post_youtubei(&self, host: &str, endpoint: &str, lane: ClientLane, body: Value) -> Result<Value> {
        let url = format!("{host}/youtubei/v1/{endpoint}?prettyPrint=false");
        let mut req = self
            .http
            .post(&url)
            .header("Content-Type", "application/json")
            .header("User-Agent", lane.user_agent())
            .header("X-YouTube-Client-Name", lane.client_name_id())
            .header("X-YouTube-Client-Version", lane.client_version())
            .header("Accept-Language", "en-US,en;q=0.9");
        if lane.is_web_client() {
            req = req
                .header("Origin", host)
                .header("Referer", format!("{host}/"));
        }
        if let Some(vd) = self.potoken.peek_visitor_data() {
            req = req.header("X-Goog-Visitor-Id", vd);
        }
        let resp = req.json(&body).send().await?;
        let status = resp.status();
        if !status.is_success() {
            anyhow::bail!("InnerTube {endpoint} returned HTTP {status}");
        }
        Ok(resp.json().await?)
    }

    pub async fn fetch_home_feed(&self, topic: Option<&str>) -> Result<Vec<VideoCard>> {
        let vd = self.potoken.ensure_visitor_data(&self.http).await;
        // Use search with rich curated topic fallback when anonymous /browse returns empty guide
        let query = match topic.unwrap_or("All") {
            "All" | "Explore" => "4K HDR technology music documentary gaming",
            "Shorts" => "#shorts trending",
            "Music" => "official music video 4K",
            "Gaming" => "gaming trailer review 60fps",
            "Tech" => "programming rust systems architecture review",
            "Live" => "live stream music news",
            "Podcasts" => "podcast interview full episode",
            "Cinema" => "4K cinema short film blender open movie",
            other => other,
        };

        if topic.is_none() || topic == Some("All") {
            let body = json!({
                "context": ClientLane::Web.context_json(vd.as_deref()),
                "browseId": "FEwhat_to_watch"
            });
            if let Ok(data) = self.post_youtubei("https://www.youtube.com", "browse", ClientLane::Web, body).await {
                let mut cards = Vec::new();
                collect_video_cards(&data, &mut cards, &mut HashSet::new(), false);
                if cards.len() >= 6 {
                    return Ok(cards.into_iter().take(40).collect());
                }
            }
        }

        let filter = if topic == Some("Live") {
            Some("live")
        } else if topic == Some("Shorts") {
            Some("shorts")
        } else {
            None
        };
        self.search(query, filter).await
    }

    pub async fn fetch_shorts_feed(&self) -> Result<Vec<VideoCard>> {
        let mut cards = self.search("shorts trending viral 60 seconds", Some("videos")).await?;
        for c in &mut cards {
            c.is_short = true;
        }
        Ok(cards)
    }

    pub async fn fetch_music_home(&self, section: &str) -> Result<Vec<VideoCard>> {
        let q = match section {
            "explore" => "new music releases trending official audio",
            "reels" => "music shorts visualizer electronic indie pop",
            "focus" => "lofi chill beats ambient study music",
            "workout" => "energetic electronic rock hip hop workout mix",
            _ => "M83 Midnight City The Weeknd Blinding Lights Daft Punk Get Lucky official audio",
        };
        let mut cards = self.search(q, Some("videos")).await?;
        for c in &mut cards {
            c.is_music = true;
        }
        Ok(cards)
    }

    pub async fn search(&self, query: &str, filter: Option<&str>) -> Result<Vec<VideoCard>> {
        let vd = self.potoken.ensure_visitor_data(&self.http).await;
        let mut body = json!({
            "context": ClientLane::Web.context_json(vd.as_deref()),
            "query": query,
        });
        // Standard YouTube search params protobuf base64 strings
        let params_opt = match filter.unwrap_or("all").to_ascii_lowercase().as_str() {
            "videos" | "video" => Some("EgIQAQ%3D%3D"),
            "channels" | "channel" => Some("EgIQAg%3D%3D"),
            "playlists" | "playlist" => Some("EgIQAw%3D%3D"),
            "movies" | "movie" => Some("EgIQBA%3D%3D"),
            "live" => Some("EgJAAQ%3D%3D"),
            "shorts" => Some("EgIYAQ%3D%3D"),
            _ => None,
        };
        if let Some(p) = params_opt {
            let decoded = urlencoding::decode(p).unwrap_or_default().into_owned();
            body["params"] = Value::String(decoded);
        }

        let data = self.post_youtubei("https://www.youtube.com", "search", ClientLane::Web, body).await?;
        let mut cards = Vec::new();
        let force_short = matches!(filter, Some("shorts"));
        collect_video_cards(&data, &mut cards, &mut HashSet::new(), force_short);
        Ok(cards.into_iter().take(40).collect())
    }

    pub async fn search_suggestions(&self, query: &str) -> Result<Vec<String>> {
        if query.trim().is_empty() {
            return Ok(Vec::new());
        }
        let url = format!(
            "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q={}",
            urlencoding::encode(query)
        );
        let text = self.http.get(&url).send().await?.text().await?;
        // JSONP: window.google.ac.h([..., [[suggestion, ...], ...]])
        let start = text.find('(').map(|i| i + 1).unwrap_or(0);
        let end = text.rfind(')').unwrap_or(text.len());
        if start >= end {
            return Ok(Vec::new());
        }
        let val: Value = serde_json::from_str(&text[start..end]).unwrap_or(Value::Null);
        let mut out = Vec::new();
        if let Some(arr) = val.get(1).and_then(|v| v.as_array()) {
            for item in arr.iter().take(10) {
                if let Some(s) = item.get(0).and_then(|v| v.as_str()) {
                    out.push(s.to_string());
                }
            }
        }
        Ok(out)
    }

    pub async fn resolve_player(&self, video_id: &str, music_mode: bool, max_height: u32, preferred_codec: &str) -> Result<PlaybackStreams> {
        let vd = self.potoken.ensure_visitor_data(&self.http).await;
        let lanes = self.planner.ordered_lanes(music_mode);
        let mut last_err: Option<anyhow::Error> = None;

        for lane in lanes {
            let mut body = json!({
                "context": lane.context_json(vd.as_deref()),
                "videoId": video_id,
                "contentCheckOk": true,
                "racyCheckOk": true,
            });
            if matches!(lane, ClientLane::TvSimplyEmbedded | ClientLane::WebEmbedded) {
                body["playbackContext"] = json!({
                    "contentPlaybackContext": {
                        "signatureTimestamp": 20073
                    }
                });
            }
            let host = if matches!(lane, ClientLane::WebRemix) {
                "https://music.youtube.com"
            } else {
                "https://www.youtube.com"
            };
            match self.post_youtubei(host, "player", lane, body).await {
                Ok(data) => {
                    let status = data
                        .pointer("/playabilityStatus/status")
                        .and_then(|v| v.as_str())
                        .unwrap_or("");
                    if status != "OK" {
                        let reason = data
                            .pointer("/playabilityStatus/reason")
                            .and_then(|v| v.as_str())
                            .unwrap_or(status);
                        last_err = Some(anyhow::anyhow!("{}: {}", lane.name(), reason));
                        self.planner.mark_forbidden(lane);
                        continue;
                    }

                    let mut formats = Vec::new();
                    let streaming = &data["streamingData"];
                    let expires_in = streaming["expiresInSeconds"]
                        .as_str()
                        .and_then(|s| s.parse::<i64>().ok())
                        .unwrap_or(21600);
                    let hls = streaming["hlsManifestUrl"].as_str().map(|s| s.to_string());

                    for (arr_key, is_prog) in [("formats", true), ("adaptiveFormats", false)] {
                        if let Some(arr) = streaming[arr_key].as_array() {
                            for raw in arr {
                                if let Some(fmt) = self.parse_format(raw, is_prog).await {
                                    formats.push(fmt);
                                }
                            }
                        }
                    }

                    if formats.is_empty() && hls.is_none() {
                        last_err = Some(anyhow::anyhow!("{}: no playable formats", lane.name()));
                        self.planner.mark_forbidden(lane);
                        continue;
                    }

                    let vd_meta = &data["videoDetails"];
                    let title = vd_meta["title"].as_str().unwrap_or("Untitled").to_string();
                    let author = vd_meta["author"].as_str().unwrap_or("Unknown").to_string();
                    let channel_id = vd_meta["channelId"].as_str().unwrap_or_default().to_string();
                    let duration_sec = vd_meta["lengthSeconds"]
                        .as_str()
                        .and_then(|s| s.parse::<f64>().ok())
                        .unwrap_or(0.0);
                    let is_live = vd_meta["isLive"].as_bool().unwrap_or(false)
                        || vd_meta["isLiveContent"].as_bool().unwrap_or(false);
                    let view_count = vd_meta["viewCount"]
                        .as_str()
                        .and_then(|s| s.parse::<u64>().ok())
                        .unwrap_or(0);
                    let thumbnail_url = pick_best_thumb(&vd_meta["thumbnail"]["thumbnails"])
                        .unwrap_or_else(|| format!("https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"));

                    let mut captions = Vec::new();
                    if let Some(tracks) = data
                        .pointer("/captions/playerCaptionsTracklistRenderer/captionTracks")
                        .and_then(|v| v.as_array())
                    {
                        for t in tracks {
                            if let Some(base_url) = t["baseUrl"].as_str() {
                                let name = read_text(&t["name"]);
                                let lang_code = t["languageCode"].as_str().unwrap_or("en").to_string();
                                let is_auto = t["kind"].as_str() == Some("asr");
                                captions.push(CaptionTrack {
                                    lang_code,
                                    name: if name.is_empty() { "Captions".into() } else { name },
                                    base_url: base_url.to_string(),
                                    is_auto,
                                });
                            }
                        }
                    }

                    let best_video_itag = select_best_video(&formats, max_height, preferred_codec).map(|f| f.itag);
                    let best_audio_itag = select_best_audio(&formats, "opus").map(|f| f.itag);
                    let best_progressive_itag = select_best_progressive(&formats, max_height).map(|f| f.itag);

                    self.planner.mark_good(lane);
                    return Ok(PlaybackStreams {
                        video_id: video_id.to_string(),
                        client_used: lane.name().to_string(),
                        title,
                        author,
                        channel_id,
                        thumbnail_url,
                        duration_sec,
                        is_live,
                        view_count,
                        hls_manifest_url: hls,
                        formats,
                        captions,
                        best_video_itag,
                        best_audio_itag,
                        best_progressive_itag,
                        expires_at: Utc::now().timestamp() + expires_in,
                        local_download_id: None,
                    });
                }
                Err(e) => {
                    last_err = Some(e);
                    self.planner.mark_forbidden(lane);
                }
            }
        }

        Err(last_err.unwrap_or_else(|| anyhow::anyhow!("All InnerTube player lanes failed for {video_id}")))
    }

    async fn parse_format(&self, raw: &Value, is_progressive: bool) -> Option<StreamFormat> {
        let mut stream_url = raw["url"].as_str().map(|s| s.to_string());
        if stream_url.is_none() {
            if let Some(cipher) = raw["signatureCipher"].as_str().or_else(|| raw["cipher"].as_str()) {
                let (base, sp, sig) = parse_signature_cipher(cipher)?;
                let ops = self.ensure_cipher_ops().await?;
                let deciphered = apply_cipher_ops(&sig, &ops);
                let sep = if base.contains('?') { '&' } else { '?' };
                stream_url = Some(format!("{base}{sep}{sp}={}", urlencoding::encode(&deciphered)));
            }
        }
        let url = stream_url?;
        let mime_raw = raw["mimeType"].as_str().unwrap_or("");
        let (mime_type, codecs) = if let Some((m, rest)) = mime_raw.split_once(';') {
            let c = rest
                .trim()
                .trim_start_matches("codecs=")
                .trim_matches('"')
                .to_string();
            (m.trim().to_string(), c)
        } else {
            (mime_raw.to_string(), String::new())
        };
        let is_video = mime_type.starts_with("video/");
        let is_audio = mime_type.starts_with("audio/") || is_progressive;
        let quality_label = raw["qualityLabel"].as_str().unwrap_or("").to_string();
        let is_hdr = quality_label.contains("HDR")
            || raw.pointer("/colorInfo/transferCharacteristics").and_then(|v| v.as_str()).is_some();
        Some(StreamFormat {
            itag: raw["itag"].as_u64()? as u32,
            url,
            mime_type,
            codecs,
            quality_label,
            width: raw["width"].as_u64().map(|v| v as u32),
            height: raw["height"].as_u64().map(|v| v as u32),
            fps: raw["fps"].as_u64().map(|v| v as u32),
            bitrate: raw["bitrate"].as_u64().unwrap_or(0),
            content_length: raw["contentLength"].as_str().and_then(|s| s.parse().ok()),
            is_video,
            is_audio,
            is_progressive,
            is_hdr,
            audio_quality: raw["audioQuality"].as_str().map(|s| s.to_string()),
        })
    }

    async fn ensure_cipher_ops(&self) -> Option<Vec<CipherOp>> {
        if let Ok(g) = self.cipher_ops.read() {
            if let Some(ops) = g.clone() {
                return Some(ops);
            }
        }
        let html = self
            .http
            .get("https://www.youtube.com/iframe_api")
            .send()
            .await
            .ok()?
            .text()
            .await
            .ok()?;
        let re = Regex::new(r#"player\\?/([a-f0-9]{8})\\?/"#).ok()?;
        let hash = re.captures(&html)?.get(1)?.as_str();
        let js_url = format!("https://www.youtube.com/s/player/{hash}/player_ias.vflset/en_US/base.js");
        let js = self.http.get(&js_url).send().await.ok()?.text().await.ok()?;
        let ops = parse_player_cipher_ops(&js)?;
        if let Ok(mut g) = self.cipher_ops.write() {
            *g = Some(ops.clone());
        }
        Some(ops)
    }

    pub async fn fetch_next(&self, video_id: &str) -> Result<(String, String, String, String, String, String, Vec<Chapter>, Vec<HeatmapPoint>, Vec<VideoCard>, Vec<CommentItem>)> {
        let vd = self.potoken.ensure_visitor_data(&self.http).await;
        let body = json!({
            "context": ClientLane::Web.context_json(vd.as_deref()),
            "videoId": video_id,
        });
        let data = self.post_youtubei("https://www.youtube.com", "next", ClientLane::Web, body).await?;
        let primary = data
            .pointer("/contents/twoColumnWatchNextResults/results/results/contents/0/videoPrimaryInfoRenderer")
            .unwrap_or(&Value::Null);
        let secondary = data
            .pointer("/contents/twoColumnWatchNextResults/results/results/contents/1/videoSecondaryInfoRenderer")
            .unwrap_or(&Value::Null);

        let title = read_text(&primary["title"]);
        let view_count_text = read_text(&primary["viewCount"]["videoViewCountRenderer"]["viewCount"]);
        let published_text = read_text(&primary["dateText"]);
        let like_count_text = find_like_text(primary).unwrap_or_else(|| "Like".into());
        let description = read_text(&secondary["attributedDescription"])
            .chars()
            .take(4000)
            .collect::<String>();
        let subscriber_text = read_text(&secondary["owner"]["videoOwnerRenderer"]["subscriberCountText"]);

        let mut chapters = parse_chapters(&data);
        if chapters.is_empty() {
            chapters = parse_chapters_from_description(&description);
        }
        let heatmap = parse_heatmap(&data);

        let mut related = Vec::new();
        if let Some(sec_results) = data.pointer("/contents/twoColumnWatchNextResults/secondaryResults/secondaryResults/results") {
            collect_video_cards(sec_results, &mut related, &mut HashSet::new(), false);
        }

        // Fetch comments via continuation token if available
        let mut comments = Vec::new();
        if let Some(token) = find_comment_continuation(&data) {
            if let Ok(c_data) = self
                .post_youtubei(
                    "https://www.youtube.com",
                    "next",
                    ClientLane::Web,
                    json!({
                        "context": ClientLane::Web.context_json(vd.as_deref()),
                        "continuation": token,
                    }),
                )
                .await
            {
                collect_comments(&c_data, &mut comments);
            }
        }

        Ok((
            title,
            description,
            view_count_text,
            like_count_text,
            published_text,
            subscriber_text,
            chapters,
            heatmap,
            related.into_iter().take(24).collect(),
            comments.into_iter().take(30).collect(),
        ))
    }

    pub async fn fetch_transcript(&self, base_url: &str) -> Result<Vec<TranscriptCue>> {
        let sep = if base_url.contains('?') { '&' } else { '?' };
        let url = format!("{base_url}{sep}fmt=json3");
        let data: Value = self.http.get(&url).send().await?.json().await?;
        let mut cues = Vec::new();
        if let Some(events) = data["events"].as_array() {
            for ev in events {
                let start_ms = ev["tStartMs"].as_f64().unwrap_or(0.0);
                let dur_ms = ev["dDurationMs"].as_f64().unwrap_or(2000.0);
                let mut text = String::new();
                if let Some(segs) = ev["segs"].as_array() {
                    for s in segs {
                        if let Some(utf8) = s["utf8"].as_str() {
                            text.push_str(utf8);
                        }
                    }
                }
                let cleaned = text.replace('\n', " ").trim().to_string();
                if !cleaned.is_empty() {
                    cues.push(TranscriptCue {
                        start_sec: start_ms / 1000.0,
                        end_sec: (start_ms + dur_ms) / 1000.0,
                        text: cleaned,
                    });
                }
            }
        }
        Ok(cues)
    }

    pub async fn fetch_channel(&self, channel_id: &str) -> Result<ChannelInfo> {
        let vd = self.potoken.ensure_visitor_data(&self.http).await;
        let body = json!({
            "context": ClientLane::Web.context_json(vd.as_deref()),
            "browseId": channel_id,
        });
        let data = self.post_youtubei("https://www.youtube.com", "browse", ClientLane::Web, body).await?;
        let meta = &data["metadata"]["channelMetadataRenderer"];
        let header = &data["header"]["c4TabbedHeaderRenderer"];
        let title = meta["title"].as_str().unwrap_or("Channel").to_string();
        let handle = read_text(&header["channelHandleText"]);
        let description = meta["description"].as_str().unwrap_or_default().to_string();
        let subscriber_text = read_text(&header["subscriberCountText"]);
        let video_count_text = read_text(&header["videosCountText"]);
        let avatar_url = pick_best_thumb(&meta["avatar"]["thumbnails"]);
        let banner_url = pick_best_thumb(&header["banner"]["thumbnails"]);

        let mut videos = Vec::new();
        collect_video_cards(&data, &mut videos, &mut HashSet::new(), false);
        let shorts = videos.iter().filter(|v| v.is_short).cloned().collect();
        let regular = videos.into_iter().filter(|v| !v.is_short).take(30).collect();

        Ok(ChannelInfo {
            channel_id: channel_id.to_string(),
            title,
            handle,
            description,
            subscriber_text,
            video_count_text,
            avatar_url,
            banner_url,
            videos: regular,
            shorts,
            playlists: Vec::new(),
        })
    }

    pub async fn warm_visitor_data(self: Arc<Self>) {
        let _ = self.potoken.ensure_visitor_data(&self.http).await;
    }
}

fn read_text(val: &Value) -> String {
    if let Some(s) = val.as_str() {
        return s.to_string();
    }
    if let Some(s) = val.get("simpleText").and_then(|v| v.as_str()) {
        return s.to_string();
    }
    if let Some(s) = val.get("content").and_then(|v| v.as_str()) {
        return s.to_string();
    }
    if let Some(runs) = val.get("runs").and_then(|v| v.as_array()) {
        let mut out = String::new();
        for r in runs {
            if let Some(t) = r.get("text").and_then(|v| v.as_str()) {
                out.push_str(t);
            }
        }
        return out;
    }
    String::new()
}

fn pick_best_thumb(val: &Value) -> Option<String> {
    let arr = val.as_array()?;
    let best = arr
        .iter()
        .max_by_key(|t| t["width"].as_u64().unwrap_or(0))?;
    best["url"].as_str().map(|s| {
        if s.starts_with("//") {
            format!("https:{s}")
        } else {
            s.to_string()
        }
    })
}

fn parse_duration_text(text: &str) -> f64 {
    let parts: Vec<f64> = text
        .split(':')
        .filter_map(|p| p.trim().parse::<f64>().ok())
        .collect();
    match parts.len() {
        3 => parts[0] * 3600.0 + parts[1] * 60.0 + parts[2],
        2 => parts[0] * 60.0 + parts[1],
        1 => parts[0],
        _ => 0.0,
    }
}

fn collect_video_cards(val: &Value, out: &mut Vec<VideoCard>, seen: &mut HashSet<String>, force_short: bool) {
    match val {
        Value::Object(map) => {
            if let Some(lm) = map.get("lockupViewModel") {
                if let Some(id) = lm["contentId"].as_str() {
                    if id.len() == 11 && seen.insert(id.to_string()) {
                        let title = lm
                            .pointer("/metadata/lockupMetadataViewModel/title/content")
                            .and_then(|x| x.as_str())
                            .unwrap_or("")
                            .to_string();
                        let author = lm
                            .pointer("/metadata/lockupMetadataViewModel/metadata/contentMetadataViewModel/metadataRows/0/metadataParts/0/text/content")
                            .and_then(|x| x.as_str())
                            .unwrap_or("YouTube Creator")
                            .to_string();
                        let view_count_text = lm
                            .pointer("/metadata/lockupMetadataViewModel/metadata/contentMetadataViewModel/metadataRows/1/metadataParts/0/text/content")
                            .and_then(|x| x.as_str())
                            .unwrap_or("")
                            .to_string();
                        let published_text = lm
                            .pointer("/metadata/lockupMetadataViewModel/metadata/contentMetadataViewModel/metadataRows/1/metadataParts/1/text/content")
                            .and_then(|x| x.as_str())
                            .unwrap_or("")
                            .to_string();
                        let thumb = lm
                            .pointer("/contentImage/thumbnailViewModel/image/sources")
                            .and_then(pick_best_thumb)
                            .unwrap_or_else(|| format!("https://i.ytimg.com/vi/{id}/hqdefault.jpg"));
                        let duration_text = lm
                            .pointer("/contentImage/thumbnailViewModel/overlays/0/thumbnailOverlayTimeStatusRenderer/text")
                            .or_else(|| lm.pointer("/contentImage/thumbnailViewModel/overlays/0/thumbnailBottomOverlayViewModel/badges/0/thumbnailBadgeViewModel/text"))
                            .map(read_text)
                            .unwrap_or_default();
                        if !title.is_empty() {
                            out.push(VideoCard {
                                video_id: id.to_string(),
                                title,
                                author,
                                channel_id: String::new(),
                                channel_avatar: None,
                                thumbnail_url: thumb,
                                duration_sec: parse_duration_text(&duration_text),
                                duration_text,
                                view_count_text,
                                published_text,
                                is_live: false,
                                is_short: force_short,
                                is_music: false,
                                quality_badge: None,
                                description_snippet: None,
                            });
                        }
                    }
                }
            }
            for key in ["videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "reelItemRenderer"] {
                if let Some(v) = map.get(key) {
                    if let Some(id) = v["videoId"].as_str() {
                        if seen.insert(id.to_string()) {
                            let title = read_text(&v["title"]).if_empty_else(|| read_text(&v["headline"]));
                            let author = read_text(&v["ownerText"])
                                .if_empty_else(|| read_text(&v["longBylineText"]))
                                .if_empty_else(|| read_text(&v["shortBylineText"]));
                            let channel_id = v
                                .pointer("/ownerText/runs/0/navigationEndpoint/browseEndpoint/browseId")
                                .or_else(|| v.pointer("/shortBylineText/runs/0/navigationEndpoint/browseEndpoint/browseId"))
                                .and_then(|x| x.as_str())
                                .unwrap_or_default()
                                .to_string();
                            let channel_avatar = v
                                .pointer("/channelThumbnailSupportedRenderers/channelThumbnailWithLinkRenderer/thumbnail/thumbnails")
                                .and_then(pick_best_thumb);
                            let thumb = pick_best_thumb(&v["thumbnail"]["thumbnails"])
                                .unwrap_or_else(|| format!("https://i.ytimg.com/vi/{id}/hqdefault.jpg"));
                            let duration_text = read_text(&v["lengthText"]);
                            let duration_sec = parse_duration_text(&duration_text);
                            let view_count_text = read_text(&v["shortViewCountText"])
                                .if_empty_else(|| read_text(&v["viewCountText"]));
                            let published_text = read_text(&v["publishedTimeText"]);
                            let is_live = duration_text.is_empty()
                                && (view_count_text.to_ascii_lowercase().contains("watching")
                                    || v.pointer("/badges/0/metadataBadgeRenderer/style").and_then(|s| s.as_str()) == Some("BADGE_STYLE_TYPE_LIVE_NOW"));
                            let is_short = force_short || key == "reelItemRenderer" || (duration_sec > 0.0 && duration_sec <= 62.0 && title.to_ascii_lowercase().contains("#short"));
                            let quality_badge = if title.to_ascii_uppercase().contains("4K") || title.to_ascii_uppercase().contains("2160P") {
                                Some("4K".into())
                            } else if is_live {
                                Some("LIVE".into())
                            } else {
                                None
                            };
                            if !title.is_empty() {
                                out.push(VideoCard {
                                    video_id: id.to_string(),
                                    title,
                                    author: if author.is_empty() { "YouTube Creator".into() } else { author },
                                    channel_id,
                                    channel_avatar,
                                    thumbnail_url: thumb,
                                    duration_text: if is_live { "LIVE".into() } else { duration_text },
                                    duration_sec,
                                    view_count_text,
                                    published_text,
                                    is_live,
                                    is_short,
                                    is_music: false,
                                    quality_badge,
                                    description_snippet: None,
                                });
                            }
                        }
                    }
                }
            }
            for child in map.values() {
                collect_video_cards(child, out, seen, force_short);
            }
        }
        Value::Array(arr) => {
            for item in arr {
                collect_video_cards(item, out, seen, force_short);
            }
        }
        _ => {}
    }
}

fn find_like_text(primary: &Value) -> Option<String> {
    let raw = primary.to_string();
    let re = Regex::new(r#""accessibilityText":"like this video along with ([^"]+)"#).ok()?;
    re.captures(&raw)
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().replace(" other people", ""))
}

fn parse_chapters(data: &Value) -> Vec<Chapter> {
    let mut chapters = Vec::new();
    let raw_markers = data
        .pointer("/playerOverlays/playerOverlayRenderer/decoratedPlayerBarRenderer/decoratedPlayerBarRenderer/playerBar/multiMarkersPlayerBarRenderer/markersMap")
        .and_then(|v| v.as_array());
    if let Some(maps) = raw_markers {
        for m in maps {
            if let Some(arr) = m.pointer("/value/chapters").and_then(|v| v.as_array()) {
                for c in arr {
                    let cr = &c["chapterRenderer"];
                    let title = read_text(&cr["title"]);
                    let start_ms = cr["timeRangeStartMillis"].as_f64().unwrap_or(0.0);
                    let thumb = pick_best_thumb(&cr["thumbnail"]["thumbnails"]);
                    if !title.is_empty() {
                        chapters.push(Chapter {
                            title,
                            start_sec: start_ms / 1000.0,
                            thumbnail_url: thumb,
                        });
                    }
                }
            }
        }
    }
    chapters
}

fn parse_chapters_from_description(desc: &str) -> Vec<Chapter> {
    let re = match Regex::new(r"(?m)^\s*(?:(\d{1,2}):)?(\d{1,2}):(\d{2})\s+[-–—:]?\s*(.+)$") {
        Ok(r) => r,
        Err(_) => return Vec::new(),
    };
    let mut out = Vec::new();
    for cap in re.captures_iter(desc) {
        let h = cap.get(1).and_then(|m| m.as_str().parse::<f64>().ok()).unwrap_or(0.0);
        let m = cap.get(2).and_then(|m| m.as_str().parse::<f64>().ok()).unwrap_or(0.0);
        let s = cap.get(3).and_then(|m| m.as_str().parse::<f64>().ok()).unwrap_or(0.0);
        let title = cap.get(4).map(|x| x.as_str().trim().to_string()).unwrap_or_default();
        if !title.is_empty() && title.len() <= 80 {
            out.push(Chapter {
                title,
                start_sec: h * 3600.0 + m * 60.0 + s,
                thumbnail_url: None,
            });
        }
    }
    if out.len() >= 2 { out } else { Vec::new() }
}

fn parse_heatmap(data: &Value) -> Vec<HeatmapPoint> {
    let mut out = Vec::new();
    if let Some(maps) = data
        .pointer("/playerOverlays/playerOverlayRenderer/decoratedPlayerBarRenderer/decoratedPlayerBarRenderer/playerBar/multiMarkersPlayerBarRenderer/markersMap")
        .and_then(|v| v.as_array())
    {
        for m in maps {
            if m["key"].as_str() == Some("HEATSEEKER") {
                if let Some(markers) = m.pointer("/value/heatmap/heatmapRenderer/heatMarkers").and_then(|v| v.as_array()) {
                    for mk in markers {
                        let r = &mk["heatMarkerRenderer"];
                        out.push(HeatmapPoint {
                            start_sec: r["timeRangeStartMillis"].as_f64().unwrap_or(0.0) / 1000.0,
                            duration_sec: r["markerDurationMillis"].as_f64().unwrap_or(1000.0) / 1000.0,
                            intensity: r["heatMarkerIntensityScoreNormalized"].as_f64().unwrap_or(0.0),
                        });
                    }
                }
            }
        }
    }
    out
}

fn find_comment_continuation(data: &Value) -> Option<String> {
    if let Some(contents) = data
        .pointer("/contents/twoColumnWatchNextResults/results/results/contents")
        .and_then(|v| v.as_array())
    {
        for c in contents {
            if let Some(tok) = c
                .pointer("/itemSectionRenderer/contents/0/continuationItemRenderer/continuationEndpoint/continuationCommand/token")
                .and_then(|v| v.as_str())
            {
                return Some(tok.to_string());
            }
        }
    }
    None
}

fn collect_comments(val: &Value, out: &mut Vec<CommentItem>) {
    match val {
        Value::Object(map) => {
            if let Some(c) = map.get("commentRenderer") {
                let text = read_text(&c["contentText"]);
                let author = read_text(&c["authorText"]);
                let id = c["commentId"].as_str().unwrap_or_default().to_string();
                let published_text = read_text(&c["publishedTimeText"]);
                let like_count_text = read_text(&c["voteCount"]);
                let reply_count = c["replyCount"].as_u64().unwrap_or(0) as u32;
                let avatar_url = pick_best_thumb(&c["authorThumbnail"]["thumbnails"]);
                let is_creator = c["authorIsChannelOwner"].as_bool().unwrap_or(false);
                if !text.is_empty() {
                    let timestamp_sec = extract_first_timestamp(&text);
                    out.push(CommentItem {
                        id,
                        author,
                        avatar_url,
                        text,
                        published_text,
                        like_count_text,
                        reply_count,
                        is_creator,
                        timestamp_sec,
                    });
                }
            }
            for child in map.values() {
                collect_comments(child, out);
            }
        }
        Value::Array(arr) => {
            for item in arr {
                collect_comments(item, out);
            }
        }
        _ => {}
    }
}

fn extract_first_timestamp(text: &str) -> Option<f64> {
    let re = Regex::new(r"\b(\d{1,2}):(\d{2})\b").ok()?;
    let cap = re.captures(text)?;
    let m = cap.get(1)?.as_str().parse::<f64>().ok()?;
    let s = cap.get(2)?.as_str().parse::<f64>().ok()?;
    Some(m * 60.0 + s)
}

trait IfEmptyExt {
    fn if_empty_else<F: FnOnce() -> String>(self, f: F) -> String;
}
impl IfEmptyExt for String {
    fn if_empty_else<F: FnOnce() -> String>(self, f: F) -> String {
        if self.is_empty() { f() } else { self }
    }
}

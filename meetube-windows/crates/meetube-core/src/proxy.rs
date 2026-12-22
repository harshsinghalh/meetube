use std::collections::HashMap;
use std::net::SocketAddr;
use std::sync::Arc;

use axum::body::Body;
use axum::extract::{Path, Query, State};
use axum::http::{header, HeaderMap, HeaderValue, StatusCode};
use axum::response::{IntoResponse, Response};
use axum::routing::{delete, get, post};
use axum::{Json, Router};
use chrono::Utc;
use futures_util::TryStreamExt;
use serde::Deserialize;
use serde_json::{json, Value};
use sysinfo::System;
use tokio::io::{AsyncReadExt, AsyncSeekExt};
use tokio::sync::RwLock;
use tokio_util_compat::ReaderStream;
use tower_http::cors::{Any, CorsLayer};

use crate::innertube::auth;
use crate::innertube::formats::{select_best_audio, select_best_progressive, select_best_video};
use crate::integrations::{dearrow, lyrics, ryd, sponsorblock};
use crate::models::{
    DiagnosticsInfo, DownloadRequest, HistoryItem, PlaybackStreams, PlaylistItem,
    StressSeedRequest, SubscriptionRecord, VideoDetails,
};
use crate::AppContext;

pub struct ProxyHandle {
    pub addr: SocketAddr,
    pub base_url: String,
}

#[derive(Clone)]
struct ServerState {
    ctx: Arc<AppContext>,
    stream_cache: Arc<RwLock<HashMap<String, PlaybackStreams>>>,
}

pub async fn start_server(ctx: Arc<AppContext>, port: u16) -> anyhow::Result<ProxyHandle> {
    let state = ServerState {
        ctx: ctx.clone(),
        stream_cache: Arc::new(RwLock::new(HashMap::new())),
    };

    // Pre-warm visitorData in background (non-blocking)
    tokio::spawn(ctx.innertube.clone().warm_visitor_data());

    let cors = CorsLayer::new()
        .allow_origin(Any)
        .allow_methods(Any)
        .allow_headers(Any)
        .expose_headers(Any);

    let app = Router::new()
        .route("/api/health", get(api_health))
        .route("/api/diagnostics", get(api_diagnostics))
        .route("/api/feed", get(api_feed))
        .route("/api/shorts", get(api_shorts))
        .route("/api/music", get(api_music))
        .route("/api/search", get(api_search))
        .route("/api/suggestions", get(api_suggestions))
        .route("/api/video/:video_id", get(api_video_details))
        .route("/api/streams/:video_id", get(api_streams))
        .route("/api/transcript", get(api_transcript))
        .route("/api/sponsorblock/:video_id", get(api_sponsorblock))
        .route("/api/ryd/:video_id", get(api_ryd))
        .route("/api/dearrow/:video_id", get(api_dearrow))
        .route("/api/lyrics", get(api_lyrics))
        .route("/api/channel/:channel_id", get(api_channel))
        .route("/api/history", get(api_list_history).post(api_add_history).delete(api_clear_history))
        .route("/api/history/:video_id", delete(api_remove_history))
        .route("/api/playlists", get(api_list_playlists).post(api_create_playlist))
        .route("/api/playlists/:id/items", get(api_get_playlist_items).post(api_add_playlist_item))
        .route("/api/playlists/:id/items/:video_id", delete(api_remove_playlist_item))
        .route("/api/subscriptions", get(api_list_subscriptions).post(api_add_subscription))
        .route("/api/subscriptions/:channel_id", delete(api_remove_subscription))
        .route("/api/downloads", get(api_list_downloads).post(api_enqueue_download))
        .route("/api/downloads/:id/cancel", post(api_cancel_download))
        .route("/api/downloads/:id", delete(api_delete_download))
        .route("/api/settings", get(api_get_settings).post(api_set_setting))
        .route("/api/session", get(api_get_session).post(api_set_session))
        .route("/api/notifications", get(api_list_notifications))
        .route("/api/accounts", get(api_list_accounts))
        .route("/api/auth/device/start", post(api_auth_start))
        .route("/api/auth/device/poll", post(api_auth_poll))
        .route("/api/auth/signout", post(api_auth_signout))
        .route("/api/updates/check", get(api_check_updates))
        .route("/api/stress/seed", post(api_stress_seed))
        .route("/stream/:video_id", get(proxy_stream))
        .route("/local/:download_id", get(serve_local_file))
        .layer(cors)
        .with_state(state);

    let listener = tokio::net::TcpListener::bind(("127.0.0.1", port)).await?;
    let addr = listener.local_addr()?;
    let base_url = format!("http://{addr}");

    tokio::spawn(async move {
        if let Err(e) = axum::serve(listener, app).await {
            tracing::error!("local proxy server error: {e}");
        }
    });

    Ok(ProxyHandle { addr, base_url })
}

async fn api_health(State(s): State<ServerState>) -> impl IntoResponse {
    let integrity = s.ctx.db.integrity_check().unwrap_or_else(|e| e.to_string());
    Json(json!({
        "status": "ok",
        "version": env!("CARGO_PKG_VERSION"),
        "dbIntegrity": integrity,
    }))
}

async fn api_diagnostics(State(s): State<ServerState>) -> impl IntoResponse {
    let mut sys = System::new_all();
    sys.refresh_all();
    let pid = sysinfo::get_current_pid().ok();
    let (mem_mb, cpu_pct) = pid
        .and_then(|p| sys.process(p))
        .map(|proc_| (proc_.memory() as f64 / (1024.0 * 1024.0), proc_.cpu_usage()))
        .unwrap_or((0.0, 0.0));
    let (h, p, sub, d) = s.ctx.db.table_counts().unwrap_or((0, 0, 0, 0));
    let info = DiagnosticsInfo {
        version: env!("CARGO_PKG_VERSION").into(),
        platform: std::env::consts::OS.into(),
        db_path: s.ctx.db.path().to_string_lossy().to_string(),
        db_integrity: s.ctx.db.integrity_check().unwrap_or_else(|e| e.to_string()),
        ffmpeg_path: crate::downloader::DownloadManager::find_ffmpeg()
            .map(|x| x.to_string_lossy().to_string()),
        visitor_data_present: s.ctx.innertube.potoken.peek_visitor_data().is_some(),
        active_client_lane: s.ctx.innertube.planner.active_lane_name(),
        process_memory_mb: (mem_mb * 10.0).round() / 10.0,
        cpu_usage_pct: cpu_pct,
        history_count: h,
        playlist_count: p,
        subscription_count: sub,
        download_count: d,
    };
    Json(info)
}

#[derive(Deserialize)]
struct FeedQuery {
    topic: Option<String>,
}

async fn api_feed(State(s): State<ServerState>, Query(q): Query<FeedQuery>) -> Response {
    let cache_key = format!("feed:{}", q.topic.as_deref().unwrap_or("All"));
    match s.ctx.innertube.fetch_home_feed(q.topic.as_deref()).await {
        Ok(items) => {
            if let Ok(json_str) = serde_json::to_string(&items) {
                let _ = s.ctx.db.set_feed_cache(&cache_key, &json_str);
            }
            Json(items).into_response()
        }
        Err(e) => {
            if let Ok(Some(cached)) = s.ctx.db.get_feed_cache(&cache_key, 60 * 60 * 24 * 7) {
                if let Ok(items) = serde_json::from_str::<Value>(&cached) {
                    return Json(items).into_response();
                }
            }
            (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response()
        }
    }
}

async fn api_shorts(State(s): State<ServerState>) -> Response {
    match s.ctx.innertube.fetch_shorts_feed().await {
        Ok(items) => Json(items).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct MusicQuery {
    section: Option<String>,
}

async fn api_music(State(s): State<ServerState>, Query(q): Query<MusicQuery>) -> Response {
    match s
        .ctx
        .innertube
        .fetch_music_home(q.section.as_deref().unwrap_or("home"))
        .await
    {
        Ok(items) => Json(items).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct SearchQuery {
    q: String,
    filter: Option<String>,
}

async fn api_search(State(s): State<ServerState>, Query(q): Query<SearchQuery>) -> Response {
    match s.ctx.innertube.search(&q.q, q.filter.as_deref()).await {
        Ok(items) => Json(items).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct SuggestQuery {
    q: String,
}

async fn api_suggestions(State(s): State<ServerState>, Query(q): Query<SuggestQuery>) -> impl IntoResponse {
    let list = s.ctx.innertube.search_suggestions(&q.q).await.unwrap_or_default();
    Json(list)
}

async fn api_video_details(State(s): State<ServerState>, Path(video_id): Path<String>) -> Response {
    let (next_res, sb_res, ryd_res, dearrow_res, streams_res) = tokio::join!(
        s.ctx.innertube.fetch_next(&video_id),
        sponsorblock::fetch_segments(s.ctx.innertube.http(), &s.ctx.db, &video_id),
        ryd::fetch_votes(s.ctx.innertube.http(), &s.ctx.db, &video_id),
        dearrow::fetch_branding(s.ctx.innertube.http(), &s.ctx.db, &video_id),
        get_or_resolve_streams(&s, &video_id, false, 2160, "auto"),
    );

    let streams = streams_res.ok();
    match next_res {
        Ok((title, description, view_count_text, like_count_text, published_text, subscriber_text, chapters, heatmap, related, comments)) => {
            let final_title = if title.is_empty() {
                streams.as_ref().map(|x| x.title.clone()).unwrap_or_else(|| "Video".into())
            } else {
                title
            };
            let author = streams.as_ref().map(|x| x.author.clone()).unwrap_or_default();
            let channel_id = streams.as_ref().map(|x| x.channel_id.clone()).unwrap_or_default();
            let thumb = streams
                .as_ref()
                .map(|x| x.thumbnail_url.clone())
                .unwrap_or_else(|| format!("https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"));
            let duration_sec = streams.as_ref().map(|x| x.duration_sec).unwrap_or(0.0);
            let is_live = streams.as_ref().map(|x| x.is_live).unwrap_or(false);
            let is_music = author.contains("Topic") || author.contains("VEVO") || final_title.to_ascii_lowercase().contains("official audio");
            let captions = streams.map(|x| x.captions).unwrap_or_default();
            Json(VideoDetails {
                video_id,
                title: final_title,
                description,
                author,
                channel_id,
                channel_avatar: None,
                subscriber_text,
                thumbnail_url: thumb,
                duration_sec,
                view_count_text,
                like_count_text,
                published_text,
                is_live,
                is_music,
                chapters,
                heatmap,
                related,
                comments,
                captions,
                sponsor_segments: sb_res,
                ryd: ryd_res,
                dearrow: dearrow_res,
            })
            .into_response()
        }
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct StreamQuery {
    music: Option<bool>,
    #[serde(rename = "maxHeight")]
    max_height: Option<u32>,
    codec: Option<String>,
    itag: Option<u32>,
    kind: Option<String>,
    refresh: Option<bool>,
}

async fn get_or_resolve_streams(
    s: &ServerState,
    video_id: &str,
    music: bool,
    max_height: u32,
    codec: &str,
) -> anyhow::Result<PlaybackStreams> {
    if let Ok(Some(dl)) = s.ctx.db.find_completed_download_for_video(video_id) {
        if std::path::Path::new(&dl.file_path).exists() {
            return Ok(PlaybackStreams {
                video_id: video_id.to_string(),
                client_used: "LOCAL_OFFLINE".into(),
                title: dl.title,
                author: dl.author,
                channel_id: String::new(),
                thumbnail_url: dl.thumbnail_url,
                duration_sec: 0.0,
                is_live: false,
                view_count: 0,
                hls_manifest_url: None,
                formats: Vec::new(),
                captions: Vec::new(),
                best_video_itag: None,
                best_audio_itag: None,
                best_progressive_itag: None,
                expires_at: Utc::now().timestamp() + 86400,
                local_download_id: Some(dl.id),
            });
        }
    }

    let now = Utc::now().timestamp();
    {
        let cache = s.stream_cache.read().await;
        if let Some(entry) = cache.get(video_id) {
            if entry.expires_at > now + 120 {
                return Ok(entry.clone());
            }
        }
    }

    let resolved = s
        .ctx
        .innertube
        .resolve_player(video_id, music, max_height, codec)
        .await?;
    {
        let mut cache = s.stream_cache.write().await;
        cache.insert(video_id.to_string(), resolved.clone());
    }
    Ok(resolved)
}

async fn api_streams(
    State(s): State<ServerState>,
    Path(video_id): Path<String>,
    Query(q): Query<StreamQuery>,
) -> Response {
    if q.refresh.unwrap_or(false) {
        s.stream_cache.write().await.remove(&video_id);
    }
    match get_or_resolve_streams(
        &s,
        &video_id,
        q.music.unwrap_or(false),
        q.max_height.unwrap_or(2160),
        q.codec.as_deref().unwrap_or("auto"),
    )
    .await
    {
        Ok(streams) => Json(streams).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct TranscriptQuery {
    url: String,
}

async fn api_transcript(State(s): State<ServerState>, Query(q): Query<TranscriptQuery>) -> Response {
    match s.ctx.innertube.fetch_transcript(&q.url).await {
        Ok(cues) => Json(cues).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_sponsorblock(State(s): State<ServerState>, Path(video_id): Path<String>) -> impl IntoResponse {
    let segs = sponsorblock::fetch_segments(s.ctx.innertube.http(), &s.ctx.db, &video_id).await;
    Json(segs)
}

async fn api_ryd(State(s): State<ServerState>, Path(video_id): Path<String>) -> impl IntoResponse {
    let stats = ryd::fetch_votes(s.ctx.innertube.http(), &s.ctx.db, &video_id).await;
    Json(stats)
}

async fn api_dearrow(State(s): State<ServerState>, Path(video_id): Path<String>) -> impl IntoResponse {
    let info = dearrow::fetch_branding(s.ctx.innertube.http(), &s.ctx.db, &video_id).await;
    Json(info)
}

#[derive(Deserialize)]
struct LyricsQuery {
    #[serde(rename = "videoId")]
    video_id: Option<String>,
    title: String,
    artist: String,
    duration: Option<u64>,
}

async fn api_lyrics(State(s): State<ServerState>, Query(q): Query<LyricsQuery>) -> impl IntoResponse {
    let res = lyrics::fetch_lyrics(
        s.ctx.innertube.http(),
        &s.ctx.db,
        q.video_id.as_deref(),
        &q.title,
        &q.artist,
        q.duration.unwrap_or(0),
    )
    .await;
    Json(res)
}

async fn api_channel(State(s): State<ServerState>, Path(channel_id): Path<String>) -> Response {
    match s.ctx.innertube.fetch_channel(&channel_id).await {
        Ok(info) => Json(info).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct HistoryQuery {
    limit: Option<usize>,
    offset: Option<usize>,
    mode: Option<String>,
}

async fn api_list_history(State(s): State<ServerState>, Query(q): Query<HistoryQuery>) -> impl IntoResponse {
    let items = s
        .ctx
        .db
        .list_history(q.limit.unwrap_or(200), q.offset.unwrap_or(0), q.mode.as_deref())
        .unwrap_or_default();
    Json(items)
}

async fn api_add_history(State(s): State<ServerState>, Json(mut item): Json<HistoryItem>) -> Response {
    if item.watched_at == 0 {
        item.watched_at = Utc::now().timestamp();
    }
    match s.ctx.db.upsert_history(&item) {
        Ok(()) => Json(json!({ "ok": true })).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_remove_history(State(s): State<ServerState>, Path(video_id): Path<String>) -> impl IntoResponse {
    let _ = s.ctx.db.remove_history(&video_id);
    Json(json!({ "ok": true }))
}

async fn api_clear_history(State(s): State<ServerState>) -> impl IntoResponse {
    let _ = s.ctx.db.clear_history();
    Json(json!({ "ok": true }))
}

async fn api_list_playlists(State(s): State<ServerState>) -> impl IntoResponse {
    Json(s.ctx.db.list_playlists().unwrap_or_default())
}

#[derive(Deserialize)]
struct CreatePlaylistBody {
    title: String,
    description: Option<String>,
}

async fn api_create_playlist(State(s): State<ServerState>, Json(body): Json<CreatePlaylistBody>) -> Response {
    match s.ctx.db.create_playlist(&body.title, body.description.as_deref().unwrap_or("")) {
        Ok(pl) => Json(pl).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_get_playlist_items(State(s): State<ServerState>, Path(id): Path<String>) -> impl IntoResponse {
    Json(s.ctx.db.get_playlist_items(&id).unwrap_or_default())
}

async fn api_add_playlist_item(
    State(s): State<ServerState>,
    Path(id): Path<String>,
    Json(mut item): Json<PlaylistItem>,
) -> Response {
    item.playlist_id = id;
    match s.ctx.db.add_to_playlist(&item) {
        Ok(()) => Json(json!({ "ok": true })).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_remove_playlist_item(
    State(s): State<ServerState>,
    Path((id, video_id)): Path<(String, String)>,
) -> impl IntoResponse {
    let _ = s.ctx.db.remove_from_playlist(&id, &video_id);
    Json(json!({ "ok": true }))
}

async fn api_list_subscriptions(State(s): State<ServerState>) -> impl IntoResponse {
    Json(s.ctx.db.list_subscriptions().unwrap_or_default())
}

async fn api_add_subscription(State(s): State<ServerState>, Json(mut sub): Json<SubscriptionRecord>) -> Response {
    if sub.subscribed_at == 0 {
        sub.subscribed_at = Utc::now().timestamp();
    }
    match s.ctx.db.upsert_subscription(&sub) {
        Ok(()) => Json(json!({ "ok": true })).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_remove_subscription(State(s): State<ServerState>, Path(channel_id): Path<String>) -> impl IntoResponse {
    let _ = s.ctx.db.remove_subscription(&channel_id);
    Json(json!({ "ok": true }))
}

async fn api_list_downloads(State(s): State<ServerState>) -> impl IntoResponse {
    Json(s.ctx.db.list_downloads().unwrap_or_default())
}

async fn api_enqueue_download(State(s): State<ServerState>, Json(req): Json<DownloadRequest>) -> Response {
    match s.ctx.downloader.enqueue(s.ctx.clone(), req) {
        Ok(job) => Json(job).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_cancel_download(State(s): State<ServerState>, Path(id): Path<String>) -> impl IntoResponse {
    s.ctx.downloader.cancel(&id);
    Json(json!({ "ok": true }))
}

async fn api_delete_download(State(s): State<ServerState>, Path(id): Path<String>) -> impl IntoResponse {
    if let Ok(Some(job)) = s.ctx.db.get_download(&id) {
        let _ = std::fs::remove_file(&job.file_path);
    }
    let _ = s.ctx.db.delete_download(&id);
    Json(json!({ "ok": true }))
}

async fn api_get_settings(State(s): State<ServerState>) -> impl IntoResponse {
    Json(s.ctx.db.get_all_settings().unwrap_or_default())
}

#[derive(Deserialize)]
struct SetSettingBody {
    key: String,
    value: Value,
}

async fn api_set_setting(State(s): State<ServerState>, Json(body): Json<SetSettingBody>) -> Response {
    match s.ctx.db.set_setting(&body.key, &body.value) {
        Ok(()) => Json(json!({ "ok": true })).into_response(),
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct SessionQuery {
    key: Option<String>,
}

async fn api_get_session(State(s): State<ServerState>, Query(q): Query<SessionQuery>) -> impl IntoResponse {
    let key = q.key.as_deref().unwrap_or("last_state");
    Json(s.ctx.db.get_session_state(key).ok().flatten())
}

async fn api_set_session(State(s): State<ServerState>, Json(body): Json<SetSettingBody>) -> impl IntoResponse {
    let _ = s.ctx.db.set_session_state(&body.key, &body.value);
    Json(json!({ "ok": true }))
}

async fn api_list_notifications(State(s): State<ServerState>) -> impl IntoResponse {
    Json(s.ctx.db.list_notifications().unwrap_or_default())
}

async fn api_list_accounts(State(s): State<ServerState>) -> impl IntoResponse {
    Json(s.ctx.db.list_accounts().unwrap_or_default())
}

async fn api_auth_start(State(s): State<ServerState>) -> Response {
    match auth::start_tv_device_auth(s.ctx.innertube.http()).await {
        Ok(code) => Json(code).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

#[derive(Deserialize)]
struct PollBody {
    device_code: String,
}

async fn api_auth_poll(State(s): State<ServerState>, Json(body): Json<PollBody>) -> Response {
    match auth::poll_tv_device_token(s.ctx.innertube.http(), &body.device_code).await {
        Ok(Some((_access, refresh))) => {
            let id = format!("yt_{}", refresh.chars().take(12).collect::<String>());
            let _ = s.ctx.db.upsert_account(&id, "YouTube Account", None, None, "oauth_tv", Some(&refresh));
            Json(json!({ "authorized": true })).into_response()
        }
        Ok(None) => Json(json!({ "authorized": false })).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_auth_signout(State(s): State<ServerState>) -> impl IntoResponse {
    let _ = s.ctx.db.sign_out_to_guest();
    Json(json!({ "ok": true }))
}

async fn api_check_updates(State(s): State<ServerState>) -> Response {
    match crate::updater::check_for_updates(s.ctx.innertube.http()).await {
        Ok(info) => Json(info).into_response(),
        Err(e) => (StatusCode::BAD_GATEWAY, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

async fn api_stress_seed(State(s): State<ServerState>, Json(req): Json<StressSeedRequest>) -> Response {
    match s.ctx.db.seed_stress_data(req.history_count, req.playlist_items, req.subscriptions_count) {
        Ok(()) => {
            let counts = s.ctx.db.table_counts().unwrap_or((0, 0, 0, 0));
            Json(json!({
                "ok": true,
                "history": counts.0,
                "playlists": counts.1,
                "subscriptions": counts.2,
                "downloads": counts.3
            }))
            .into_response()
        }
        Err(e) => (StatusCode::INTERNAL_SERVER_ERROR, Json(json!({ "error": e.to_string() }))).into_response(),
    }
}

/// Range-capable stream proxy with zero CORS errors and automatic 403/expiry re-resolution.
async fn proxy_stream(
    State(s): State<ServerState>,
    Path(video_id): Path<String>,
    Query(q): Query<StreamQuery>,
    headers: HeaderMap,
) -> Response {
    let music = q.music.unwrap_or(false);
    let max_h = q.max_height.unwrap_or(1080);
    let codec = q.codec.as_deref().unwrap_or("auto");

    for attempt in 0..2 {
        if attempt == 1 {
            s.stream_cache.write().await.remove(&video_id);
        }
        let streams = match get_or_resolve_streams(&s, &video_id, music, max_h, codec).await {
            Ok(st) => st,
            Err(e) => {
                return (StatusCode::BAD_GATEWAY, format!("Stream resolution failed: {e}")).into_response();
            }
        };

        if let Some(dl_id) = streams.local_download_id {
            return serve_local_file(State(s), Path(dl_id), headers).await;
        }

        let target = if let Some(itag) = q.itag {
            streams.formats.iter().find(|f| f.itag == itag)
        } else if q.kind.as_deref() == Some("audio") || music {
            select_best_audio(&streams.formats, "m4a")
                .or_else(|| select_best_audio(&streams.formats, "opus"))
                .or_else(|| select_best_progressive(&streams.formats, max_h))
        } else {
            select_best_progressive(&streams.formats, max_h)
                .or_else(|| select_best_video(&streams.formats, max_h, codec))
        };

        let Some(fmt) = target else {
            if attempt == 0 {
                continue;
            }
            return (StatusCode::NOT_FOUND, "No matching stream format").into_response();
        };

        let client_ua = match streams.client_used.as_str() {
            "ANDROID" => crate::innertube::planner::ClientLane::Android.user_agent(),
            "ANDROID_VR" => crate::innertube::planner::ClientLane::AndroidVr.user_agent(),
            "IOS" => crate::innertube::planner::ClientLane::Ios.user_agent(),
            "VISIONOS" => crate::innertube::planner::ClientLane::VisionOs.user_agent(),
            _ => "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        };
        let mut req = s
            .ctx
            .innertube
            .media_http
            .get(&fmt.url)
            .header("User-Agent", client_ua);
        // Always forward standard HTTP Range header (never ?range= query param!)
        if let Some(range) = headers.get(header::RANGE) {
            req = req.header(header::RANGE, range.clone());
        }

        match req.send().await {
            Ok(resp) => {
                let status = resp.status();
                if (status.as_u16() == 403 || status.as_u16() == 410) && attempt == 0 {
                    let failed = match streams.client_used.as_str() {
                        "ANDROID" => crate::innertube::planner::ClientLane::Android,
                        "ANDROID_VR" => crate::innertube::planner::ClientLane::AndroidVr,
                        "IOS" => crate::innertube::planner::ClientLane::Ios,
                        "VISIONOS" => crate::innertube::planner::ClientLane::VisionOs,
                        _ => crate::innertube::planner::ClientLane::Web,
                    };
                    s.ctx.innertube.planner.mark_forbidden(failed);
                    continue;
                }
                let mut builder = Response::builder().status(status);
                for hdr in [
                    header::CONTENT_TYPE,
                    header::CONTENT_LENGTH,
                    header::CONTENT_RANGE,
                    header::ACCEPT_RANGES,
                ] {
                    if let Some(v) = resp.headers().get(&hdr) {
                        builder = builder.header(hdr, v.clone());
                    }
                }
                builder = builder.header(header::ACCEPT_RANGES, HeaderValue::from_static("bytes"));
                let body = Body::from_stream(
                    resp.bytes_stream()
                        .map_err(std::io::Error::other),
                );
                return builder.body(body).unwrap_or_else(|_| StatusCode::INTERNAL_SERVER_ERROR.into_response());
            }
            Err(e) if attempt == 0 => {
                tracing::warn!("stream fetch error on attempt 0 ({video_id}): {e}");
                continue;
            }
            Err(e) => {
                return (StatusCode::BAD_GATEWAY, format!("Upstream media fetch error: {e}")).into_response();
            }
        }
    }
    (StatusCode::BAD_GATEWAY, "Failed after stream refresh retry").into_response()
}

async fn serve_local_file(
    State(s): State<ServerState>,
    Path(download_id): Path<String>,
    headers: HeaderMap,
) -> Response {
    let Some(job) = s.ctx.db.get_download(&download_id).ok().flatten() else {
        return (StatusCode::NOT_FOUND, "Download not found").into_response();
    };
    let mut file = match tokio::fs::File::open(&job.file_path).await {
        Ok(f) => f,
        Err(_) => return (StatusCode::NOT_FOUND, "File missing on disk").into_response(),
    };
    let total = match file.metadata().await {
        Ok(m) => m.len(),
        Err(_) => return (StatusCode::INTERNAL_SERVER_ERROR, "Stat failed").into_response(),
    };
    let mime = match job.container.as_str() {
        "mp3" => "audio/mpeg",
        "m4a" => "audio/mp4",
        "opus" => "audio/ogg",
        "mkv" => "video/x-matroska",
        _ => "video/mp4",
    };

    if let Some(range_val) = headers.get(header::RANGE).and_then(|v| v.to_str().ok()) {
        if let Some(spec) = range_val.strip_prefix("bytes=") {
            let (start_s, end_s) = spec.split_once('-').unwrap_or((spec, ""));
            let start = start_s.parse::<u64>().unwrap_or(0).min(total.saturating_sub(1));
            let end = if end_s.is_empty() {
                total.saturating_sub(1)
            } else {
                end_s.parse::<u64>().unwrap_or(total.saturating_sub(1)).min(total.saturating_sub(1))
            };
            let len = end.saturating_sub(start) + 1;
            let _ = file.seek(std::io::SeekFrom::Start(start)).await;
            let stream = ReaderStream::new(file.take(len));
            return Response::builder()
                .status(StatusCode::PARTIAL_CONTENT)
                .header(header::CONTENT_TYPE, mime)
                .header(header::ACCEPT_RANGES, "bytes")
                .header(header::CONTENT_RANGE, format!("bytes {start}-{end}/{total}"))
                .header(header::CONTENT_LENGTH, len.to_string())
                .body(Body::from_stream(stream))
                .unwrap();
        }
    }

    let stream = ReaderStream::new(file);
    Response::builder()
        .status(StatusCode::OK)
        .header(header::CONTENT_TYPE, mime)
        .header(header::ACCEPT_RANGES, "bytes")
        .header(header::CONTENT_LENGTH, total.to_string())
        .body(Body::from_stream(stream))
        .unwrap()
}

mod tokio_util_compat {
    use std::pin::Pin;
    use std::task::{Context, Poll};
    use bytes::Bytes;
    use futures_util::Stream;
    use tokio::io::{AsyncRead, ReadBuf};

    pub struct ReaderStream<R> {
        reader: R,
        buf: Vec<u8>,
    }

    impl<R> ReaderStream<R> {
        pub fn new(reader: R) -> Self {
            Self {
                reader,
                buf: vec![0u8; 64 * 1024],
            }
        }
    }

    impl<R: AsyncRead + Unpin> Stream for ReaderStream<R> {
        type Item = Result<Bytes, std::io::Error>;

        fn poll_next(self: Pin<&mut Self>, cx: &mut Context<'_>) -> Poll<Option<Self::Item>> {
            let this = self.get_mut();
            let mut rb = ReadBuf::new(&mut this.buf);
            match Pin::new(&mut this.reader).poll_read(cx, &mut rb) {
                Poll::Ready(Ok(())) => {
                    let filled = rb.filled();
                    if filled.is_empty() {
                        Poll::Ready(None)
                    } else {
                        Poll::Ready(Some(Ok(Bytes::copy_from_slice(filled))))
                    }
                }
                Poll::Ready(Err(e)) => Poll::Ready(Some(Err(e))),
                Poll::Pending => Poll::Pending,
            }
        }
    }
}

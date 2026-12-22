use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VideoCard {
    pub video_id: String,
    pub title: String,
    pub author: String,
    pub channel_id: String,
    pub channel_avatar: Option<String>,
    pub thumbnail_url: String,
    pub duration_text: String,
    pub duration_sec: f64,
    pub view_count_text: String,
    pub published_text: String,
    pub is_live: bool,
    pub is_short: bool,
    pub is_music: bool,
    pub quality_badge: Option<String>,
    pub description_snippet: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Chapter {
    pub title: String,
    pub start_sec: f64,
    pub thumbnail_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HeatmapPoint {
    pub start_sec: f64,
    pub duration_sec: f64,
    pub intensity: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CaptionTrack {
    pub lang_code: String,
    pub name: String,
    pub base_url: String,
    pub is_auto: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct TranscriptCue {
    pub start_sec: f64,
    pub end_sec: f64,
    pub text: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StreamFormat {
    pub itag: u32,
    pub url: String,
    pub mime_type: String,
    pub codecs: String,
    pub quality_label: String,
    pub width: Option<u32>,
    pub height: Option<u32>,
    pub fps: Option<u32>,
    pub bitrate: u64,
    pub content_length: Option<u64>,
    pub is_video: bool,
    pub is_audio: bool,
    pub is_progressive: bool,
    pub is_hdr: bool,
    pub audio_quality: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaybackStreams {
    pub video_id: String,
    pub client_used: String,
    pub title: String,
    pub author: String,
    pub channel_id: String,
    pub thumbnail_url: String,
    pub duration_sec: f64,
    pub is_live: bool,
    pub view_count: u64,
    pub hls_manifest_url: Option<String>,
    pub formats: Vec<StreamFormat>,
    pub captions: Vec<CaptionTrack>,
    pub best_video_itag: Option<u32>,
    pub best_audio_itag: Option<u32>,
    pub best_progressive_itag: Option<u32>,
    pub expires_at: i64,
    pub local_download_id: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SponsorSegment {
    pub uuid: String,
    pub category: String,
    pub start_sec: f64,
    pub end_sec: f64,
    pub action_type: String,
    pub video_duration: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RydStats {
    pub video_id: String,
    pub likes: u64,
    pub dislikes: u64,
    pub rating: f64,
    pub view_count: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DeArrowInfo {
    pub video_id: String,
    pub title: Option<String>,
    pub thumbnail_timestamp: Option<f64>,
    pub thumbnail_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct CommentItem {
    pub id: String,
    pub author: String,
    pub avatar_url: Option<String>,
    pub text: String,
    pub published_text: String,
    pub like_count_text: String,
    pub reply_count: u32,
    pub is_creator: bool,
    pub timestamp_sec: Option<f64>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VideoDetails {
    pub video_id: String,
    pub title: String,
    pub description: String,
    pub author: String,
    pub channel_id: String,
    pub channel_avatar: Option<String>,
    pub subscriber_text: String,
    pub thumbnail_url: String,
    pub duration_sec: f64,
    pub view_count_text: String,
    pub like_count_text: String,
    pub published_text: String,
    pub is_live: bool,
    pub is_music: bool,
    pub chapters: Vec<Chapter>,
    pub heatmap: Vec<HeatmapPoint>,
    pub related: Vec<VideoCard>,
    pub comments: Vec<CommentItem>,
    pub captions: Vec<CaptionTrack>,
    pub sponsor_segments: Vec<SponsorSegment>,
    pub ryd: Option<RydStats>,
    pub dearrow: Option<DeArrowInfo>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LyricsWord {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LyricsLine {
    pub start_ms: u64,
    pub end_ms: u64,
    pub text: String,
    pub words: Vec<LyricsWord>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct LyricsData {
    pub video_id: Option<String>,
    pub title: String,
    pub artist: String,
    pub source: String,
    pub is_synced: bool,
    pub plain_lyrics: Option<String>,
    pub lines: Vec<LyricsLine>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct ChannelInfo {
    pub channel_id: String,
    pub title: String,
    pub handle: String,
    pub description: String,
    pub subscriber_text: String,
    pub video_count_text: String,
    pub avatar_url: Option<String>,
    pub banner_url: Option<String>,
    pub videos: Vec<VideoCard>,
    pub shorts: Vec<VideoCard>,
    pub playlists: Vec<VideoCard>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HistoryItem {
    pub video_id: String,
    pub title: String,
    pub author: String,
    pub channel_id: String,
    pub thumbnail_url: String,
    pub duration_sec: f64,
    pub position_sec: f64,
    pub app_mode: String,
    pub watched_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaylistRecord {
    pub id: String,
    pub title: String,
    pub description: String,
    pub is_system: bool,
    pub source: String,
    pub item_count: usize,
    pub thumbnail_url: Option<String>,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaylistItem {
    pub playlist_id: String,
    pub video_id: String,
    pub position: i64,
    pub title: String,
    pub author: String,
    pub thumbnail_url: String,
    pub duration_sec: f64,
    pub added_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct SubscriptionRecord {
    pub channel_id: String,
    pub title: String,
    pub handle: String,
    pub avatar_url: Option<String>,
    pub banner_url: Option<String>,
    pub subscriber_text: String,
    pub auto_download: bool,
    pub subscribed_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadJob {
    pub id: String,
    pub video_id: String,
    pub title: String,
    pub author: String,
    pub thumbnail_url: String,
    pub kind: String,
    pub quality_label: String,
    pub codec: String,
    pub container: String,
    pub file_path: String,
    pub bytes_downloaded: u64,
    pub bytes_total: u64,
    pub status: String,
    pub progress: f64,
    pub error_message: Option<String>,
    pub created_at: i64,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadRequest {
    pub video_id: String,
    pub title: String,
    pub author: String,
    pub thumbnail_url: String,
    pub kind: String,       // "video" or "audio"
    pub quality: String,    // "2160p", "1440p", "1080p", "720p", "480p", "360p", "best"
    pub container: String,  // "mp4", "mkv", "mp3", "m4a", "opus"
    pub output_dir: Option<String>,
    pub include_subtitles: Option<bool>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct NotificationItem {
    pub id: String,
    pub kind: String,
    pub title: String,
    pub body: String,
    pub video_id: Option<String>,
    pub channel_id: Option<String>,
    pub thumbnail_url: Option<String>,
    pub is_read: bool,
    pub created_at: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AccountInfo {
    pub id: String,
    pub display_name: String,
    pub email: Option<String>,
    pub avatar_url: Option<String>,
    pub is_guest: bool,
    pub is_active: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DeviceAuthResponse {
    pub user_code: String,
    pub verification_url: String,
    pub device_code: String,
    pub interval: u64,
    pub expires_in: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateInfo {
    pub current_version: String,
    pub latest_version: String,
    pub update_available: bool,
    pub release_url: String,
    pub notes: String,
    pub windows_asset_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct DiagnosticsInfo {
    pub version: String,
    pub platform: String,
    pub db_path: String,
    pub db_integrity: String,
    pub ffmpeg_path: Option<String>,
    pub visitor_data_present: bool,
    pub active_client_lane: String,
    pub process_memory_mb: f64,
    pub cpu_usage_pct: f32,
    pub history_count: i64,
    pub playlist_count: i64,
    pub subscription_count: i64,
    pub download_count: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StressSeedRequest {
    pub history_count: usize,
    pub playlist_items: usize,
    pub subscriptions_count: usize,
}

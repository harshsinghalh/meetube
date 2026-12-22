use reqwest::Client;
use serde_json::Value;

use crate::db::Database;
use crate::models::DeArrowInfo;

const CACHE_TTL_SEC: i64 = 60 * 60 * 24;

pub async fn fetch_branding(http: &Client, db: &Database, video_id: &str) -> Option<DeArrowInfo> {
    if let Ok(Some(cached)) = db.get_enrichment_cache("dearrow", video_id, CACHE_TTL_SEC) {
        if cached == "null" {
            return None;
        }
        if let Ok(d) = serde_json::from_str::<DeArrowInfo>(&cached) {
            return Some(d);
        }
    }

    let url = format!(
        "https://sponsor.ajay.app/api/branding?videoID={}",
        urlencoding::encode(video_id)
    );
    let resp = http.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        let _ = db.set_enrichment_cache("dearrow", video_id, "null");
        return None;
    }
    let val: Value = resp.json().await.ok()?;
    let title = val
        .pointer("/titles/0/title")
        .and_then(|v| v.as_str())
        .map(|s| s.replace('>', "").to_string());
    let thumb_ts = val
        .pointer("/thumbnails/0/timestamp")
        .and_then(|v| v.as_f64());
    let thumb_url = thumb_ts.map(|ts| {
        format!(
            "https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID={}&time={ts:.2}",
            urlencoding::encode(video_id)
        )
    });
    if title.is_none() && thumb_url.is_none() {
        let _ = db.set_enrichment_cache("dearrow", video_id, "null");
        return None;
    }
    let info = DeArrowInfo {
        video_id: video_id.to_string(),
        title,
        thumbnail_timestamp: thumb_ts,
        thumbnail_url: thumb_url,
    };
    if let Ok(json) = serde_json::to_string(&info) {
        let _ = db.set_enrichment_cache("dearrow", video_id, &json);
    }
    Some(info)
}

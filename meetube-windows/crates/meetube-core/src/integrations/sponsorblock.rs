use reqwest::Client;
use serde_json::Value;

use crate::db::Database;
use crate::models::SponsorSegment;

const CACHE_TTL_SEC: i64 = 60 * 60 * 24;

pub async fn fetch_segments(http: &Client, db: &Database, video_id: &str) -> Vec<SponsorSegment> {
    if let Ok(Some(cached)) = db.get_sponsorblock_cache(video_id, CACHE_TTL_SEC) {
        if let Ok(segs) = serde_json::from_str::<Vec<SponsorSegment>>(&cached) {
            return segs;
        }
    }

    let url = format!(
        "https://sponsor.ajay.app/api/skipSegments?videoID={}&categories=[\"sponsor\",\"selfpromo\",\"interaction\",\"intro\",\"outro\",\"preview\",\"music_offtopic\",\"filler\"]",
        urlencoding::encode(video_id)
    );
    let resp = match http.get(&url).send().await {
        Ok(r) if r.status().is_success() => r,
        Ok(r) if r.status().as_u16() == 404 => {
            let _ = db.set_sponsorblock_cache(video_id, "[]");
            return Vec::new();
        }
        _ => return Vec::new(),
    };

    let arr: Vec<Value> = resp.json().await.unwrap_or_default();
    let mut out = Vec::new();
    for item in arr {
        let seg = item["segment"].as_array();
        if let Some(pair) = seg {
            if pair.len() >= 2 {
                out.push(SponsorSegment {
                    uuid: item["UUID"].as_str().unwrap_or_default().to_string(),
                    category: item["category"].as_str().unwrap_or("sponsor").to_string(),
                    start_sec: pair[0].as_f64().unwrap_or(0.0),
                    end_sec: pair[1].as_f64().unwrap_or(0.0),
                    action_type: item["actionType"].as_str().unwrap_or("skip").to_string(),
                    video_duration: item["videoDuration"].as_f64().unwrap_or(0.0),
                });
            }
        }
    }

    if let Ok(json) = serde_json::to_string(&out) {
        let _ = db.set_sponsorblock_cache(video_id, &json);
    }
    out
}

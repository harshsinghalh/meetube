use reqwest::Client;
use serde_json::Value;

use crate::db::Database;
use crate::models::RydStats;

const CACHE_TTL_SEC: i64 = 60 * 60 * 6;

pub async fn fetch_votes(http: &Client, db: &Database, video_id: &str) -> Option<RydStats> {
    if let Ok(Some(cached)) = db.get_enrichment_cache("ryd", video_id, CACHE_TTL_SEC) {
        if let Ok(s) = serde_json::from_str::<RydStats>(&cached) {
            return Some(s);
        }
    }

    let url = format!(
        "https://returnyoutubedislikeapi.com/votes?videoId={}",
        urlencoding::encode(video_id)
    );
    let resp = http.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let val: Value = resp.json().await.ok()?;
    let stats = RydStats {
        video_id: video_id.to_string(),
        likes: val["likes"].as_u64().unwrap_or(0),
        dislikes: val["dislikes"].as_u64().unwrap_or(0),
        rating: val["rating"].as_f64().unwrap_or(0.0),
        view_count: val["viewCount"].as_u64().unwrap_or(0),
    };
    if let Ok(json) = serde_json::to_string(&stats) {
        let _ = db.set_enrichment_cache("ryd", video_id, &json);
    }
    Some(stats)
}

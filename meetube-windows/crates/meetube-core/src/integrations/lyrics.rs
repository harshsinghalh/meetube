use regex::Regex;
use reqwest::Client;
use serde_json::Value;

use crate::db::Database;
use crate::models::{LyricsData, LyricsLine, LyricsWord};

/// Multi-provider lyrics cascade mirroring Android LyricsSources.java:
/// 1. SQLite offline cache
/// 2. LRCLIB exact + search (synced LRC + plain fallback)
/// 3. LyricsPlus / binimum / lrc.red word-level mirrors
pub async fn fetch_lyrics(
    http: &Client,
    db: &Database,
    video_id: Option<&str>,
    title: &str,
    artist: &str,
    duration_sec: u64,
) -> Option<LyricsData> {
    let clean_title = clean_music_title(title);
    let clean_artist = clean_artist_name(artist);
    let cache_key = format!("{}|{}|{}", clean_title.to_lowercase(), clean_artist.to_lowercase(), duration_sec / 5);

    if let Ok(Some(raw)) = db.get_lyrics_cache(&cache_key) {
        if let Ok(data) = serde_json::from_str::<LyricsData>(&raw) {
            return Some(data);
        }
    }

    // 1. LRCLIB
    if let Some(data) = fetch_lrclib(http, video_id, &clean_title, &clean_artist, duration_sec).await {
        cache_lyrics(db, &cache_key, duration_sec, &data);
        return Some(data);
    }

    // 2. LyricsPlus mirrors (word-synced where supported)
    for host in [
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.atomix.one",
        "https://lyricsplus-seven.vercel.app",
    ] {
        if let Some(data) = fetch_lyricsplus(http, host, video_id, &clean_title, &clean_artist, duration_sec).await {
            cache_lyrics(db, &cache_key, duration_sec, &data);
            return Some(data);
        }
    }

    None
}

fn cache_lyrics(db: &Database, cache_key: &str, duration_sec: u64, data: &LyricsData) {
    if let Ok(json) = serde_json::to_string(data) {
        let _ = db.set_lyrics_cache(
            cache_key,
            &data.title,
            &data.artist,
            duration_sec as i64,
            &data.source,
            data.is_synced,
            &json,
            data.plain_lyrics.as_deref(),
        );
    }
}

async fn fetch_lrclib(
    http: &Client,
    video_id: Option<&str>,
    title: &str,
    artist: &str,
    duration_sec: u64,
) -> Option<LyricsData> {
    let candidates = if duration_sec > 0 {
        vec![
            format!(
                "https://lrclib.net/api/get?track_name={}&artist_name={}&duration={duration_sec}",
                urlencoding::encode(title),
                urlencoding::encode(artist)
            ),
            format!(
                "https://lrclib.net/api/search?q={}",
                urlencoding::encode(&format!("{title} {artist}"))
            ),
            format!(
                "https://lrclib.net/api/search?q={}",
                urlencoding::encode(title)
            ),
        ]
    } else {
        vec![
            format!(
                "https://lrclib.net/api/search?q={}",
                urlencoding::encode(&format!("{title} {artist}"))
            ),
            format!(
                "https://lrclib.net/api/search?q={}",
                urlencoding::encode(title)
            ),
        ]
    };
    let mut pick = Value::Null;
    for url in candidates {
        let Ok(resp) = http
            .get(&url)
            .header("User-Agent", "MeeTube-Windows/1.0 (https://github.com/harshsinghalh/meetube)")
            .send()
            .await
        else {
            continue;
        };
        if !resp.status().is_success() {
            continue;
        }
        let Ok(val) = resp.json::<Value>().await else {
            continue;
        };
        let found = if let Some(arr) = val.as_array() {
            arr.iter()
                .find(|x| !x["syncedLyrics"].as_str().unwrap_or("").is_empty())
                .or_else(|| arr.first())
                .cloned()
                .unwrap_or(Value::Null)
        } else {
            val
        };
        if !found.is_null() {
            pick = found;
            break;
        }
    }
    if pick.is_null() {
        return None;
    }
    let synced = pick["syncedLyrics"].as_str().unwrap_or("");
    let plain = pick["plainLyrics"].as_str().map(|s| s.to_string());
    if !synced.is_empty() {
        let lines = parse_lrc(synced);
        if !lines.is_empty() {
            return Some(LyricsData {
                video_id: video_id.map(|s| s.to_string()),
                title: title.to_string(),
                artist: artist.to_string(),
                source: "LRCLIB".into(),
                is_synced: true,
                plain_lyrics: plain,
                lines,
            });
        }
    }
    if let Some(p) = plain {
        if !p.trim().is_empty() {
            let lines = p
                .lines()
                .filter(|l| !l.trim().is_empty())
                .enumerate()
                .map(|(i, text)| LyricsLine {
                    start_ms: (i as u64) * 3500,
                    end_ms: ((i + 1) as u64) * 3500,
                    text: text.trim().to_string(),
                    words: Vec::new(),
                })
                .collect();
            return Some(LyricsData {
                video_id: video_id.map(|s| s.to_string()),
                title: title.to_string(),
                artist: artist.to_string(),
                source: "LRCLIB (plain)".into(),
                is_synced: false,
                plain_lyrics: Some(p),
                lines,
            });
        }
    }
    None
}

async fn fetch_lyricsplus(
    http: &Client,
    host: &str,
    video_id: Option<&str>,
    title: &str,
    artist: &str,
    duration_sec: u64,
) -> Option<LyricsData> {
    let url = format!(
        "{host}/v2/lyrics/get?title={}&artist={}&duration={duration_sec}",
        urlencoding::encode(title),
        urlencoding::encode(artist)
    );
    let resp = http.get(&url).send().await.ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let val: Value = resp.json().await.ok()?;
    let raw_lines = val["lyrics"].as_array()?;
    let mut lines = Vec::new();
    for rl in raw_lines {
        let start_ms = rl["time"].as_u64().unwrap_or(0);
        let dur_ms = rl["duration"].as_u64().unwrap_or(3000);
        let text = rl["text"].as_str().unwrap_or("").trim().to_string();
        let mut words = Vec::new();
        if let Some(syllabus) = rl["syllabus"].as_array() {
            for w in syllabus {
                let wt = w["text"].as_str().unwrap_or("").to_string();
                let ws = w["time"].as_u64().unwrap_or(start_ms);
                let wd = w["duration"].as_u64().unwrap_or(200);
                if !wt.is_empty() {
                    words.push(LyricsWord {
                        start_ms: ws,
                        end_ms: ws + wd,
                        text: wt,
                    });
                }
            }
        }
        if !text.is_empty() {
            lines.push(LyricsLine {
                start_ms,
                end_ms: start_ms + dur_ms,
                text,
                words,
            });
        }
    }
    if lines.is_empty() {
        None
    } else {
        Some(LyricsData {
            video_id: video_id.map(|s| s.to_string()),
            title: title.to_string(),
            artist: artist.to_string(),
            source: "LyricsPlus".into(),
            is_synced: true,
            plain_lyrics: None,
            lines,
        })
    }
}

pub fn parse_lrc(lrc: &str) -> Vec<LyricsLine> {
    let re = match Regex::new(r"^\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]\s*(.*)$") {
        Ok(r) => r,
        Err(_) => return Vec::new(),
    };
    let mut lines: Vec<LyricsLine> = Vec::new();
    for raw in lrc.lines() {
        if let Some(cap) = re.captures(raw.trim()) {
            let mins = cap.get(1).and_then(|m| m.as_str().parse::<u64>().ok()).unwrap_or(0);
            let secs = cap.get(2).and_then(|m| m.as_str().parse::<u64>().ok()).unwrap_or(0);
            let frac_str = cap.get(3).map(|m| m.as_str()).unwrap_or("0");
            let frac_ms = match frac_str.len() {
                1 => frac_str.parse::<u64>().unwrap_or(0) * 100,
                2 => frac_str.parse::<u64>().unwrap_or(0) * 10,
                _ => frac_str[..frac_str.len().min(3)].parse::<u64>().unwrap_or(0),
            };
            let start_ms = mins * 60_000 + secs * 1000 + frac_ms;
            let text = cap.get(4).map(|m| m.as_str().trim().to_string()).unwrap_or_default();
            if !text.is_empty() {
                lines.push(LyricsLine {
                    start_ms,
                    end_ms: start_ms + 3500,
                    text,
                    words: Vec::new(),
                });
            }
        }
    }
    lines.sort_by_key(|l| l.start_ms);
    for i in 0..lines.len() {
        let next_start = if i + 1 < lines.len() {
            lines[i + 1].start_ms
        } else {
            lines[i].start_ms + 5000
        };
        lines[i].end_ms = next_start.max(lines[i].start_ms + 400);
        // Synthesize evenly distributed word timing spans when provider only returns line-sync
        if lines[i].words.is_empty() {
            let start_ms = lines[i].start_ms;
            let end_ms = lines[i].end_ms;
            let words: Vec<LyricsWord> = {
                let parts: Vec<&str> = lines[i].text.split_whitespace().collect();
                if parts.is_empty() {
                    Vec::new()
                } else {
                    let dur = end_ms.saturating_sub(start_ms);
                    let step = dur / parts.len() as u64;
                    parts
                        .iter()
                        .enumerate()
                        .map(|(wi, w)| {
                            let ws = start_ms + (wi as u64) * step;
                            LyricsWord {
                                start_ms: ws,
                                end_ms: ws + step.max(120),
                                text: format!("{w} "),
                            }
                        })
                        .collect()
                }
            };
            lines[i].words = words;
        }
    }
    lines
}

fn clean_music_title(raw: &str) -> String {
    let re = Regex::new(r"(?i)\s*[\(\[](?:official\s*(?:music\s*)?video|official\s*audio|lyric\s*video|lyrics|hd|4k|mv|visualizer|audio)[^\)\]]*[\)\]]").unwrap();
    let stripped = re.replace_all(raw, "").trim().to_string();
    let no_pipe = stripped.split('|').next().unwrap_or(&stripped).trim();
    if let Some((_, right)) = no_pipe.split_once(" - ") {
        return right.trim().to_string();
    }
    if let Some((_, right)) = no_pipe.split_once(" – ") {
        return right.trim().to_string();
    }
    no_pipe.to_string()
}

fn clean_artist_name(raw: &str) -> String {
    raw.replace(" - Topic", "").replace("VEVO", "").trim().to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_parse_lrc() {
        let lrc = "[00:12.50] First line here\n[00:16.00] Second line\n";
        let lines = parse_lrc(lrc);
        assert_eq!(lines.len(), 2);
        assert_eq!(lines[0].start_ms, 12500);
        assert_eq!(lines[0].end_ms, 16000);
        assert_eq!(lines[0].words.len(), 3);
    }

    #[test]
    fn test_clean_title() {
        assert_eq!(clean_music_title("Artist - Midnight City (Official Music Video)"), "Midnight City");
    }
}

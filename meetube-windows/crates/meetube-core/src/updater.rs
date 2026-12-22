use anyhow::Result;
use reqwest::Client;
use serde_json::Value;

use crate::models::UpdateInfo;

const CURRENT_VERSION: &str = env!("CARGO_PKG_VERSION");

pub async fn check_for_updates(http: &Client) -> Result<UpdateInfo> {
    let url = "https://api.github.com/repos/harshsinghalh/meetube/releases/latest";
    let resp = http
        .get(url)
        .header("User-Agent", "MeeTube-Windows-Updater/1.0")
        .send()
        .await?;

    if !resp.status().is_success() {
        return Ok(UpdateInfo {
            current_version: CURRENT_VERSION.to_string(),
            latest_version: CURRENT_VERSION.to_string(),
            update_available: false,
            release_url: "https://github.com/harshsinghalh/meetube/releases".into(),
            notes: "Unable to reach GitHub Releases right now.".into(),
            windows_asset_url: None,
        });
    }

    let val: Value = resp.json().await?;
    let tag = val["tag_name"].as_str().unwrap_or(CURRENT_VERSION);
    let clean_tag = tag.trim_start_matches('v').trim_start_matches("cinema-v");
    let release_url = val["html_url"]
        .as_str()
        .unwrap_or("https://github.com/harshsinghalh/meetube/releases")
        .to_string();
    let notes = val["body"].as_str().unwrap_or("").chars().take(1200).collect();

    let windows_asset_url = val["assets"].as_array().and_then(|assets| {
        assets.iter().find_map(|a| {
            let name = a["name"].as_str()?;
            if name.to_ascii_lowercase().ends_with(".exe") {
                a["browser_download_url"].as_str().map(|s| s.to_string())
            } else {
                None
            }
        })
    });

    let update_available = is_newer(clean_tag, CURRENT_VERSION);
    Ok(UpdateInfo {
        current_version: CURRENT_VERSION.to_string(),
        latest_version: tag.to_string(),
        update_available,
        release_url,
        notes,
        windows_asset_url,
    })
}

fn is_newer(candidate: &str, current: &str) -> bool {
    let parse = |s: &str| -> Vec<u32> {
        s.split(|c: char| !c.is_ascii_digit())
            .filter_map(|p| p.parse::<u32>().ok())
            .take(3)
            .collect()
    };
    let c = parse(candidate);
    let cur = parse(current);
    c > cur
}

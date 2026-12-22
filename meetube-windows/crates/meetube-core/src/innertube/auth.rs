use anyhow::Result;
use reqwest::Client;
use serde_json::Value;

use crate::models::DeviceAuthResponse;

// Standard YouTube TV public OAuth device client parameters (same flow used by SmartTube/MeeTube TV sign-in)
const TV_CLIENT_ID: &str = "861556708454-d6dlm3lh05idd8npek18k6be8ba3oc68.apps.googleusercontent.com";
const TV_SCOPE: &str = "http://gdata.youtube.com https://www.googleapis.com/auth/youtube-paid-content";

pub async fn start_tv_device_auth(http: &Client) -> Result<DeviceAuthResponse> {
    let resp = http
        .post("https://www.youtube.com/o/oauth2/device/code")
        .form(&[
            ("client_id", TV_CLIENT_ID),
            ("scope", TV_SCOPE),
        ])
        .send()
        .await?;
    let json: Value = resp.json().await?;
    if let Some(err) = json.get("error_description").and_then(|v| v.as_str()) {
        anyhow::bail!("OAuth device flow error: {err}");
    }
    Ok(DeviceAuthResponse {
        user_code: json["user_code"].as_str().unwrap_or_default().to_string(),
        verification_url: json["verification_url"]
            .as_str()
            .unwrap_or("https://www.google.com/device")
            .to_string(),
        device_code: json["device_code"].as_str().unwrap_or_default().to_string(),
        interval: json["interval"].as_u64().unwrap_or(5),
        expires_in: json["expires_in"].as_u64().unwrap_or(1800),
    })
}

pub async fn poll_tv_device_token(http: &Client, device_code: &str) -> Result<Option<(String, String)>> {
    let resp = http
        .post("https://www.youtube.com/o/oauth2/token")
        .form(&[
            ("client_id", TV_CLIENT_ID),
            ("code", device_code),
            ("grant_type", "http://oauth.net/grant_type/device/1.0"),
        ])
        .send()
        .await?;
    let json: Value = resp.json().await?;
    if json.get("error").is_some() {
        return Ok(None);
    }
    let access = json["access_token"].as_str().unwrap_or_default().to_string();
    let refresh = json["refresh_token"].as_str().unwrap_or_default().to_string();
    if access.is_empty() {
        Ok(None)
    } else {
        Ok(Some((access, refresh)))
    }
}

use std::sync::RwLock;
use std::time::{Duration, Instant};

use regex::Regex;
use reqwest::Client;

pub struct PoTokenStore {
    visitor_data: RwLock<Option<(String, Instant)>>,
    po_token: RwLock<Option<(String, Instant)>>,
    ttl: Duration,
}

impl Default for PoTokenStore {
    fn default() -> Self {
        Self::new()
    }
}

impl PoTokenStore {
    pub fn new() -> Self {
        Self {
            visitor_data: RwLock::new(None),
            po_token: RwLock::new(None),
            ttl: Duration::from_secs(60 * 30),
        }
    }

    pub fn peek_visitor_data(&self) -> Option<String> {
        let guard = self.visitor_data.read().ok()?;
        let (val, at) = guard.as_ref()?;
        if at.elapsed() < self.ttl {
            Some(val.clone())
        } else {
            None
        }
    }

    pub fn set_visitor_data(&self, vd: String) {
        if let Ok(mut guard) = self.visitor_data.write() {
            *guard = Some((vd, Instant::now()));
        }
    }

    pub fn peek_po_token(&self) -> Option<String> {
        let guard = self.po_token.read().ok()?;
        let (val, at) = guard.as_ref()?;
        if at.elapsed() < self.ttl {
            Some(val.clone())
        } else {
            None
        }
    }

    pub fn set_po_token(&self, token: String) {
        if let Ok(mut guard) = self.po_token.write() {
            *guard = Some((token, Instant::now()));
        }
    }

    /// Mirrors Android PoTokenGate: fetches homepage with consent cookie to grab ytcfg VISITOR_DATA.
    pub async fn ensure_visitor_data(&self, http: &Client) -> Option<String> {
        if let Some(v) = self.peek_visitor_data() {
            return Some(v);
        }

        if let Ok(resp) = http
            .get("https://www.youtube.com/")
            .header("Cookie", "CONSENT=YES+cb.20240101-00-p0.en+FX+111;")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            )
            .send()
            .await
        {
            if let Ok(html) = resp.text().await {
                if let Some(vd) = extract_visitor_data(&html) {
                    self.set_visitor_data(vd.clone());
                    return Some(vd);
                }
            }
        }
        None
    }
}

pub fn extract_visitor_data(html: &str) -> Option<String> {
    let re = Regex::new(r#""VISITOR_DATA"\s*:\s*"([^"]+)""#).ok()?;
    re.captures(html)
        .and_then(|c| c.get(1))
        .map(|m| m.as_str().to_string())
}

use std::collections::HashMap;
use std::sync::RwLock;
use std::time::{Duration, Instant};

use serde_json::{json, Value};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum ClientLane {
    Android,
    AndroidVr,
    Ios,
    VisionOs,
    TvSimplyEmbedded,
    WebEmbedded,
    Mweb,
    WebRemix,
    Web,
}

impl ClientLane {
    pub fn name(self) -> &'static str {
        match self {
            Self::Android => "ANDROID",
            Self::AndroidVr => "ANDROID_VR",
            Self::Ios => "IOS",
            Self::VisionOs => "VISIONOS",
            Self::TvSimplyEmbedded => "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            Self::WebEmbedded => "WEB_EMBEDDED_PLAYER",
            Self::Mweb => "MWEB",
            Self::WebRemix => "WEB_REMIX",
            Self::Web => "WEB",
        }
    }

    pub fn client_version(self) -> &'static str {
        match self {
            Self::Android => "20.10.38",
            Self::AndroidVr => "1.65.10",
            Self::Ios => "20.10.4",
            Self::VisionOs => "0.1",
            Self::TvSimplyEmbedded => "2.0",
            Self::WebEmbedded => "1.20261201.01.00",
            Self::Mweb => "2.20261201.01.00",
            Self::WebRemix => "1.20261201.01.00",
            Self::Web => "2.20261201.01.00",
        }
    }

    pub fn user_agent(self) -> &'static str {
        match self {
            Self::Android => "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
            Self::AndroidVr => "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            Self::Ios => "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            Self::VisionOs => "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15",
            Self::TvSimplyEmbedded => "Mozilla/5.0 (SMART-TV; LINUX; Tizen 6.5) AppleWebKit/537.36 (KHTML, like Gecko) Version/6.5 TV Safari/537.36",
            Self::WebEmbedded | Self::Web | Self::WebRemix => "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            Self::Mweb => "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1",
        }
    }

    pub fn client_name_id(self) -> &'static str {
        match self {
            Self::Android => "3",
            Self::AndroidVr => "28",
            Self::Ios => "5",
            Self::VisionOs => "101",
            Self::TvSimplyEmbedded => "85",
            Self::WebEmbedded => "56",
            Self::Mweb => "2",
            Self::WebRemix => "67",
            Self::Web => "1",
        }
    }

    pub fn is_web_client(self) -> bool {
        matches!(
            self,
            Self::Web | Self::WebEmbedded | Self::WebRemix | Self::Mweb | Self::TvSimplyEmbedded
        )
    }

    pub fn context_json(self, visitor_data: Option<&str>) -> Value {
        let mut client = json!({
            "clientName": self.name(),
            "clientVersion": self.client_version(),
            "hl": "en",
            "gl": "US",
        });
        if let Some(vd) = visitor_data {
            client["visitorData"] = Value::String(vd.to_string());
        }
        match self {
            Self::Android => {
                client["androidSdkVersion"] = json!(34);
                client["osName"] = json!("Android");
                client["osVersion"] = json!("14");
            }
            Self::AndroidVr => {
                client["deviceMake"] = json!("Oculus");
                client["deviceModel"] = json!("Quest 3");
                client["osName"] = json!("Android");
                client["osVersion"] = json!("12L");
                client["androidSdkVersion"] = json!(32);
            }
            Self::Ios => {
                client["deviceMake"] = json!("Apple");
                client["deviceModel"] = json!("iPhone16,2");
                client["osName"] = json!("iPhone");
                client["osVersion"] = json!("18.3.2.22D82");
            }
            Self::VisionOs => {
                client["deviceMake"] = json!("Apple");
                client["deviceModel"] = json!("RealityDevice14,1");
                client["osName"] = json!("visionOS");
                client["osVersion"] = json!("1.3.21O771");
            }
            _ => {}
        }
        let mut root = json!({ "client": client });
        if matches!(self, Self::TvSimplyEmbedded | Self::WebEmbedded) {
            root["thirdParty"] = json!({ "embedUrl": "https://www.youtube.com/" });
        }
        root
    }
}

/// Ports MeeTube Android's PhoneSourcePlanner: rotates /player client lanes and cools down 403 lanes.
pub struct PhoneSourcePlanner {
    cooldowns: RwLock<HashMap<ClientLane, Instant>>,
    cooldown_duration: Duration,
    last_good: RwLock<ClientLane>,
}

impl Default for PhoneSourcePlanner {
    fn default() -> Self {
        Self::new()
    }
}

impl PhoneSourcePlanner {
    pub fn new() -> Self {
        Self {
            cooldowns: RwLock::new(HashMap::new()),
            cooldown_duration: Duration::from_secs(120),
            last_good: RwLock::new(ClientLane::Android),
        }
    }

    pub fn active_lane_name(&self) -> String {
        self.last_good
            .read()
            .map(|l| l.name().to_string())
            .unwrap_or_else(|_| ClientLane::Android.name().to_string())
    }

    pub fn mark_good(&self, lane: ClientLane) {
        if let Ok(mut g) = self.last_good.write() {
            *g = lane;
        }
    }

    pub fn mark_forbidden(&self, lane: ClientLane) {
        if let Ok(mut map) = self.cooldowns.write() {
            map.insert(lane, Instant::now());
        }
    }

    pub fn ordered_lanes(&self, music_mode: bool) -> Vec<ClientLane> {
        let base = if music_mode {
            vec![
                ClientLane::Ios,
                ClientLane::Android,
                ClientLane::AndroidVr,
                ClientLane::VisionOs,
                ClientLane::WebRemix,
                ClientLane::Web,
            ]
        } else {
            vec![
                ClientLane::Android,
                ClientLane::AndroidVr,
                ClientLane::Ios,
                ClientLane::VisionOs,
                ClientLane::WebEmbedded,
                ClientLane::Mweb,
                ClientLane::Web,
            ]
        };

        let mut healthy = Vec::new();
        let mut cooled = Vec::new();
        let map = self.cooldowns.read().ok();
        for lane in base {
            let is_cooled = map
                .as_ref()
                .and_then(|m| m.get(&lane))
                .map(|at| at.elapsed() < self.cooldown_duration)
                .unwrap_or(false);
            if is_cooled {
                cooled.push(lane);
            } else {
                healthy.push(lane);
            }
        }
        healthy.extend(cooled);
        healthy
    }
}

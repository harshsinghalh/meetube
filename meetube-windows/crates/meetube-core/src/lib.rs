pub mod db;
pub mod downloader;
pub mod innertube;
pub mod integrations;
pub mod models;
pub mod proxy;
pub mod updater;

use std::path::PathBuf;
use std::sync::Arc;

use anyhow::Result;
pub use db::Database;
pub use downloader::DownloadManager;
pub use innertube::client::InnerTubeClient;
pub use proxy::ProxyHandle;

pub struct AppContext {
    pub db: Arc<Database>,
    pub innertube: Arc<InnerTubeClient>,
    pub downloader: Arc<DownloadManager>,
}

impl AppContext {
    pub fn default_data_dir() -> PathBuf {
        dirs::config_dir()
            .unwrap_or_else(std::env::temp_dir)
            .join("MeeTube")
    }

    pub fn initialize_default() -> Result<Self> {
        let dir = Self::default_data_dir();
        Self::initialize_at(dir.join("meetube.db"))
    }

    pub fn initialize_at(db_path: PathBuf) -> Result<Self> {
        let db = Arc::new(Database::open(db_path)?);
        let innertube = Arc::new(InnerTubeClient::new()?);
        let downloader = Arc::new(DownloadManager::new());
        Ok(Self {
            db,
            innertube,
            downloader,
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::models::{HistoryItem, PlaylistItem, SubscriptionRecord};
    use chrono::Utc;

    #[test]
    fn test_db_roundtrip_and_stress_seed() {
        let dir = tempfile::tempdir().unwrap();
        let db = Database::open(dir.path().join("test.db")).unwrap();
        assert_eq!(db.integrity_check().unwrap(), "ok");

        db.upsert_history(&HistoryItem {
            video_id: "dQw4w9WgXcQ".into(),
            title: "Test Video".into(),
            author: "Tester".into(),
            channel_id: "UC123".into(),
            thumbnail_url: "https://example.com/t.jpg".into(),
            duration_sec: 212.0,
            position_sec: 42.0,
            app_mode: "meetube".into(),
            watched_at: Utc::now().timestamp(),
        })
        .unwrap();
        assert_eq!(db.list_history(10, 0, None).unwrap().len(), 1);

        let pl = db.create_playlist("Favorites", "My picks").unwrap();
        db.add_to_playlist(&PlaylistItem {
            playlist_id: pl.id.clone(),
            video_id: "dQw4w9WgXcQ".into(),
            position: 0,
            title: "Test Video".into(),
            author: "Tester".into(),
            thumbnail_url: "https://example.com/t.jpg".into(),
            duration_sec: 212.0,
            added_at: Utc::now().timestamp(),
        })
        .unwrap();
        assert_eq!(db.get_playlist_items(&pl.id).unwrap().len(), 1);

        db.upsert_subscription(&SubscriptionRecord {
            channel_id: "UC123".into(),
            title: "Tester".into(),
            handle: "@tester".into(),
            avatar_url: None,
            banner_url: None,
            subscriber_text: "1M subscribers".into(),
            auto_download: true,
            subscribed_at: Utc::now().timestamp(),
        })
        .unwrap();
        assert_eq!(db.list_subscriptions().unwrap().len(), 1);

        // Stress seed check: 2050 history + 520 playlist items + 210 subs
        db.seed_stress_data(2050, 520, 210).unwrap();
        let (h, p, s, _d) = db.table_counts().unwrap();
        assert!(h >= 2050);
        assert!(p >= 4);
        assert!(s >= 210);
        assert_eq!(db.integrity_check().unwrap(), "ok");
    }
}

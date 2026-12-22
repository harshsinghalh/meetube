use std::path::{Path, PathBuf};
use std::sync::Mutex;

use anyhow::{Context, Result};
use chrono::Utc;
use rusqlite::{params, Connection, OptionalExtension};
use serde_json::Value;

use crate::models::{
    AccountInfo, DownloadJob, HistoryItem, NotificationItem, PlaylistItem, PlaylistRecord,
    SubscriptionRecord,
};

pub struct Database {
    path: PathBuf,
    conn: Mutex<Connection>,
}

impl Database {
    pub fn open(path: impl AsRef<Path>) -> Result<Self> {
        let path = path.as_ref().to_path_buf();
        if let Some(parent) = path.parent() {
            std::fs::create_dir_all(parent)
                .with_context(|| format!("failed to create db dir {}", parent.display()))?;
        }
        let conn = Connection::open(&path)
            .with_context(|| format!("failed to open sqlite db {}", path.display()))?;

        conn.execute_batch(
            "PRAGMA journal_mode = WAL;
             PRAGMA synchronous = NORMAL;
             PRAGMA busy_timeout = 5000;
             PRAGMA foreign_keys = ON;
             PRAGMA temp_store = MEMORY;",
        )?;

        let db = Self {
            path,
            conn: Mutex::new(conn),
        };
        db.migrate()?;
        Ok(db)
    }

    pub fn path(&self) -> &Path {
        &self.path
    }

    fn migrate(&self) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute_batch(
            "CREATE TABLE IF NOT EXISTS watch_history (
                video_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                channel_id TEXT NOT NULL DEFAULT '',
                thumbnail_url TEXT NOT NULL,
                duration_sec REAL NOT NULL DEFAULT 0,
                position_sec REAL NOT NULL DEFAULT 0,
                app_mode TEXT NOT NULL DEFAULT 'meetube',
                watched_at INTEGER NOT NULL,
                metadata_json TEXT NOT NULL DEFAULT '{}'
            );
            CREATE INDEX IF NOT EXISTS idx_history_watched_at ON watch_history(watched_at DESC);

            CREATE TABLE IF NOT EXISTS playlists (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                is_system INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL DEFAULT 'local',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS playlist_items (
                playlist_id TEXT NOT NULL,
                video_id TEXT NOT NULL,
                position INTEGER NOT NULL,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                thumbnail_url TEXT NOT NULL,
                duration_sec REAL NOT NULL DEFAULT 0,
                added_at INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, video_id),
                FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
            );
            CREATE INDEX IF NOT EXISTS idx_playlist_items_pos ON playlist_items(playlist_id, position ASC);

            CREATE TABLE IF NOT EXISTS subscriptions (
                channel_id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                handle TEXT NOT NULL DEFAULT '',
                avatar_url TEXT,
                banner_url TEXT,
                subscriber_text TEXT NOT NULL DEFAULT '',
                auto_download INTEGER NOT NULL DEFAULT 0,
                subscribed_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS downloads (
                id TEXT PRIMARY KEY,
                video_id TEXT NOT NULL,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                thumbnail_url TEXT NOT NULL,
                kind TEXT NOT NULL,
                quality_label TEXT NOT NULL,
                codec TEXT NOT NULL DEFAULT '',
                container TEXT NOT NULL,
                file_path TEXT NOT NULL,
                bytes_downloaded INTEGER NOT NULL DEFAULT 0,
                bytes_total INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL,
                progress REAL NOT NULL DEFAULT 0,
                error_message TEXT,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            );
            CREATE INDEX IF NOT EXISTS idx_downloads_created_at ON downloads(created_at DESC);

            CREATE TABLE IF NOT EXISTS settings (
                key TEXT PRIMARY KEY,
                value_json TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS accounts (
                id TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                email TEXT,
                avatar_url TEXT,
                token_type TEXT NOT NULL DEFAULT 'guest',
                refresh_token_enc TEXT,
                visitor_data TEXT,
                is_active INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS sponsorblock_cache (
                video_id TEXT PRIMARY KEY,
                segments_json TEXT NOT NULL,
                fetched_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS enrichment_cache (
                provider TEXT NOT NULL,
                video_id TEXT NOT NULL,
                payload_json TEXT NOT NULL,
                fetched_at INTEGER NOT NULL,
                PRIMARY KEY (provider, video_id)
            );

            CREATE TABLE IF NOT EXISTS lyrics_cache (
                cache_key TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                duration_sec INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL,
                is_synced INTEGER NOT NULL DEFAULT 0,
                lines_json TEXT NOT NULL,
                plain_lyrics TEXT,
                fetched_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS feed_cache (
                cache_key TEXT PRIMARY KEY,
                payload_json TEXT NOT NULL,
                fetched_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS notifications (
                id TEXT PRIMARY KEY,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                video_id TEXT,
                channel_id TEXT,
                thumbnail_url TEXT,
                is_read INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            );

            CREATE TABLE IF NOT EXISTS session_state (
                key TEXT PRIMARY KEY,
                value_json TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            );",
        )?;

        let now = Utc::now().timestamp();
        conn.execute(
            "INSERT OR IGNORE INTO playlists (id, title, description, is_system, source, created_at, updated_at)
             VALUES ('watch_later', 'Watch Later', 'Saved videos to watch later', 1, 'local', ?1, ?1)",
            params![now],
        )?;
        conn.execute(
            "INSERT OR IGNORE INTO playlists (id, title, description, is_system, source, created_at, updated_at)
             VALUES ('liked_videos', 'Liked Videos', 'Your liked videos', 1, 'local', ?1, ?1)",
            params![now],
        )?;
        conn.execute(
            "INSERT OR IGNORE INTO playlists (id, title, description, is_system, source, created_at, updated_at)
             VALUES ('liked_music', 'Liked Songs (MeeTune)', 'Your favorite tracks in MeeTune', 1, 'local', ?1, ?1)",
            params![now],
        )?;
        conn.execute(
            "INSERT OR IGNORE INTO accounts (id, display_name, token_type, is_active, created_at)
             VALUES ('guest', 'Guest', 'guest', 1, ?1)",
            params![now],
        )?;
        Ok(())
    }

    pub fn integrity_check(&self) -> Result<String> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let res: String = conn.query_row("PRAGMA integrity_check", [], |row| row.get(0))?;
        Ok(res)
    }

    pub fn table_counts(&self) -> Result<(i64, i64, i64, i64)> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let history: i64 = conn.query_row("SELECT COUNT(*) FROM watch_history", [], |r| r.get(0))?;
        let playlists: i64 = conn.query_row("SELECT COUNT(*) FROM playlists", [], |r| r.get(0))?;
        let subs: i64 = conn.query_row("SELECT COUNT(*) FROM subscriptions", [], |r| r.get(0))?;
        let downloads: i64 = conn.query_row("SELECT COUNT(*) FROM downloads", [], |r| r.get(0))?;
        Ok((history, playlists, subs, downloads))
    }

    // ---- Settings ----
    pub fn get_setting(&self, key: &str) -> Result<Option<Value>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let raw: Option<String> = conn
            .query_row("SELECT value_json FROM settings WHERE key = ?1", params![key], |r| r.get(0))
            .optional()?;
        match raw {
            Some(s) => Ok(Some(serde_json::from_str(&s).unwrap_or(Value::Null))),
            None => Ok(None),
        }
    }

    pub fn get_all_settings(&self) -> Result<serde_json::Map<String, Value>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut stmt = conn.prepare("SELECT key, value_json FROM settings")?;
        let mut map = serde_json::Map::new();
        let rows = stmt.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))?;
        for row in rows {
            let (k, v) = row?;
            map.insert(k, serde_json::from_str(&v).unwrap_or(Value::Null));
        }
        Ok(map)
    }

    pub fn set_setting(&self, key: &str, value: &Value) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let now = Utc::now().timestamp();
        conn.execute(
            "INSERT INTO settings (key, value_json, updated_at)
             VALUES (?1, ?2, ?3)
             ON CONFLICT(key) DO UPDATE SET value_json = excluded.value_json, updated_at = excluded.updated_at",
            params![key, serde_json::to_string(value)?, now],
        )?;
        Ok(())
    }

    // ---- History ----
    pub fn upsert_history(&self, item: &HistoryItem) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT INTO watch_history (video_id, title, author, channel_id, thumbnail_url, duration_sec, position_sec, app_mode, watched_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)
             ON CONFLICT(video_id) DO UPDATE SET
               title = excluded.title,
               author = excluded.author,
               channel_id = excluded.channel_id,
               thumbnail_url = excluded.thumbnail_url,
               duration_sec = excluded.duration_sec,
               position_sec = excluded.position_sec,
               app_mode = excluded.app_mode,
               watched_at = excluded.watched_at",
            params![
                item.video_id,
                item.title,
                item.author,
                item.channel_id,
                item.thumbnail_url,
                item.duration_sec,
                item.position_sec,
                item.app_mode,
                item.watched_at,
            ],
        )?;
        Ok(())
    }

    pub fn list_history(&self, limit: usize, offset: usize, mode: Option<&str>) -> Result<Vec<HistoryItem>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut out = Vec::new();
        if let Some(m) = mode {
            let mut stmt = conn.prepare(
                "SELECT video_id, title, author, channel_id, thumbnail_url, duration_sec, position_sec, app_mode, watched_at
                 FROM watch_history WHERE app_mode = ?1 ORDER BY watched_at DESC LIMIT ?2 OFFSET ?3",
            )?;
            let rows = stmt.query_map(params![m, limit as i64, offset as i64], map_history_row)?;
            for r in rows {
                out.push(r?);
            }
        } else {
            let mut stmt = conn.prepare(
                "SELECT video_id, title, author, channel_id, thumbnail_url, duration_sec, position_sec, app_mode, watched_at
                 FROM watch_history ORDER BY watched_at DESC LIMIT ?1 OFFSET ?2",
            )?;
            let rows = stmt.query_map(params![limit as i64, offset as i64], map_history_row)?;
            for r in rows {
                out.push(r?);
            }
        }
        Ok(out)
    }

    pub fn remove_history(&self, video_id: &str) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute("DELETE FROM watch_history WHERE video_id = ?1", params![video_id])?;
        Ok(())
    }

    pub fn clear_history(&self) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute("DELETE FROM watch_history", [])?;
        Ok(())
    }

    // ---- Playlists ----
    pub fn list_playlists(&self) -> Result<Vec<PlaylistRecord>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut stmt = conn.prepare(
            "SELECT p.id, p.title, p.description, p.is_system, p.source, p.updated_at,
                    (SELECT COUNT(*) FROM playlist_items pi WHERE pi.playlist_id = p.id) AS cnt,
                    (SELECT pi.thumbnail_url FROM playlist_items pi WHERE pi.playlist_id = p.id ORDER BY pi.position ASC LIMIT 1) AS thumb
             FROM playlists p
             ORDER BY p.is_system DESC, p.updated_at DESC",
        )?;
        let rows = stmt.query_map([], |r| {
            Ok(PlaylistRecord {
                id: r.get(0)?,
                title: r.get(1)?,
                description: r.get(2)?,
                is_system: r.get::<_, i64>(3)? != 0,
                source: r.get(4)?,
                updated_at: r.get(5)?,
                item_count: r.get::<_, i64>(6)? as usize,
                thumbnail_url: r.get(7)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(Into::into)
    }

    pub fn create_playlist(&self, title: &str, description: &str) -> Result<PlaylistRecord> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let id = uuid::Uuid::new_v4().to_string();
        let now = Utc::now().timestamp();
        conn.execute(
            "INSERT INTO playlists (id, title, description, is_system, source, created_at, updated_at)
             VALUES (?1, ?2, ?3, 0, 'local', ?4, ?4)",
            params![id, title, description, now],
        )?;
        Ok(PlaylistRecord {
            id,
            title: title.to_string(),
            description: description.to_string(),
            is_system: false,
            source: "local".to_string(),
            item_count: 0,
            thumbnail_url: None,
            updated_at: now,
        })
    }

    pub fn add_to_playlist(&self, item: &PlaylistItem) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let now = Utc::now().timestamp();
        let max_pos: i64 = conn
            .query_row(
                "SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlist_id = ?1",
                params![item.playlist_id],
                |r| r.get(0),
            )
            .unwrap_or(-1);
        conn.execute(
            "INSERT INTO playlist_items (playlist_id, video_id, position, title, author, thumbnail_url, duration_sec, added_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)
             ON CONFLICT(playlist_id, video_id) DO UPDATE SET
               title = excluded.title,
               author = excluded.author,
               thumbnail_url = excluded.thumbnail_url,
               duration_sec = excluded.duration_sec",
            params![
                item.playlist_id,
                item.video_id,
                max_pos + 1,
                item.title,
                item.author,
                item.thumbnail_url,
                item.duration_sec,
                now
            ],
        )?;
        conn.execute("UPDATE playlists SET updated_at = ?1 WHERE id = ?2", params![now, item.playlist_id])?;
        Ok(())
    }

    pub fn get_playlist_items(&self, playlist_id: &str) -> Result<Vec<PlaylistItem>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut stmt = conn.prepare(
            "SELECT playlist_id, video_id, position, title, author, thumbnail_url, duration_sec, added_at
             FROM playlist_items WHERE playlist_id = ?1 ORDER BY position ASC",
        )?;
        let rows = stmt.query_map(params![playlist_id], |r| {
            Ok(PlaylistItem {
                playlist_id: r.get(0)?,
                video_id: r.get(1)?,
                position: r.get(2)?,
                title: r.get(3)?,
                author: r.get(4)?,
                thumbnail_url: r.get(5)?,
                duration_sec: r.get(6)?,
                added_at: r.get(7)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(Into::into)
    }

    pub fn remove_from_playlist(&self, playlist_id: &str, video_id: &str) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "DELETE FROM playlist_items WHERE playlist_id = ?1 AND video_id = ?2",
            params![playlist_id, video_id],
        )?;
        Ok(())
    }

    // ---- Subscriptions ----
    pub fn upsert_subscription(&self, sub: &SubscriptionRecord) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT INTO subscriptions (channel_id, title, handle, avatar_url, banner_url, subscriber_text, auto_download, subscribed_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8)
             ON CONFLICT(channel_id) DO UPDATE SET
               title = excluded.title,
               handle = excluded.handle,
               avatar_url = excluded.avatar_url,
               banner_url = excluded.banner_url,
               subscriber_text = excluded.subscriber_text,
               auto_download = excluded.auto_download",
            params![
                sub.channel_id,
                sub.title,
                sub.handle,
                sub.avatar_url,
                sub.banner_url,
                sub.subscriber_text,
                sub.auto_download as i64,
                sub.subscribed_at
            ],
        )?;
        Ok(())
    }

    pub fn remove_subscription(&self, channel_id: &str) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute("DELETE FROM subscriptions WHERE channel_id = ?1", params![channel_id])?;
        Ok(())
    }

    pub fn list_subscriptions(&self) -> Result<Vec<SubscriptionRecord>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut stmt = conn.prepare(
            "SELECT channel_id, title, handle, avatar_url, banner_url, subscriber_text, auto_download, subscribed_at
             FROM subscriptions ORDER BY subscribed_at DESC",
        )?;
        let rows = stmt.query_map([], |r| {
            Ok(SubscriptionRecord {
                channel_id: r.get(0)?,
                title: r.get(1)?,
                handle: r.get(2)?,
                avatar_url: r.get(3)?,
                banner_url: r.get(4)?,
                subscriber_text: r.get(5)?,
                auto_download: r.get::<_, i64>(6)? != 0,
                subscribed_at: r.get(7)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(Into::into)
    }

    // ---- Downloads ----
    pub fn upsert_download(&self, job: &DownloadJob) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT INTO downloads (id, video_id, title, author, thumbnail_url, kind, quality_label, codec, container, file_path, bytes_downloaded, bytes_total, status, progress, error_message, created_at, updated_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17)
             ON CONFLICT(id) DO UPDATE SET
               codec = excluded.codec,
               file_path = excluded.file_path,
               bytes_downloaded = excluded.bytes_downloaded,
               bytes_total = excluded.bytes_total,
               status = excluded.status,
               progress = excluded.progress,
               error_message = excluded.error_message,
               updated_at = excluded.updated_at",
            params![
                job.id,
                job.video_id,
                job.title,
                job.author,
                job.thumbnail_url,
                job.kind,
                job.quality_label,
                job.codec,
                job.container,
                job.file_path,
                job.bytes_downloaded as i64,
                job.bytes_total as i64,
                job.status,
                job.progress,
                job.error_message,
                job.created_at,
                job.updated_at
            ],
        )?;
        Ok(())
    }

    pub fn list_downloads(&self) -> Result<Vec<DownloadJob>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut stmt = conn.prepare(
            "SELECT id, video_id, title, author, thumbnail_url, kind, quality_label, codec, container, file_path, bytes_downloaded, bytes_total, status, progress, error_message, created_at, updated_at
             FROM downloads ORDER BY created_at DESC",
        )?;
        let rows = stmt.query_map([], map_download_row)?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(Into::into)
    }

    pub fn get_download(&self, id: &str) -> Result<Option<DownloadJob>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.query_row(
            "SELECT id, video_id, title, author, thumbnail_url, kind, quality_label, codec, container, file_path, bytes_downloaded, bytes_total, status, progress, error_message, created_at, updated_at
             FROM downloads WHERE id = ?1",
            params![id],
            map_download_row,
        )
        .optional()
        .map_err(Into::into)
    }

    pub fn find_completed_download_for_video(&self, video_id: &str) -> Result<Option<DownloadJob>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.query_row(
            "SELECT id, video_id, title, author, thumbnail_url, kind, quality_label, codec, container, file_path, bytes_downloaded, bytes_total, status, progress, error_message, created_at, updated_at
             FROM downloads WHERE video_id = ?1 AND status = 'completed' ORDER BY updated_at DESC LIMIT 1",
            params![video_id],
            map_download_row,
        )
        .optional()
        .map_err(Into::into)
    }

    pub fn delete_download(&self, id: &str) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute("DELETE FROM downloads WHERE id = ?1", params![id])?;
        Ok(())
    }

    // ---- Accounts ----
    pub fn list_accounts(&self) -> Result<Vec<AccountInfo>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut stmt = conn.prepare(
            "SELECT id, display_name, email, avatar_url, token_type, is_active FROM accounts ORDER BY is_active DESC, created_at DESC",
        )?;
        let rows = stmt.query_map([], |r| {
            let token_type: String = r.get(4)?;
            Ok(AccountInfo {
                id: r.get(0)?,
                display_name: r.get(1)?,
                email: r.get(2)?,
                avatar_url: r.get(3)?,
                is_guest: token_type == "guest",
                is_active: r.get::<_, i64>(5)? != 0,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(Into::into)
    }

    pub fn upsert_account(&self, id: &str, name: &str, email: Option<&str>, avatar: Option<&str>, token_type: &str, refresh_token: Option<&str>) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let now = Utc::now().timestamp();
        conn.execute("UPDATE accounts SET is_active = 0", [])?;
        conn.execute(
            "INSERT INTO accounts (id, display_name, email, avatar_url, token_type, refresh_token_enc, is_active, created_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, 1, ?7)
             ON CONFLICT(id) DO UPDATE SET display_name = excluded.display_name, email = excluded.email, avatar_url = excluded.avatar_url, refresh_token_enc = excluded.refresh_token_enc, is_active = 1",
            params![id, name, email, avatar, token_type, refresh_token, now],
        )?;
        Ok(())
    }

    pub fn sign_out_to_guest(&self) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute("UPDATE accounts SET is_active = 0", [])?;
        conn.execute("UPDATE accounts SET is_active = 1 WHERE id = 'guest'", [])?;
        Ok(())
    }

    // ---- Notifications ----
    pub fn list_notifications(&self) -> Result<Vec<NotificationItem>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let mut stmt = conn.prepare(
            "SELECT id, kind, title, body, video_id, channel_id, thumbnail_url, is_read, created_at
             FROM notifications ORDER BY created_at DESC LIMIT 100",
        )?;
        let rows = stmt.query_map([], |r| {
            Ok(NotificationItem {
                id: r.get(0)?,
                kind: r.get(1)?,
                title: r.get(2)?,
                body: r.get(3)?,
                video_id: r.get(4)?,
                channel_id: r.get(5)?,
                thumbnail_url: r.get(6)?,
                is_read: r.get::<_, i64>(7)? != 0,
                created_at: r.get(8)?,
            })
        })?;
        rows.collect::<rusqlite::Result<Vec<_>>>().map_err(Into::into)
    }

    pub fn upsert_notification(&self, n: &NotificationItem) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT OR REPLACE INTO notifications (id, kind, title, body, video_id, channel_id, thumbnail_url, is_read, created_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)",
            params![n.id, n.kind, n.title, n.body, n.video_id, n.channel_id, n.thumbnail_url, n.is_read as i64, n.created_at],
        )?;
        Ok(())
    }

    // ---- Caches ----
    pub fn get_sponsorblock_cache(&self, video_id: &str, max_age_sec: i64) -> Result<Option<String>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let min_ts = Utc::now().timestamp() - max_age_sec;
        conn.query_row(
            "SELECT segments_json FROM sponsorblock_cache WHERE video_id = ?1 AND fetched_at >= ?2",
            params![video_id, min_ts],
            |r| r.get(0),
        )
        .optional()
        .map_err(Into::into)
    }

    pub fn set_sponsorblock_cache(&self, video_id: &str, json: &str) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT OR REPLACE INTO sponsorblock_cache (video_id, segments_json, fetched_at) VALUES (?1, ?2, ?3)",
            params![video_id, json, Utc::now().timestamp()],
        )?;
        Ok(())
    }

    pub fn get_enrichment_cache(&self, provider: &str, video_id: &str, max_age_sec: i64) -> Result<Option<String>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let min_ts = Utc::now().timestamp() - max_age_sec;
        conn.query_row(
            "SELECT payload_json FROM enrichment_cache WHERE provider = ?1 AND video_id = ?2 AND fetched_at >= ?3",
            params![provider, video_id, min_ts],
            |r| r.get(0),
        )
        .optional()
        .map_err(Into::into)
    }

    pub fn set_enrichment_cache(&self, provider: &str, video_id: &str, json: &str) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT OR REPLACE INTO enrichment_cache (provider, video_id, payload_json, fetched_at) VALUES (?1, ?2, ?3, ?4)",
            params![provider, video_id, json, Utc::now().timestamp()],
        )?;
        Ok(())
    }

    pub fn get_lyrics_cache(&self, cache_key: &str) -> Result<Option<String>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.query_row(
            "SELECT lines_json FROM lyrics_cache WHERE cache_key = ?1",
            params![cache_key],
            |r| r.get(0),
        )
        .optional()
        .map_err(Into::into)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn set_lyrics_cache(&self, cache_key: &str, title: &str, artist: &str, duration_sec: i64, source: &str, is_synced: bool, full_json: &str, plain: Option<&str>) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT OR REPLACE INTO lyrics_cache (cache_key, title, artist, duration_sec, source, is_synced, lines_json, plain_lyrics, fetched_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)",
            params![cache_key, title, artist, duration_sec, source, is_synced as i64, full_json, plain, Utc::now().timestamp()],
        )?;
        Ok(())
    }

    pub fn get_feed_cache(&self, key: &str, max_age_sec: i64) -> Result<Option<String>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let min_ts = Utc::now().timestamp() - max_age_sec;
        conn.query_row(
            "SELECT payload_json FROM feed_cache WHERE cache_key = ?1 AND fetched_at >= ?2",
            params![key, min_ts],
            |r| r.get(0),
        )
        .optional()
        .map_err(Into::into)
    }

    pub fn set_feed_cache(&self, key: &str, payload: &str) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT OR REPLACE INTO feed_cache (cache_key, payload_json, fetched_at) VALUES (?1, ?2, ?3)",
            params![key, payload, Utc::now().timestamp()],
        )?;
        Ok(())
    }

    pub fn set_session_state(&self, key: &str, value: &Value) -> Result<()> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        conn.execute(
            "INSERT OR REPLACE INTO session_state (key, value_json, updated_at) VALUES (?1, ?2, ?3)",
            params![key, serde_json::to_string(value)?, Utc::now().timestamp()],
        )?;
        Ok(())
    }

    pub fn get_session_state(&self, key: &str) -> Result<Option<Value>> {
        let conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let raw: Option<String> = conn
            .query_row("SELECT value_json FROM session_state WHERE key = ?1", params![key], |r| r.get(0))
            .optional()?;
        Ok(raw.and_then(|s| serde_json::from_str(&s).ok()))
    }

    /// Used by Vector 6 stress test to populate thousands of rows in a single transaction.
    pub fn seed_stress_data(&self, history_count: usize, playlist_items: usize, subs_count: usize) -> Result<()> {
        let mut conn = self.conn.lock().map_err(|_| anyhow::anyhow!("db mutex poisoned"))?;
        let tx = conn.transaction()?;
        let now = Utc::now().timestamp();

        {
            let mut stmt = tx.prepare(
                "INSERT OR REPLACE INTO watch_history (video_id, title, author, channel_id, thumbnail_url, duration_sec, position_sec, app_mode, watched_at)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)",
            )?;
            for i in 0..history_count {
                let vid = format!("STRESS_{i:05}");
                let mode = if i % 4 == 0 { "meetune" } else { "meetube" };
                stmt.execute(params![
                    vid,
                    format!("Stress Benchmark Video #{i} — 4K60 HDR Test"),
                    format!("Channel {}", i % 40),
                    format!("UC_STRESS_{:03}", i % 40),
                    "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                    180.0 + (i % 900) as f64,
                    (i % 120) as f64,
                    mode,
                    now - i as i64
                ])?;
            }
        }

        tx.execute(
            "INSERT OR IGNORE INTO playlists (id, title, description, is_system, source, created_at, updated_at)
             VALUES ('stress_playlist', 'Stress Test Collection', '500+ entries for virtualized scroll test', 0, 'local', ?1, ?1)",
            params![now],
        )?;
        {
            let mut stmt = tx.prepare(
                "INSERT OR REPLACE INTO playlist_items (playlist_id, video_id, position, title, author, thumbnail_url, duration_sec, added_at)
                 VALUES ('stress_playlist', ?1, ?2, ?3, ?4, ?5, ?6, ?7)",
            )?;
            for i in 0..playlist_items {
                stmt.execute(params![
                    format!("PLIST_{i:04}"),
                    i as i64,
                    format!("Playlist Track #{i}"),
                    format!("Artist {}", i % 25),
                    "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg",
                    240.0 + (i % 300) as f64,
                    now - i as i64
                ])?;
            }
        }

        {
            let mut stmt = tx.prepare(
                "INSERT OR REPLACE INTO subscriptions (channel_id, title, handle, avatar_url, subscriber_text, auto_download, subscribed_at)
                 VALUES (?1, ?2, ?3, NULL, ?4, ?5, ?6)",
            )?;
            for i in 0..subs_count {
                stmt.execute(params![
                    format!("UC_SUB_{i:04}"),
                    format!("Creator Channel #{i}"),
                    format!("@creator{i}"),
                    format!("{}K subscribers", 10 + i * 3),
                    (i % 10 == 0) as i64,
                    now - i as i64
                ])?;
            }
        }

        tx.commit()?;
        Ok(())
    }
}

fn map_history_row(r: &rusqlite::Row<'_>) -> rusqlite::Result<HistoryItem> {
    Ok(HistoryItem {
        video_id: r.get(0)?,
        title: r.get(1)?,
        author: r.get(2)?,
        channel_id: r.get(3)?,
        thumbnail_url: r.get(4)?,
        duration_sec: r.get(5)?,
        position_sec: r.get(6)?,
        app_mode: r.get(7)?,
        watched_at: r.get(8)?,
    })
}

fn map_download_row(r: &rusqlite::Row<'_>) -> rusqlite::Result<DownloadJob> {
    Ok(DownloadJob {
        id: r.get(0)?,
        video_id: r.get(1)?,
        title: r.get(2)?,
        author: r.get(3)?,
        thumbnail_url: r.get(4)?,
        kind: r.get(5)?,
        quality_label: r.get(6)?,
        codec: r.get(7)?,
        container: r.get(8)?,
        file_path: r.get(9)?,
        bytes_downloaded: r.get::<_, i64>(10)?.max(0) as u64,
        bytes_total: r.get::<_, i64>(11)?.max(0) as u64,
        status: r.get(12)?,
        progress: r.get(13)?,
        error_message: r.get(14)?,
        created_at: r.get(15)?,
        updated_at: r.get(16)?,
    })
}

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::sync::{Arc, Mutex};
use std::sync::atomic::{AtomicBool, Ordering};

use anyhow::{Context, Result};
use chrono::Utc;
use futures_util::StreamExt;
use tokio::io::AsyncWriteExt;
use tokio::process::Command;

use crate::innertube::formats::{parse_quality_height, select_best_audio, select_best_progressive, select_best_video};
use crate::models::{DownloadJob, DownloadRequest};
use crate::AppContext;

#[derive(Default)]
pub struct DownloadManager {
    cancel_flags: Mutex<HashMap<String, Arc<AtomicBool>>>,
}

impl DownloadManager {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn cancel(&self, id: &str) {
        if let Ok(guard) = self.cancel_flags.lock() {
            if let Some(flag) = guard.get(id) {
                flag.store(true, Ordering::Relaxed);
            }
        }
    }

    pub fn find_ffmpeg() -> Option<PathBuf> {
        let candidates = if cfg!(target_os = "windows") {
            vec!["ffmpeg.exe", "bin\\ffmpeg.exe", "sidecar\\ffmpeg.exe"]
        } else {
            vec!["ffmpeg", "/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg"]
        };
        for c in candidates {
            let p = PathBuf::from(c);
            if p.exists() {
                return Some(p);
            }
        }
        if let Ok(exe) = std::env::current_exe() {
            if let Some(dir) = exe.parent() {
                let sidecar = dir.join(if cfg!(target_os = "windows") { "ffmpeg.exe" } else { "ffmpeg" });
                if sidecar.exists() {
                    return Some(sidecar);
                }
            }
        }
        // Check PATH via Command
        let bin = if cfg!(target_os = "windows") { "ffmpeg.exe" } else { "ffmpeg" };
        if std::process::Command::new(bin)
            .arg("-version")
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .status()
            .is_ok()
        {
            return Some(PathBuf::from(bin));
        }
        None
    }

    pub fn default_download_dir() -> PathBuf {
        dirs::download_dir()
            .unwrap_or_else(std::env::temp_dir)
            .join("MeeTube")
    }

    pub fn enqueue(&self, ctx: Arc<AppContext>, req: DownloadRequest) -> Result<DownloadJob> {
        let id = uuid::Uuid::new_v4().to_string();
        let now = Utc::now().timestamp();
        let out_dir = req
            .output_dir
            .as_deref()
            .filter(|s| !s.trim().is_empty())
            .map(PathBuf::from)
            .unwrap_or_else(|| {
                ctx.db
                    .get_setting("download_dir")
                    .ok()
                    .flatten()
                    .and_then(|v| v.as_str().map(PathBuf::from))
                    .unwrap_or_else(Self::default_download_dir)
            });
        std::fs::create_dir_all(&out_dir)?;

        let safe_title: String = req
            .title
            .chars()
            .map(|c| match c {
                '<' | '>' | ':' | '"' | '/' | '\\' | '|' | '?' | '*' => '_',
                c if c.is_control() => '_',
                c => c,
            })
            .take(80)
            .collect();
        let safe_title = safe_title.trim().trim_end_matches('.');
        let ext = match req.container.to_ascii_lowercase().as_str() {
            "mp3" | "m4a" | "opus" | "mkv" | "mp4" => req.container.to_ascii_lowercase(),
            _ if req.kind == "audio" => "m4a".into(),
            _ => "mp4".into(),
        };
        let final_path = out_dir.join(format!("{} [{}].{}", safe_title, req.video_id, ext));

        let job = DownloadJob {
            id: id.clone(),
            video_id: req.video_id.clone(),
            title: req.title.clone(),
            author: req.author.clone(),
            thumbnail_url: req.thumbnail_url.clone(),
            kind: req.kind.clone(),
            quality_label: req.quality.clone(),
            codec: String::new(),
            container: ext,
            file_path: final_path.to_string_lossy().to_string(),
            bytes_downloaded: 0,
            bytes_total: 0,
            status: "queued".into(),
            progress: 0.0,
            error_message: None,
            created_at: now,
            updated_at: now,
        };
        ctx.db.upsert_download(&job)?;

        let flag = Arc::new(AtomicBool::new(false));
        if let Ok(mut guard) = self.cancel_flags.lock() {
            guard.insert(id.clone(), flag.clone());
        }

        let job_clone = job.clone();
        let ctx_clone = ctx.clone();
        tokio::spawn(async move {
            let res = run_download_job(ctx_clone.clone(), job_clone.clone(), req, final_path, flag).await;
            if let Err(e) = res {
                let mut failed = job_clone;
                failed.status = if e.to_string() == "canceled" { "canceled" } else { "failed" }.into();
                failed.error_message = Some(e.to_string());
                failed.updated_at = Utc::now().timestamp();
                let _ = ctx_clone.db.upsert_download(&failed);
            }
            if let Ok(mut g) = ctx_clone.downloader.cancel_flags.lock() {
                g.remove(&id);
            }
        });

        Ok(job)
    }
}

async fn run_download_job(
    ctx: Arc<AppContext>,
    mut job: DownloadJob,
    req: DownloadRequest,
    final_path: PathBuf,
    cancel: Arc<AtomicBool>,
) -> Result<()> {
    job.status = "downloading".into();
    job.updated_at = Utc::now().timestamp();
    ctx.db.upsert_download(&job)?;

    let max_height = if req.quality == "best" { 2160 } else { parse_quality_height(&req.quality) };
    let streams = ctx
        .innertube
        .resolve_player(&req.video_id, req.kind == "audio", max_height, "auto")
        .await?;

    let ffmpeg = DownloadManager::find_ffmpeg();
    let temp_dir = final_path.parent().unwrap_or_else(|| Path::new("."));

    if req.kind == "audio" {
        let preferred_audio = if job.container == "opus" { "opus" } else { "m4a" };
        let fmt = select_best_audio(&streams.formats, preferred_audio)
            .or_else(|| select_best_progressive(&streams.formats, 720))
            .context("No suitable audio stream available")?;
        job.codec = fmt.codecs.clone();
        job.bytes_total = fmt.content_length.unwrap_or(0);
        ctx.db.upsert_download(&job)?;

        let tmp_audio = temp_dir.join(format!("{}.audio.part", job.id));
        download_stream_to_file(&ctx, &mut job, &fmt.url, &tmp_audio, &cancel, 0, 1.0).await?;

        if let Some(ff) = ffmpeg {
            job.status = "muxing".into();
            job.updated_at = Utc::now().timestamp();
            ctx.db.upsert_download(&job)?;
            let mut cmd = Command::new(ff);
            cmd.arg("-y").arg("-i").arg(&tmp_audio);
            match job.container.as_str() {
                "mp3" => {
                    cmd.args(["-vn", "-c:a", "libmp3lame", "-q:a", "2"]);
                }
                "opus" => {
                    cmd.args(["-vn", "-c:a", "copy"]);
                }
                _ => {
                    cmd.args(["-vn", "-c:a", "aac", "-b:a", "192k"]);
                }
            }
            let status = cmd.arg(&final_path).status().await?;
            let _ = tokio::fs::remove_file(&tmp_audio).await;
            if !status.success() {
                anyhow::bail!("ffmpeg audio extraction failed with status {status}");
            }
        } else {
            tokio::fs::rename(&tmp_audio, &final_path).await?;
        }
    } else if let Some(ff) = ffmpeg {
        let video_fmt = select_best_video(&streams.formats, max_height, "auto")
            .context("No video stream found")?;
        let audio_fmt = select_best_audio(&streams.formats, "m4a")
            .or_else(|| select_best_audio(&streams.formats, "opus"));
        job.codec = video_fmt.codecs.clone();
        let total = video_fmt.content_length.unwrap_or(0)
            + audio_fmt.and_then(|a| a.content_length).unwrap_or(0);
        job.bytes_total = total;
        ctx.db.upsert_download(&job)?;

        let tmp_v = temp_dir.join(format!("{}.video.part", job.id));
        download_stream_to_file(&ctx, &mut job, &video_fmt.url, &tmp_v, &cancel, 0, 0.72).await?;

        if let Some(af) = audio_fmt {
            let tmp_a = temp_dir.join(format!("{}.audio.part", job.id));
            let base = video_fmt.content_length.unwrap_or(job.bytes_downloaded);
            download_stream_to_file(&ctx, &mut job, &af.url, &tmp_a, &cancel, base, 0.96).await?;

            job.status = "muxing".into();
            job.updated_at = Utc::now().timestamp();
            ctx.db.upsert_download(&job)?;

            let status = Command::new(ff)
                .args(["-y", "-i"])
                .arg(&tmp_v)
                .args(["-i"])
                .arg(&tmp_a)
                .args(["-c", "copy", "-movflags", "+faststart"])
                .arg(&final_path)
                .status()
                .await?;
            let _ = tokio::fs::remove_file(&tmp_v).await;
            let _ = tokio::fs::remove_file(&tmp_a).await;
            if !status.success() {
                anyhow::bail!("ffmpeg mux failed with status {status}");
            }
        } else {
            tokio::fs::rename(&tmp_v, &final_path).await?;
        }
    } else {
        // No ffmpeg available: fall back to best progressive stream with audio included
        let fmt = select_best_progressive(&streams.formats, max_height)
            .context("No progressive stream available (install ffmpeg for 4K muxing)")?;
        job.codec = fmt.codecs.clone();
        job.bytes_total = fmt.content_length.unwrap_or(0);
        ctx.db.upsert_download(&job)?;
        download_stream_to_file(&ctx, &mut job, &fmt.url, &final_path, &cancel, 0, 1.0).await?;
    }

    if req.include_subtitles.unwrap_or(false) {
        if let Some(track) = streams.captions.first() {
            if let Ok(cues) = ctx.innertube.fetch_transcript(&track.base_url).await {
                let mut vtt = String::from("WEBVTT\n\n");
                for c in cues {
                    vtt.push_str(&format!(
                        "{} --> {}\n{}\n\n",
                        fmt_vtt_ts(c.start_sec),
                        fmt_vtt_ts(c.end_sec),
                        c.text
                    ));
                }
                let vtt_path = final_path.with_extension("vtt");
                let _ = tokio::fs::write(vtt_path, vtt).await;
            }
        }
    }

    let meta = tokio::fs::metadata(&final_path).await?;
    job.bytes_downloaded = meta.len();
    job.bytes_total = meta.len();
    job.progress = 1.0;
    job.status = "completed".into();
    job.updated_at = Utc::now().timestamp();
    ctx.db.upsert_download(&job)?;
    Ok(())
}

async fn download_stream_to_file(
    ctx: &AppContext,
    job: &mut DownloadJob,
    url: &str,
    dest: &Path,
    cancel: &AtomicBool,
    base_bytes: u64,
    progress_cap: f64,
) -> Result<()> {
    let mut file = tokio::fs::File::create(dest).await?;
    let mut downloaded: u64 = 0;

    let resp = ctx
        .innertube
        .media_http
        .get(url)
        .header(
            "User-Agent",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        )
        .send()
        .await?;
    if !resp.status().is_success() {
        anyhow::bail!("Media download HTTP {}", resp.status());
    }
    let content_len = resp.content_length().unwrap_or(0);
    if job.bytes_total == 0 && content_len > 0 {
        job.bytes_total = base_bytes + content_len;
    }

    let mut stream = resp.bytes_stream();
    let mut last_flush = std::time::Instant::now();
    while let Some(chunk) = stream.next().await {
        if cancel.load(Ordering::Relaxed) {
            let _ = tokio::fs::remove_file(dest).await;
            anyhow::bail!("canceled");
        }
        let bytes = chunk?;
        file.write_all(&bytes).await?;
        downloaded += bytes.len() as u64;
        if last_flush.elapsed().as_millis() >= 250 {
            job.bytes_downloaded = base_bytes + downloaded;
            if job.bytes_total > 0 {
                job.progress = ((job.bytes_downloaded as f64) / (job.bytes_total as f64))
                    .clamp(0.0, progress_cap);
            }
            job.updated_at = Utc::now().timestamp();
            let _ = ctx.db.upsert_download(job);
            last_flush = std::time::Instant::now();
        }
    }
    file.flush().await?;
    job.bytes_downloaded = base_bytes + downloaded;
    if job.bytes_total > 0 {
        job.progress = ((job.bytes_downloaded as f64) / (job.bytes_total as f64))
            .clamp(0.0, progress_cap);
    }
    ctx.db.upsert_download(job)?;
    Ok(())
}

fn fmt_vtt_ts(sec: f64) -> String {
    let total_ms = (sec.max(0.0) * 1000.0) as u64;
    let h = total_ms / 3_600_000;
    let m = (total_ms % 3_600_000) / 60_000;
    let s = (total_ms % 60_000) / 1000;
    let ms = total_ms % 1000;
    format!("{h:02}:{m:02}:{s:02}.{ms:03}")
}

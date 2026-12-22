use serde::{Deserialize, Serialize};
use tauri::{AppHandle, Emitter};

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MediaMetadataUpdate {
    pub title: String,
    pub artist: String,
    pub cover_url: Option<String>,
    pub playing: bool,
    pub duration_sec: f64,
    pub position_sec: f64,
}

#[cfg(target_os = "windows")]
pub fn apply_window_vibrancy(window: &tauri::WebviewWindow) {
    if window_vibrancy::apply_mica(window, Some(true)).is_err() {
        let _ = window_vibrancy::apply_acrylic(window, Some((10, 10, 14, 185)));
    }
}

#[cfg(not(target_os = "windows"))]
pub fn apply_window_vibrancy(_window: &tauri::WebviewWindow) {}

#[cfg(target_os = "windows")]
pub struct SmtcController {
    controls: souvlaki::MediaControls,
}

#[cfg(target_os = "windows")]
impl SmtcController {
    pub fn new(app: AppHandle, hwnd: *mut std::ffi::c_void) -> Option<Self> {
        let config = souvlaki::PlatformConfig {
            dbus_name: "io.yash.meetube",
            display_name: "MeeTube",
            hwnd: Some(hwnd),
        };
        let mut controls = souvlaki::MediaControls::new(config).ok()?;
        let _ = controls.attach(move |event: souvlaki::MediaControlEvent| {
            let cmd = match event {
                souvlaki::MediaControlEvent::Play => "play",
                souvlaki::MediaControlEvent::Pause => "pause",
                souvlaki::MediaControlEvent::Toggle => "toggle",
                souvlaki::MediaControlEvent::Next => "next",
                souvlaki::MediaControlEvent::Previous => "prev",
                _ => return,
            };
            let _ = app.emit("smtc-action", cmd);
        });
        Some(Self { controls })
    }

    pub fn update(&mut self, meta: &MediaMetadataUpdate) {
        let duration = if meta.duration_sec > 0.0 {
            Some(std::time::Duration::from_secs_f64(meta.duration_sec))
        } else {
            None
        };
        let _ = self.controls.set_metadata(souvlaki::MediaMetadata {
            title: Some(&meta.title),
            artist: Some(&meta.artist),
            album: Some("MeeTube"),
            cover_url: meta.cover_url.as_deref(),
            duration,
        });
        let progress = Some(souvlaki::MediaPosition(std::time::Duration::from_secs_f64(
            meta.position_sec.max(0.0),
        )));
        let playback = if meta.playing {
            souvlaki::MediaPlayback::Playing { progress }
        } else {
            souvlaki::MediaPlayback::Paused { progress }
        };
        let _ = self.controls.set_playback(playback);
    }
}

#[cfg(not(target_os = "windows"))]
pub struct SmtcController;

#[cfg(not(target_os = "windows"))]
impl SmtcController {
    pub fn new(_app: AppHandle, _hwnd: *mut std::ffi::c_void) -> Option<Self> {
        None
    }

    pub fn update(&mut self, _meta: &MediaMetadataUpdate) {}
}

mod windows_native;

use std::sync::{Arc, Mutex};

use meetube_core::{AppContext, ProxyHandle};
use tauri::menu::{Menu, MenuItem};
use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
use tauri::{AppHandle, Manager, State, WebviewUrl, WebviewWindowBuilder, WindowEvent};
use windows_native::{MediaMetadataUpdate, SmtcController};

struct DesktopState {
    ctx: Arc<AppContext>,
    proxy: ProxyHandle,
    smtc: Mutex<Option<SmtcController>>,
}

#[tauri::command]
fn get_backend_base_url(state: State<'_, DesktopState>) -> String {
    state.proxy.base_url.clone()
}

#[tauri::command]
fn update_smtc(state: State<'_, DesktopState>, meta: MediaMetadataUpdate) {
    if let Ok(mut guard) = state.smtc.lock() {
        if let Some(ctrl) = guard.as_mut() {
            ctrl.update(&meta);
        }
    }
}

#[tauri::command]
async fn open_pip_window(app: AppHandle, video_id: String, time_sec: f64) -> Result<(), String> {
    if let Some(existing) = app.get_webview_window("pip") {
        let _ = existing.show();
        let _ = existing.set_focus();
        let _ = existing.set_always_on_top(true);
        let _ = tauri::Emitter::emit(
            &existing,
            "pip-load",
            serde_json::json!({ "videoId": video_id, "timeSec": time_sec }),
        );
        return Ok(());
    }

    let encoded_id = video_id.replace('&', "").replace('"', "");
    let url = format!("index.html#pip?v={encoded_id}&t={time_sec:.1}");
    let pip = WebviewWindowBuilder::new(&app, "pip", WebviewUrl::App(url.into()))
        .title("MeeTube PiP")
        .inner_size(420.0, 236.0)
        .min_inner_size(280.0, 158.0)
        .decorations(false)
        .transparent(true)
        .always_on_top(true)
        .resizable(true)
        .shadow(true)
        .build()
        .map_err(|e| e.to_string())?;
    windows_native::apply_window_vibrancy(&pip);
    Ok(())
}

#[tauri::command]
fn close_pip_window(app: AppHandle) -> Result<(), String> {
    if let Some(win) = app.get_webview_window("pip") {
        win.close().map_err(|e| e.to_string())?;
    }
    Ok(())
}

#[tauri::command]
fn set_close_to_tray(state: State<'_, DesktopState>, enabled: bool) -> Result<(), String> {
    state
        .ctx
        .db
        .set_setting("close_to_tray", &serde_json::json!(enabled))
        .map_err(|e| e.to_string())
}

#[tauri::command]
fn quit_app(app: AppHandle) {
    app.exit(0);
}

pub fn run() {
    tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| "meetube_core=info,meetube_desktop=info".into()),
        )
        .init();

    let ctx = Arc::new(AppContext::initialize_default().expect("failed to initialize MeeTube core"));
    let runtime = tokio::runtime::Runtime::new().expect("failed to start tokio runtime");
    let proxy = runtime
        .block_on(meetube_core::proxy::start_server(ctx.clone(), 0))
        .expect("failed to start local stream proxy");

    // Keep tokio runtime alive for the lifetime of the process
    std::mem::forget(runtime);

    let desktop_state = DesktopState {
        ctx: ctx.clone(),
        proxy,
        smtc: Mutex::new(None),
    };

    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .manage(desktop_state)
        .setup(|app| {
            if let Some(main_win) = app.get_webview_window("main") {
                windows_native::apply_window_vibrancy(&main_win);
                #[cfg(target_os = "windows")]
                {
                    if let Ok(hwnd) = main_win.hwnd() {
                        let ctrl = SmtcController::new(app.handle().clone(), hwnd.0 as *mut std::ffi::c_void);
                        if let Some(state) = app.try_state::<DesktopState>() {
                            if let Ok(mut guard) = state.smtc.lock() {
                                *guard = ctrl;
                            }
                        }
                    }
                }
            }

            let show_i = MenuItem::with_id(app, "show", "Open MeeTube", true, None::<&str>)?;
            let toggle_i = MenuItem::with_id(app, "toggle", "Play / Pause", true, None::<&str>)?;
            let next_i = MenuItem::with_id(app, "next", "Next Track", true, None::<&str>)?;
            let quit_i = MenuItem::with_id(app, "quit", "Quit MeeTube", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&show_i, &toggle_i, &next_i, &quit_i])?;

            if let Some(icon) = app.default_window_icon().cloned() {
                let _ = TrayIconBuilder::with_id("meetube-tray")
                    .icon(icon)
                    .tooltip("MeeTube")
                    .menu(&menu)
                    .on_menu_event(|app, event| match event.id.as_ref() {
                        "show" => {
                            if let Some(w) = app.get_webview_window("main") {
                                let _ = w.show();
                                let _ = w.set_focus();
                            }
                        }
                        "toggle" => {
                            let _ = tauri::Emitter::emit(app, "smtc-action", "toggle");
                        }
                        "next" => {
                            let _ = tauri::Emitter::emit(app, "smtc-action", "next");
                        }
                        "quit" => {
                            app.exit(0);
                        }
                        _ => {}
                    })
                    .on_tray_icon_event(|tray, event| {
                        if let TrayIconEvent::Click {
                            button: MouseButton::Left,
                            button_state: MouseButtonState::Up,
                            ..
                        } = event
                        {
                            if let Some(w) = tray.app_handle().get_webview_window("main") {
                                let _ = w.show();
                                let _ = w.set_focus();
                            }
                        }
                    })
                    .build(app)?;
            }

            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                if window.label() == "main" {
                    let close_to_tray = window
                        .app_handle()
                        .try_state::<DesktopState>()
                        .and_then(|s| s.ctx.db.get_setting("close_to_tray").ok().flatten())
                        .and_then(|v| v.as_bool())
                        .unwrap_or(true);
                    if close_to_tray {
                        api.prevent_close();
                        let _ = window.hide();
                    }
                }
            }
        })
        .invoke_handler(tauri::generate_handler![
            get_backend_base_url,
            update_smtc,
            open_pip_window,
            close_pip_window,
            set_close_to_tray,
            quit_app
        ])
        .run(tauri::generate_context!())
        .expect("error while running MeeTube desktop application");
}

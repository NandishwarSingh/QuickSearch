mod engine;

use std::path::Path;
use std::process::Command;

use serde_json::{json, Value};
use tauri::{Emitter, Manager, RunEvent, State};
use tauri_plugin_global_shortcut::{Code, GlobalShortcutExt, Modifiers, Shortcut, ShortcutState};

use engine::Engine;

/// Forwards one request to the engine and returns its result or its error object.
#[tauri::command]
async fn engine_call(engine: State<'_, Engine>, method: String, params: Option<Value>) -> Result<Value, Value> {
    engine.call(&method, params.unwrap_or_else(|| json!({}))).await
}

fn existing_absolute(path: &str) -> Result<&Path, Value> {
    let p = Path::new(path);
    if !p.is_absolute() || !p.exists() {
        return Err(json!({ "code": "missing", "message": "That file isn't there any more. It may have been moved or deleted." }));
    }
    Ok(p)
}

fn launch(cmd: &mut Command) -> Result<(), Value> {
    cmd.spawn()
        .map(|_| ())
        .map_err(|_| json!({ "code": "open-failed", "message": "The system couldn't open that." }))
}

/// Opens a file with its default app.
#[tauri::command]
fn open_path(path: String) -> Result<(), Value> {
    let p = existing_absolute(&path)?;
    #[cfg(target_os = "macos")]
    return launch(Command::new("open").arg(p));
    #[cfg(target_os = "windows")]
    return launch(Command::new("explorer").arg(p));
    #[cfg(all(unix, not(target_os = "macos")))]
    return launch(Command::new("xdg-open").arg(p));
}

/// Shows a file selected in Finder (or the platform's file manager).
#[tauri::command]
fn reveal_path(path: String) -> Result<(), Value> {
    let p = existing_absolute(&path)?;
    #[cfg(target_os = "macos")]
    return launch(Command::new("open").arg("-R").arg(p));
    #[cfg(target_os = "windows")]
    return launch(Command::new("explorer").arg(format!("/select,{}", p.display())));
    #[cfg(all(unix, not(target_os = "macos")))]
    return launch(Command::new("xdg-open").arg(p.parent().unwrap_or(p)));
}

pub fn run() {
    // Option+Space brings the window forward from anywhere.
    let summon = Shortcut::new(Some(Modifiers::ALT), Code::Space);

    let app = tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(
            tauri_plugin_global_shortcut::Builder::new()
                .with_handler(move |app, shortcut, event| {
                    if shortcut == &summon && event.state() == ShortcutState::Pressed {
                        if let Some(window) = app.get_webview_window("main") {
                            let _ = window.unminimize();
                            let _ = window.show();
                            let _ = window.set_focus();
                            let _ = window.emit("summon", ());
                        }
                    }
                })
                .build(),
        )
        .setup(move |app| {
            let engine = Engine::start(app.handle()).map_err(|e| -> Box<dyn std::error::Error> { e.into() })?;
            app.manage(engine);
            // Another app may already own the shortcut; the window works the same without it.
            let _ = app.global_shortcut().register(summon);
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![engine_call, open_path, reveal_path])
        .build(tauri::generate_context!())
        .expect("failed to build the app");

    app.run(|handle, event| {
        if let RunEvent::Exit = event {
            if let Some(engine) = handle.try_state::<Engine>() {
                engine.stop();
            }
        }
    });
}

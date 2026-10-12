//! Runs the Java search engine as a child process and talks to it over
//! stdin/stdout, one JSON object per line.
//!
//! Requests carry an id. A reader thread matches each reply to the request
//! that is waiting for it, and forwards anything without an id (index
//! progress and the like) to the window as an event.

use std::collections::HashMap;
use std::io::{BufRead, BufReader, Write};
use std::path::{Path, PathBuf};
use std::process::{Child, ChildStdin, Command, Stdio};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use serde::Serialize;
use serde_json::{json, Value};
use tauri::{AppHandle, Emitter, Manager};
use tokio::sync::oneshot;

type Reply = Result<Value, Value>;
type Waiters = Arc<Mutex<HashMap<u64, oneshot::Sender<Reply>>>>;

pub struct Engine {
    stdin: Mutex<Option<ChildStdin>>,
    child: Mutex<Option<Child>>,
    waiters: Waiters,
    next_id: AtomicU64,
}

#[derive(Clone, Serialize)]
struct EngineEvent {
    name: String,
    data: Value,
}

impl Engine {
    pub fn start(app: &AppHandle) -> Result<Engine, String> {
        let (java, jar) = locate(app)?;
        let data_dir = app
            .path()
            .app_data_dir()
            .map_err(|e| format!("no data folder: {e}"))?;
        std::fs::create_dir_all(&data_dir).map_err(|e| format!("cannot create {}: {e}", data_dir.display()))?;
        let log = std::fs::File::create(data_dir.join("engine.log")).ok();

        let mut cmd = Command::new(&java);
        cmd.arg("-XX:+ExitOnOutOfMemoryError")
            .arg("-Dfile.encoding=UTF-8")
            .arg("-jar")
            .arg(&jar)
            .arg("--data-dir")
            .arg(&data_dir)
            .stdin(Stdio::piped())
            .stdout(Stdio::piped());
        match log {
            Some(f) => cmd.stderr(Stdio::from(f)),
            None => cmd.stderr(Stdio::null()),
        };
        let mut child = cmd
            .spawn()
            .map_err(|e| format!("could not start {}: {e}", java.display()))?;

        let stdin = child.stdin.take().ok_or("engine has no stdin")?;
        let stdout = child.stdout.take().ok_or("engine has no stdout")?;
        let waiters: Waiters = Arc::new(Mutex::new(HashMap::new()));

        let reader_waiters = waiters.clone();
        let handle = app.clone();
        std::thread::Builder::new()
            .name("engine-reader".into())
            .spawn(move || {
                for line in BufReader::new(stdout).lines() {
                    let Ok(line) = line else { break };
                    let Ok(msg) = serde_json::from_str::<Value>(&line) else { continue };
                    if let Some(id) = msg.get("id").and_then(Value::as_u64) {
                        let waiter = reader_waiters.lock().unwrap().remove(&id);
                        if let Some(tx) = waiter {
                            let reply = match msg.get("error") {
                                Some(err) if !err.is_null() => Err(err.clone()),
                                _ => Ok(msg.get("result").cloned().unwrap_or(Value::Null)),
                            };
                            let _ = tx.send(reply);
                        }
                    } else if let Some(name) = msg.get("event").and_then(Value::as_str) {
                        let data = msg.get("data").cloned().unwrap_or(Value::Null);
                        let _ = handle.emit("engine", EngineEvent { name: name.to_string(), data });
                    }
                }
                // The engine is gone. Fail everything still waiting and tell the window.
                reader_waiters.lock().unwrap().clear();
                let _ = handle.emit("engine", EngineEvent { name: "engine.stopped".into(), data: Value::Null });
            })
            .map_err(|e| e.to_string())?;

        Ok(Engine {
            stdin: Mutex::new(Some(stdin)),
            child: Mutex::new(Some(child)),
            waiters,
            next_id: AtomicU64::new(1),
        })
    }

    pub async fn call(&self, method: &str, params: Value) -> Reply {
        let id = self.next_id.fetch_add(1, Ordering::Relaxed);
        let (tx, rx) = oneshot::channel();
        self.waiters.lock().unwrap().insert(id, tx);
        let line = json!({ "id": id, "method": method, "params": params }).to_string();
        {
            let mut guard = self.stdin.lock().unwrap();
            let sent = match guard.as_mut() {
                Some(stdin) => writeln!(stdin, "{line}").and_then(|_| stdin.flush()).is_ok(),
                None => false,
            };
            if !sent {
                self.waiters.lock().unwrap().remove(&id);
                return Err(stopped());
            }
        }
        match tokio::time::timeout(Duration::from_secs(120), rx).await {
            Ok(Ok(reply)) => reply,
            Ok(Err(_)) => Err(stopped()),
            Err(_) => {
                self.waiters.lock().unwrap().remove(&id);
                Err(json!({ "code": "timeout", "message": "The search engine took too long to answer." }))
            }
        }
    }

    /// Closes stdin so the engine saves its index and exits, then waits a little for it.
    pub fn stop(&self) {
        self.stdin.lock().unwrap().take();
        if let Some(mut child) = self.child.lock().unwrap().take() {
            for _ in 0..40 {
                if let Ok(Some(_)) = child.try_wait() {
                    return;
                }
                std::thread::sleep(Duration::from_millis(50));
            }
            let _ = child.kill();
            let _ = child.wait();
        }
    }
}

fn stopped() -> Value {
    json!({ "code": "engine-stopped", "message": "The search engine stopped. Restart QuickSearch to bring it back." })
}

/// The bundled runtime and jar in a release build, or a system `java` and the
/// freshly built jar during development.
fn locate(app: &AppHandle) -> Result<(PathBuf, PathBuf), String> {
    if let Ok(res) = app.path().resource_dir() {
        let java = res.join("runtime").join("bin").join(java_exe());
        let jar = res.join("engine").join("quicksearch-engine.jar");
        if java.is_file() && jar.is_file() {
            make_executable(&res.join("runtime"));
            return Ok((java, jar));
        }
    }
    let jar = std::env::var_os("QUICKSEARCH_JAR")
        .map(PathBuf::from)
        .unwrap_or_else(|| {
            Path::new(env!("CARGO_MANIFEST_DIR")).join("../../engine/build/quicksearch-engine.jar")
        });
    if !jar.is_file() {
        return Err(format!("engine jar not found at {}; run scripts/build-engine.sh", jar.display()));
    }
    let java = std::env::var_os("QUICKSEARCH_JAVA")
        .map(PathBuf::from)
        .or_else(|| std::env::var_os("JAVA_HOME").map(|h| PathBuf::from(h).join("bin").join(java_exe())))
        .unwrap_or_else(|| PathBuf::from(java_exe()));
    Ok((java, jar))
}

fn java_exe() -> &'static str {
    if cfg!(windows) { "java.exe" } else { "java" }
}

/// Bundling can drop the executable bit on resources; put it back on the two binaries the JVM needs.
#[cfg(unix)]
fn make_executable(runtime: &Path) {
    use std::os::unix::fs::PermissionsExt;
    for rel in ["bin/java", "lib/jspawnhelper"] {
        let p = runtime.join(rel);
        if let Ok(meta) = std::fs::metadata(&p) {
            let mut perm = meta.permissions();
            if perm.mode() & 0o111 == 0 {
                perm.set_mode(0o755);
                let _ = std::fs::set_permissions(&p, perm);
            }
        }
    }
}

#[cfg(not(unix))]
fn make_executable(_runtime: &Path) {}

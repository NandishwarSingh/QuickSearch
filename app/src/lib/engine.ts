import type { Status } from "./types";

/**
 * Talks to the Java engine. Inside the desktop app that goes through the
 * Rust shell; in a plain browser during development it goes through the
 * small HTTP bridge in dev/bridge.mjs.
 */
export class EngineError extends Error {
  readonly code: string;
  readonly ref?: string;

  constructor(code: string, message: string, ref?: string) {
    super(message);
    this.code = code;
    this.ref = ref;
  }
}

export const inDesktopApp = typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;

function toError(raw: unknown): EngineError {
  if (raw instanceof EngineError) return raw;
  if (raw && typeof raw === "object" && "message" in raw) {
    const r = raw as { code?: string; message: string; ref?: string };
    return new EngineError(r.code ?? "error", r.message, r.ref);
  }
  return new EngineError("unreachable", "QuickSearch couldn't reach its search engine.");
}

export async function call<T>(method: string, params: Record<string, unknown> = {}): Promise<T> {
  if (inDesktopApp) {
    const { invoke } = await import("@tauri-apps/api/core");
    try {
      return await invoke<T>("engine_call", { method, params });
    } catch (e) {
      throw toError(e);
    }
  }
  let res: Response;
  try {
    res = await fetch("/__engine/call", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ method, params }),
    });
  } catch {
    throw toError(null);
  }
  const body = (await res.json().catch(() => null)) as { result?: T; error?: unknown } | null;
  if (!body) throw toError(null);
  if (body.error) throw toError(body.error);
  return body.result as T;
}

export type EngineListener = (name: string, data: unknown) => void;

export function onEngineEvent(listener: EngineListener): () => void {
  if (inDesktopApp) {
    let stop: (() => void) | undefined;
    let cancelled = false;
    import("@tauri-apps/api/event").then(({ listen }) =>
      listen<{ name: string; data: unknown }>("engine", (e) => listener(e.payload.name, e.payload.data)).then((un) => {
        if (cancelled) un();
        else stop = un;
      }),
    );
    return () => {
      cancelled = true;
      stop?.();
    };
  }
  const source = new EventSource("/__engine/events");
  source.onmessage = (m) => {
    const { name, data } = JSON.parse(m.data) as { name: string; data: unknown };
    listener(name, data);
  };
  return () => source.close();
}

export function onSummon(listener: () => void): () => void {
  if (!inDesktopApp) return () => {};
  let stop: (() => void) | undefined;
  import("@tauri-apps/api/event").then(({ listen }) => listen("summon", listener).then((un) => (stop = un)));
  return () => stop?.();
}

async function system(command: "open_path" | "reveal_path", path: string): Promise<void> {
  if (inDesktopApp) {
    const { invoke } = await import("@tauri-apps/api/core");
    try {
      await invoke(command, { path });
    } catch (e) {
      throw toError(e);
    }
    return;
  }
  await fetch(`/__engine/${command === "open_path" ? "open" : "reveal"}`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ path }),
  });
}

export const openPath = (path: string) => system("open_path", path);
export const revealPath = (path: string) => system("reveal_path", path);

export async function pickFolder(): Promise<string | null> {
  if (inDesktopApp) {
    const { open } = await import("@tauri-apps/plugin-dialog");
    const picked = await open({ directory: true, multiple: false, title: "Add a folder to the index" });
    return typeof picked === "string" ? picked : null;
  }
  return window.prompt("Folder to add");
}

export async function copyText(text: string): Promise<void> {
  await navigator.clipboard.writeText(text);
}

export const getStatus = () => call<Status>("app.status");

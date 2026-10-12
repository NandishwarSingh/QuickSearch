// Development only: lets the UI run in a normal browser by standing in for
// the desktop shell. Starts the engine jar, relays requests to it over
// stdin/stdout, and streams its events as server-sent events.
//
//   node dev/bridge.mjs        (then `npm run dev` and open localhost:5173)
//
// QS_DATA_DIR and QS_HOME override where the engine keeps its data and what
// it treats as the home folder.
import { spawn } from "node:child_process";
import { createServer } from "node:http";
import { createInterface } from "node:readline";
import { fileURLToPath } from "node:url";

const root = fileURLToPath(new URL("../..", import.meta.url));
const jar = process.env.QS_JAR ?? `${root}engine/build/quicksearch-engine.jar`;
const dataDir = process.env.QS_DATA_DIR ?? `${root}app/.dev-data`;
const args = ["-jar", jar, "--data-dir", dataDir];
if (process.env.QS_HOME) args.push("--home", process.env.QS_HOME);

const engine = spawn(process.env.QS_JAVA ?? "java", args, { stdio: ["pipe", "pipe", "inherit"] });
const waiting = new Map();
const streams = new Set();
let nextId = 1;

createInterface({ input: engine.stdout }).on("line", (line) => {
  let msg;
  try {
    msg = JSON.parse(line);
  } catch {
    return;
  }
  if (msg.id != null && waiting.has(msg.id)) {
    waiting.get(msg.id)(msg);
    waiting.delete(msg.id);
  } else if (msg.event) {
    const payload = `data: ${JSON.stringify({ name: msg.event, data: msg.data })}\n\n`;
    for (const res of streams) res.write(payload);
  }
});
engine.on("exit", (code) => {
  console.error(`engine exited (${code})`);
  process.exit(1);
});

function readBody(req) {
  return new Promise((resolve) => {
    let body = "";
    req.on("data", (c) => (body += c));
    req.on("end", () => resolve(body ? JSON.parse(body) : {}));
  });
}

createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/__engine/events") {
    res.writeHead(200, { "content-type": "text/event-stream", "cache-control": "no-cache", connection: "keep-alive" });
    res.write(": connected\n\n");
    streams.add(res);
    req.on("close", () => streams.delete(res));
    return;
  }
  if (req.method === "POST" && req.url === "/__engine/call") {
    const { method, params } = await readBody(req);
    const id = nextId++;
    waiting.set(id, (msg) => {
      res.writeHead(200, { "content-type": "application/json" });
      res.end(JSON.stringify(msg.error ? { error: msg.error } : { result: msg.result }));
    });
    engine.stdin.write(JSON.stringify({ id, method, params }) + "\n");
    return;
  }
  if (req.method === "POST" && (req.url === "/__engine/open" || req.url === "/__engine/reveal")) {
    const { path } = await readBody(req);
    console.log(`${req.url.endsWith("open") ? "open" : "reveal"}: ${path}`);
    res.writeHead(204).end();
    return;
  }
  res.writeHead(404).end();
}).listen(5174, "127.0.0.1", () => console.log("engine bridge on http://127.0.0.1:5174"));

process.on("SIGINT", () => {
  engine.stdin.end();
  setTimeout(() => process.exit(0), 1500);
});

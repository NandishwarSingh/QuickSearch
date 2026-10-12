package quicksearch.api;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import quicksearch.UserError;
import quicksearch.history.Command;
import quicksearch.history.FolderCommand;
import quicksearch.history.HideCommand;
import quicksearch.history.History;
import quicksearch.history.RenameCommand;
import quicksearch.index.Indexer;
import quicksearch.json.Json;
import quicksearch.search.Query;
import quicksearch.search.SearchEngine;

/**
 * The engine's interface: one JSON object per line on stdin and stdout.
 *
 * A request is {"id": 7, "method": "search", "params": {...}} and gets back
 * {"id": 7, "result": {...}} or {"id": 7, "error": {"code", "message"}}.
 * The engine also pushes {"event": "index.progress", "data": {...}} lines
 * on its own while it crawls. Requests are handled on a small thread pool, so
 * a slow request never holds up the next keystroke's search.
 */
public final class Server {
    private final Indexer indexer;
    private final SearchEngine search;
    private final History history = new History();
    private final String home;
    private final PrintStream out;
    private final ExecutorService pool = Executors.newFixedThreadPool(4, new java.util.concurrent.ThreadFactory() {
        private final AtomicInteger n = new AtomicInteger();

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "request-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        }
    });

    public Server(Indexer indexer, SearchEngine search, String home, OutputStream stdout) {
        this.indexer = indexer;
        this.search = search;
        this.home = home;
        this.out = new PrintStream(stdout, false, StandardCharsets.UTF_8);
    }

    /** Writes one line. Every thread that talks to the shell goes through here. */
    public void send(Map<String, Object> message) {
        String line = Json.write(message);
        synchronized (out) {
            out.print(line);
            out.print('\n');
            out.flush();
        }
    }

    public void event(String name, Map<String, Object> data) {
        send(Json.obj("event", name, "data", data));
    }

    /** Reads requests until stdin closes. */
    public void serve(java.io.InputStream stdin) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(stdin, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            if (line.isBlank()) continue;
            String request = line;
            pool.submit(() -> handle(request));
        }
    }

    private void handle(String line) {
        Object id = null;
        try {
            Map<String, Object> req = Json.parseObject(line);
            id = req.get("id");
            String method = String.valueOf(req.get("method"));
            @SuppressWarnings("unchecked")
            Map<String, Object> params = req.get("params") instanceof Map<?, ?> m
                    ? (Map<String, Object>) m
                    : Map.of();
            Object result = dispatch(method, params);
            send(Json.obj("id", id, "result", result));
        } catch (UserError e) {
            send(Json.obj("id", id, "error", Json.obj("code", e.code(), "message", e.getMessage())));
        } catch (Exception e) {
            send(Json.obj("id", id, "error", friendly(e)));
        }
    }

    private Object dispatch(String method, Map<String, Object> p) throws Exception {
        return switch (method) {
            case "app.status" -> status();
            case "index.build" -> {
                indexer.build(strings(p.get("roots")));
                yield status();
            }
            case "index.refresh" -> {
                indexer.refresh();
                yield status();
            }
            case "index.cancel" -> {
                indexer.cancel();
                yield status();
            }
            case "search" -> search.search(Query.from(p));
            case "tree.inspect" -> search.inspect(str(p, "text"));
            case "benchmark.run" -> search.benchmark(str(p, "text"),
                    p.get("runs") instanceof Number n ? n.intValue() : 15);
            case "folders.add" -> perform(FolderCommand.add(indexer, str(p, "path")));
            case "folders.remove" -> perform(FolderCommand.remove(indexer, str(p, "path")));
            case "files.rename" -> perform(new RenameCommand(indexer, str(p, "path"), str(p, "name")));
            case "files.hide" -> perform(new HideCommand(indexer, str(p, "path")));
            case "history.list" -> history.toJson();
            case "history.undo" -> step(history.undo(), "undone");
            case "history.redo" -> step(history.redo(), "redone");
            case "settings.update" -> {
                if (p.get("includeHidden") instanceof Boolean b) indexer.setIncludeHidden(b);
                yield status();
            }
            default -> throw new UserError("unknown-method", "The app asked for something this engine doesn't do.");
        };
    }

    private Map<String, Object> perform(Command c) throws Exception {
        history.run(c);
        return Json.obj("done", c.label(), "kind", c.kind(), "history", history.toJson());
    }

    private Map<String, Object> step(Command c, String verb) {
        return Json.obj(verb, c == null ? null : c.label(), "kind", c == null ? null : c.kind(),
                "history", history.toJson());
    }

    private Map<String, Object> status() {
        Map<String, Object> s = indexer.status();
        s.put("home", home);
        s.put("history", history.toJson());
        return s;
    }

    private static String str(Map<String, Object> p, String key) {
        Object v = p.get(key);
        if (v == null) throw new UserError("missing-param", "Something was missing from the request.");
        return String.valueOf(v);
    }

    private static List<String> strings(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> list) for (Object o : list) out.add(String.valueOf(o));
        return out;
    }

    /** Turns an unexpected failure into a message a person can act on. The details go to the log only. */
    private static Map<String, Object> friendly(Exception e) {
        if (e instanceof AccessDeniedException)
            return Json.obj("code", "denied", "message", "QuickSearch isn't allowed to change that. Check the file's permissions in Finder.");
        if (e instanceof NoSuchFileException)
            return Json.obj("code", "missing", "message", "That file isn't there any more. It may have been moved or deleted.");
        if (e instanceof FileSystemException)
            return Json.obj("code", "filesystem", "message", "The disk refused that change.");
        String ref = UUID.randomUUID().toString().substring(0, 8);
        System.err.println("request failed, ref " + ref + ": " + e);
        e.printStackTrace();
        return Json.obj("code", "internal", "message", "Something went wrong on our side.", "ref", ref);
    }

    public void shutdown() {
        pool.shutdown();
    }
}

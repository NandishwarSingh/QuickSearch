package quicksearch.index;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import quicksearch.ds.IntList;
import quicksearch.json.Json;

/**
 * Owns the live index and every job that changes it.
 *
 * Crawls run one at a time on a background job thread. A full refresh builds
 * a brand new index next to the live one and swaps it in when it's done, so
 * search keeps working the whole time. Edits made during a refresh (renames,
 * hides) are written to a journal as small lambdas and replayed onto the new
 * index right before the swap, so nothing done in the meantime is lost.
 */
public final class Indexer {
    public enum State { EMPTY, LOADING, INDEXING, READY }

    /** What hide() took out, so the undo can put back exactly that. */
    public record Hidden(Index index, IntList ids) {}

    private record Job(String kind, String root, AtomicBoolean cancel) {}

    private final Path dataDir;
    private final Settings settings;
    private final BiConsumer<String, Map<String, Object>> events;
    private final ExecutorService jobs = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "index-jobs");
        t.setDaemon(true);
        return t;
    });
    private final ScheduledExecutorService saver = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "index-saver");
        t.setDaemon(true);
        return t;
    });

    private volatile Index live = new Index();
    private volatile State state = State.EMPTY;
    private volatile Job current;
    private volatile Future<?> currentFuture;
    private volatile Crawler.Progress progress;
    private volatile long lastCrawlMs;
    private volatile long lastLoadMs;
    private final List<Consumer<Index>> journal = new ArrayList<>();
    private boolean rebuilding;
    private final AtomicBoolean dirty = new AtomicBoolean();

    public Indexer(Path dataDir, Settings settings, BiConsumer<String, Map<String, Object>> events) {
        this.dataDir = dataDir;
        this.settings = settings;
        this.events = events;
    }

    public Index live() {
        return live;
    }

    public State state() {
        return state;
    }

    public Settings settings() {
        return settings;
    }

    private Path indexFile() {
        return dataDir.resolve("index.bin");
    }

    private Path settingsFile() {
        return dataDir.resolve("settings.json");
    }

    /** Loads the saved index (if any) in the background and starts the autosave timer. */
    public void start() {
        state = State.LOADING;
        jobs.submit(() -> {
            long t0 = System.nanoTime();
            Index saved = IndexStore.load(indexFile());
            lastLoadMs = (System.nanoTime() - t0) / 1_000_000;
            if (saved != null) {
                live = saved;
                state = State.READY;
                events.accept("index.ready", status());
                boolean stale = System.currentTimeMillis() - saved.builtAt() > TimeUnit.HOURS.toMillis(1);
                if (stale) refresh();
            } else if (settings.configured) {
                state = State.EMPTY;
                rebuild();
            } else {
                state = State.EMPTY;
                events.accept("index.ready", status());
            }
        });
        saver.scheduleWithFixedDelay(this::saveIfDirty, 30, 30, TimeUnit.SECONDS);
    }

    /** First-run setup: choose the folders and build the index. */
    public void build(List<String> roots) {
        synchronized (settings) {
            settings.roots.clear();
            for (String r : roots) settings.roots.add(normalize(r));
            settings.configured = true;
        }
        saveSettings();
        rebuild();
    }

    public void refresh() {
        rebuild();
    }

    /** Stops the crawl that is running, if any. */
    public void cancel() {
        Job j = current;
        if (j != null) j.cancel().set(true);
    }

    private void rebuild() {
        AtomicBoolean cancel = new AtomicBoolean();
        Job job = new Job("rebuild", null, cancel);
        currentFuture = jobs.submit(() -> runRebuild(job));
    }

    private void runRebuild(Job job) {
        current = job;
        state = State.INDEXING;
        Index next = new Index();
        // With nothing to show yet, crawl straight into the live index so results appear as they're found.
        boolean progressive = live.liveFiles() == 0;
        if (progressive) live = next;
        synchronized (journal) {
            journal.clear();
            rebuilding = !progressive;
        }
        events.accept("index.started", Json.obj("kind", "rebuild"));
        try {
            List<Integer> seeds = new ArrayList<>();
            List<String> roots;
            synchronized (settings) {
                roots = new ArrayList<>(settings.roots);
            }
            for (String root : roots) {
                Path p = Path.of(root);
                if (!Files.isDirectory(p)) continue;
                seeds.add(next.addRoot(root, modifiedOf(p)));
            }
            Crawler crawler = new Crawler(next, settings, job.cancel(), Crawler.defaultThreads());
            Crawler.Progress last = crawler.crawl(seeds, this::reportProgress);
            lastCrawlMs = last.elapsedMs();
            if (job.cancel().get()) {
                synchronized (journal) {
                    journal.clear();
                    rebuilding = false;
                }
                events.accept("index.cancelled", status());
                return;
            }
            next.markBuilt();
            synchronized (journal) {
                for (Consumer<Index> op : journal) op.accept(next);
                journal.clear();
                rebuilding = false;
                live = next;
            }
            dirty.set(true);
            saveIfDirty();
            state = State.READY;
            events.accept("index.finished", status());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            System.err.println("rebuild failed: " + e);
            e.printStackTrace();
            events.accept("index.failed", Json.obj("message", "Indexing stopped because of an internal error."));
        } finally {
            current = null;
            if (state == State.INDEXING) state = live.liveFiles() > 0 ? State.READY : State.EMPTY;
        }
    }

    private void reportProgress(Crawler.Progress p) {
        progress = p;
        events.accept("index.progress", progressJson(p));
    }

    private static Map<String, Object> progressJson(Crawler.Progress p) {
        if (p == null) return null;
        double secs = Math.max(0.001, p.elapsedMs() / 1000.0);
        return Json.obj("files", p.files(), "folders", p.folders(), "denied", p.denied(),
                "elapsedMs", p.elapsedMs(), "perSecond", Math.round(p.files() / secs), "current", p.current());
    }

    // ---------- folder changes (undoable through the history) ----------

    public void addRoot(String path) {
        String root = normalize(path);
        synchronized (settings) {
            if (!settings.roots.contains(root)) settings.roots.add(root);
        }
        saveSettings();
        AtomicBoolean cancel = new AtomicBoolean();
        Job job = new Job("add", root, cancel);
        currentFuture = jobs.submit(() -> {
            synchronized (settings) {
                if (!settings.roots.contains(root)) return;
            }
            Index idx = live;
            if (idx.rootId(root) != null) return;
            Path p = Path.of(root);
            if (!Files.isDirectory(p)) return;
            current = job;
            state = State.INDEXING;
            events.accept("index.started", Json.obj("kind", "add", "root", root));
            try {
                int id = idx.addRoot(root, modifiedOf(p));
                Crawler.Progress last = new Crawler(idx, settings, cancel, Crawler.defaultThreads())
                        .crawl(List.of(id), this::reportProgress);
                lastCrawlMs = last.elapsedMs();
                dirty.set(true);
                events.accept(cancel.get() ? "index.cancelled" : "index.finished", status());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                current = null;
                state = idx.liveFiles() > 0 ? State.READY : State.EMPTY;
            }
        });
    }

    public void removeRoot(String path) {
        String root = normalize(path);
        synchronized (settings) {
            settings.roots.remove(root);
        }
        saveSettings();
        // A crawl of this folder that's still running has to stop before its files are taken out.
        Job j = current;
        Future<?> f = currentFuture;
        if (j != null && "add".equals(j.kind()) && root.equals(j.root())) {
            j.cancel().set(true);
            try {
                if (f != null) f.get(5, TimeUnit.SECONDS);
            } catch (Exception ignored) {
                // The search side also filters anything under a removed folder.
            }
        }
        mutate(idx -> idx.removeRoot(root));
        dirty.set(true);
    }

    // ---------- file edits (undoable through the history) ----------

    /** Runs an edit on the live index, and remembers it if a refresh is building a new one. */
    private void mutate(Consumer<Index> op) {
        synchronized (journal) {
            op.accept(live);
            if (rebuilding) journal.add(op);
        }
        dirty.set(true);
    }

    public void rename(String oldPath, String newName) {
        mutate(idx -> idx.rename(oldPath, newName));
    }

    public Hidden hide(String path) {
        synchronized (settings) {
            settings.hidden.add(path);
        }
        saveSettings();
        Hidden[] out = new Hidden[1];
        mutate(idx -> {
            IntList ids = idx.hide(path);
            if (out[0] == null) out[0] = new Hidden(idx, ids);
        });
        return out[0];
    }

    public void unhide(String path, Hidden h) {
        synchronized (settings) {
            settings.hidden.remove(path);
        }
        saveSettings();
        mutate(idx -> {
            if (h != null && h.index() == idx) idx.unhide(h.ids());
            else restore(idx, path);
        });
    }

    /** Re-crawls one path into idx, for when the rows hide() took out are gone. */
    private void restore(Index idx, String path) {
        if (idx.read(() -> idx.find(path)) >= 0) return;
        Path p = Path.of(path);
        Path parent = p.getParent();
        if (parent == null) return;
        int parentId = idx.read(() -> idx.find(parent.toString()));
        if (parentId < 0) return;
        try {
            BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            String name = p.getFileName().toString();
            boolean dir = a.isDirectory();
            boolean pkg = dir && FileKind.isPackage(name);
            int id = idx.files.add(parentId, name, dir ? 0 : a.size(), a.lastModifiedTime().toMillis(),
                    FileKind.of(name, dir && !pkg));
            idx.write(() -> idx.insertTokens(id));
            if (dir && !pkg) {
                new Crawler(idx, settings, new AtomicBoolean(), Crawler.defaultThreads()).crawl(List.of(id), x -> {});
            }
        } catch (IOException e) {
            // Gone from disk since it was hidden; nothing to put back.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void setIncludeHidden(boolean include) {
        synchronized (settings) {
            settings.includeHidden = include;
        }
        saveSettings();
    }

    // ---------- saving ----------

    private void saveSettings() {
        try {
            Files.createDirectories(dataDir);
            settings.save(settingsFile());
        } catch (IOException e) {
            System.err.println("could not save settings: " + e);
        }
    }

    public void saveIfDirty() {
        if (!dirty.getAndSet(false)) return;
        if (state == State.INDEXING && rebuilding) {
            dirty.set(true);
            return;
        }
        try {
            Files.createDirectories(dataDir);
            IndexStore.save(live, indexFile());
        } catch (IOException | RuntimeException e) {
            System.err.println("could not save index: " + e);
            dirty.set(true);
        }
    }

    public void shutdown() {
        cancel();
        jobs.shutdown();
        try {
            jobs.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        if (state != State.INDEXING) saveIfDirty();
    }

    // ---------- status ----------

    public Map<String, Object> status() {
        Index idx = live;
        Map<String, Object> stats = idx.read(() -> Json.obj(
                "files", idx.liveFiles(),
                "keys", idx.tree.size(),
                "height", idx.tree.height(),
                "nodes", idx.tree.nodeCount(),
                "minDegree", idx.tree.minDegree(),
                "builtAt", idx.builtAt()));
        List<String> roots;
        boolean configured, includeHidden;
        List<String> hidden;
        synchronized (settings) {
            roots = new ArrayList<>(settings.roots);
            configured = settings.configured;
            includeHidden = settings.includeHidden;
            hidden = new ArrayList<>(settings.hidden);
        }
        return Json.obj(
                "state", state.name().toLowerCase(),
                "configured", configured,
                "roots", roots,
                "hiddenPaths", hidden,
                "includeHidden", includeHidden,
                "stats", stats,
                "progress", state == State.INDEXING ? progressJson(progress) : null,
                "lastCrawlMs", lastCrawlMs,
                "lastLoadMs", lastLoadMs,
                "threads", Crawler.defaultThreads());
    }

    // ---------- helpers ----------

    public static String normalize(String path) {
        String p = Path.of(path).toAbsolutePath().normalize().toString();
        return p.length() > 1 && p.endsWith("/") ? p.substring(0, p.length() - 1) : p;
    }

    private static long modifiedOf(Path p) {
        try {
            return Files.getLastModifiedTime(p).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }
}

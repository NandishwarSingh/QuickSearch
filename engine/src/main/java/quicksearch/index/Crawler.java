package quicksearch.index;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Walks folders with several threads and feeds what it finds into an index.
 *
 * Crawler threads share one FIFO queue of folders still to list, so the walk
 * is breadth first and every thread stays busy until the queue runs dry.
 * They are producers: each new file gets a row in the file table and its id
 * goes onto a second queue. One indexer thread is the consumer: it takes ids
 * off that queue in batches and files them into the B-tree under the write
 * lock. Only one thread ever writes the tree, and searches keep running in
 * between batches, so results show up while the crawl is still going.
 */
public final class Crawler {

    /** A folder waiting to be listed, and its id in the file table. */
    private record Dir(Path path, int id) {}

    public record Progress(long files, long folders, long denied, long elapsedMs, String current) {}

    public interface Listener {
        void progress(Progress p);
    }

    private static final int[] DONE = new int[0];
    private static final int BATCH = 512;

    private final Index index;
    private final Settings settings;
    private final AtomicBoolean cancelled;
    private final int threads;

    private final BlockingQueue<Dir> dirs = new LinkedBlockingQueue<>();
    private final BlockingQueue<int[]> ids = new LinkedBlockingQueue<>(256);
    /** Folders queued or being listed. The walk is over when this reaches zero. */
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicLong files = new AtomicLong();
    private final AtomicLong folders = new AtomicLong();
    private final AtomicLong denied = new AtomicLong();
    private final AtomicReference<String> current = new AtomicReference<>("");

    public Crawler(Index index, Settings settings, AtomicBoolean cancelled, int threads) {
        this.index = index;
        this.settings = settings;
        this.cancelled = cancelled;
        this.threads = Math.max(1, threads);
    }

    public static int defaultThreads() {
        return Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors()));
    }

    /**
     * Crawls each seed folder, which must already have a row in the table.
     * Blocks until the walk finishes or is cancelled.
     */
    public Progress crawl(List<Integer> seedIds, Listener listener) throws InterruptedException {
        long start = System.nanoTime();
        for (int id : seedIds) {
            pending.incrementAndGet();
            dirs.add(new Dir(Path.of(index.files.path(id)), id));
        }

        List<Thread> workers = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> crawlLoop(), "crawler-" + i);
            t.setDaemon(true);
            workers.add(t);
        }
        Thread indexer = new Thread(() -> indexLoop(), "indexer");
        indexer.setDaemon(true);

        // Reports progress a few times a second until the walk is done.
        AtomicBoolean finished = new AtomicBoolean();
        Thread reporter = new Thread(() -> {
            while (!finished.get()) {
                listener.progress(snapshot(start));
                try {
                    Thread.sleep(120);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "crawl-progress");
        reporter.setDaemon(true);

        workers.forEach(Thread::start);
        indexer.start();
        reporter.start();
        for (Thread t : workers) t.join();
        ids.put(DONE);
        indexer.join();
        finished.set(true);
        reporter.interrupt();
        Progress last = snapshot(start);
        listener.progress(last);
        return last;
    }

    private Progress snapshot(long start) {
        return new Progress(files.get(), folders.get(), denied.get(),
                (System.nanoTime() - start) / 1_000_000, current.get());
    }

    private void crawlLoop() {
        int[] batch = new int[BATCH];
        int[] fill = {0};
        try {
            while (!cancelled.get()) {
                Dir d = dirs.poll(20, TimeUnit.MILLISECONDS);
                if (d == null) {
                    if (pending.get() == 0) break;
                    continue;
                }
                try {
                    list(d, batch, fill);
                } finally {
                    pending.decrementAndGet();
                }
            }
            if (fill[0] > 0) ids.put(java.util.Arrays.copyOf(batch, fill[0]));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void list(Dir d, int[] batch, int[] fill) throws InterruptedException {
        // A folder hidden while it sat in the queue is skipped.
        if (index.files.isHidden(d.id())) return;
        current.set(d.path().toString());
        folders.incrementAndGet();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(d.path())) {
            for (Path entry : stream) {
                if (cancelled.get()) return;
                String name = entry.getFileName().toString();
                if (settings.skipsName(name)) continue;
                String full = entry.toString();
                if (settings.skipsPath(full)) continue;
                BasicFileAttributes a;
                try {
                    a = Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                } catch (IOException e) {
                    denied.incrementAndGet();
                    continue;
                }
                if (a.isSymbolicLink() || a.isOther()) continue;
                boolean dir = a.isDirectory();
                boolean pkg = dir && FileKind.isPackage(name);
                FileKind kind = FileKind.of(name, dir && !pkg);
                int id = index.files.add(d.id(), name, dir ? 0 : a.size(), a.lastModifiedTime().toMillis(), kind);
                files.incrementAndGet();
                batch[fill[0]++] = id;
                if (fill[0] == BATCH) {
                    ids.put(java.util.Arrays.copyOf(batch, BATCH));
                    fill[0] = 0;
                }
                if (dir && !pkg) {
                    pending.incrementAndGet();
                    dirs.add(new Dir(entry, id));
                }
            }
        } catch (IOException | SecurityException e) {
            denied.incrementAndGet();
        }
    }

    private void indexLoop() {
        try {
            while (true) {
                int[] batch = ids.take();
                if (batch == DONE) return;
                index.write(() -> {
                    for (int id : batch) index.insertTokens(id);
                });
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

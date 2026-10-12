package quicksearch.search;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import quicksearch.ds.BTree;
import quicksearch.ds.EditDistance;
import quicksearch.ds.IntList;
import quicksearch.ds.LruCache;
import quicksearch.ds.MinHeap;
import quicksearch.index.FileKind;
import quicksearch.index.FileTable;
import quicksearch.index.Index;
import quicksearch.index.Indexer;
import quicksearch.index.Tokenizer;
import quicksearch.json.Json;

/**
 * Answers queries against the live index.
 *
 * Each word typed is looked up as a prefix in the B-tree: start at the word,
 * walk forward while keys still begin with it, and collect their posting
 * lists. Those lists are merged into one with a min-heap, and the lists for
 * different words are intersected with two pointers. Every surviving file is
 * scored and a bounded min-heap keeps only the best K, so sorting thousands
 * of matches is never needed. If the index finds little, a parallel scan
 * looks for the text in the middle of names; if it finds nothing, nearby
 * index keys by edit distance become "did you mean" suggestions.
 */
public final class SearchEngine {
    private static final long DAY = 86_400_000L;

    private record Scored(int id, double score, String name, long modified, long size, boolean viaScan) {}

    private final Indexer indexer;
    private final LruCache<String, Map<String, Object>> cache = new LruCache<>(64);
    private volatile Index cachedFor;
    private final int threads;
    private final ExecutorService scanPool;

    public SearchEngine(Indexer indexer, int threads) {
        this.indexer = indexer;
        this.threads = Math.max(1, threads);
        this.scanPool = Executors.newFixedThreadPool(this.threads, r -> {
            Thread t = new Thread(r, "scan");
            t.setDaemon(true);
            return t;
        });
    }

    public Map<String, Object> search(Query q) {
        long t0 = System.nanoTime();
        Index idx = indexer.live();
        if (idx != cachedFor) {
            cache.clear();
            cachedFor = idx;
        }
        String key = q.cacheKey() + "#" + idx.version();
        Map<String, Object> hit = cache.get(key);
        if (hit != null) {
            Map<String, Object> copy = new LinkedHashMap<>(hit);
            copy.put("cached", true);
            copy.put("totalMs", ms(System.nanoTime() - t0));
            return copy;
        }
        Map<String, Object> result = idx.read(() -> run(idx, q));
        result.put("cached", false);
        result.put("totalMs", ms(System.nanoTime() - t0));
        cache.put(key, result);
        return result;
    }

    private Map<String, Object> run(Index idx, Query q) {
        FileTable files = idx.files;
        List<String> terms = Tokenizer.queryTerms(q.text());
        String phrase = Tokenizer.lower(q.text());
        long now = System.currentTimeMillis();
        boolean anyRemoved = files.removedCount() > 0;
        long since = q.modified() == Query.Modified.ANY ? Long.MIN_VALUE : now - q.modified().days * DAY;

        MinHeap<Scored> top = new MinHeap<>(order(q.sort()));
        int matched = 0;
        int keysVisited = 0;
        int candidates = 0;
        String mode;
        long tIndex = System.nanoTime();
        IntList fromIndex = new IntList(0);

        if (terms.isEmpty()) {
            // Nothing typed: the most recently changed files.
            mode = "recent";
            int n = files.count();
            boolean folders = q.kinds().contains(FileKind.FOLDER);
            for (int id = 0; id < n; id++) {
                if (!folders && files.kind(id) == FileKind.FOLDER) continue;
                if (!accept(files, id, q, since, anyRemoved)) continue;
                matched++;
                top.offerBounded(scored(files, id, recency(files.modified(id), now), false), q.limit());
            }
        } else {
            mode = "index";
            // Longest word first: it usually matches the fewest keys, so the intersection shrinks fastest.
            List<String> ordered = new ArrayList<>(terms);
            ordered.sort(Comparator.comparingInt(String::length).reversed());
            IntList cand = null;
            for (String term : ordered) {
                List<IntList> lists = new ArrayList<>();
                idx.tree.forEachFrom(term, (k, v) -> {
                    if (!k.startsWith(term)) return false;
                    lists.add(v);
                    return true;
                });
                keysVisited += lists.size();
                IntList union = IntList.unionAll(lists);
                cand = cand == null ? union : IntList.intersect(cand, union);
                if (cand.isEmpty()) break;
            }
            fromIndex = cand == null ? new IntList(0) : cand;
            candidates = fromIndex.size();
            for (int i = 0; i < fromIndex.size(); i++) {
                int id = fromIndex.get(i);
                if (!accept(files, id, q, since, anyRemoved)) continue;
                matched++;
                top.offerBounded(scored(files, id, score(files, id, phrase, terms, now), false), q.limit());
            }
        }
        double indexMs = ms(System.nanoTime() - tIndex);

        // Too few hits: look for the words anywhere inside names, "port" finding "report".
        double scanMs = 0;
        int scanFound = 0;
        boolean scanned = false;
        if (!terms.isEmpty() && matched < Math.min(20, q.limit()) && phrase.length() >= 2) {
            scanned = true;
            long tScan = System.nanoTime();
            IntList extra = parallelContains(files, terms);
            for (int i = 0; i < extra.size(); i++) {
                int id = extra.get(i);
                if (fromIndex.contains(id) || !accept(files, id, q, since, anyRemoved)) continue;
                matched++;
                scanFound++;
                top.offerBounded(scored(files, id, score(files, id, phrase, terms, now) - 200, true), q.limit());
            }
            scanMs = ms(System.nanoTime() - tScan);
        }

        List<Map<String, Object>> suggestions = List.of();
        if (matched == 0 && !terms.isEmpty()) suggestions = suggest(idx.tree, terms.get(0));

        Scored[] best = new Scored[top.size()];
        for (int i = best.length - 1; i >= 0; i--) best[i] = top.pop();
        List<Map<String, Object>> hits = new ArrayList<>(best.length);
        for (Scored s : best) hits.add(hitJson(files, s));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("text", q.text());
        out.put("terms", terms);
        out.put("mode", mode);
        out.put("total", matched);
        out.put("hits", hits);
        out.put("suggestions", suggestions);
        out.put("indexMs", indexMs);
        out.put("scanMs", scanMs);
        out.put("scanned", scanned);
        out.put("scanFound", scanFound);
        out.put("keysVisited", keysVisited);
        out.put("candidates", candidates);
        return out;
    }

    private static boolean accept(FileTable f, int id, Query q, long since, boolean anyRemoved) {
        if (anyRemoved && f.isHidden(id)) return false;
        if (!q.kinds().isEmpty() && !q.kinds().contains(f.kind(id))) return false;
        return since == Long.MIN_VALUE || f.modified(id) >= since;
    }

    private static Scored scored(FileTable f, int id, double score, boolean viaScan) {
        return new Scored(id, score, f.displayName(id), f.modified(id), f.size(id), viaScan);
    }

    /** How "better" is decided for each sort. The heap keeps the K greatest. */
    private static Comparator<Scored> order(Query.Sort sort) {
        Comparator<Scored> byId = Comparator.comparingInt(s -> -s.id());
        return switch (sort) {
            case NAME -> Comparator.comparing((Scored s) -> s.name(), String.CASE_INSENSITIVE_ORDER).reversed()
                    .thenComparing(byId);
            case MODIFIED -> Comparator.comparingLong(Scored::modified).thenComparing(byId);
            case SIZE -> Comparator.comparingLong(Scored::size).thenComparing(byId);
            case RELEVANCE -> Comparator.comparingDouble(Scored::score).thenComparingLong(Scored::modified)
                    .thenComparing(byId);
        };
    }

    private static double recency(long modified, long now) {
        return -(now - modified) / (double) DAY;
    }

    /** Higher is better. Whole-name matches beat word matches, shallow and recent files get a nudge. */
    static double score(FileTable f, int id, String phrase, List<String> terms, long now) {
        String name = f.displayName(id);
        String lower = f.parent(id) < 0 ? Tokenizer.lower(name) : f.lowerName(id);
        int dot = lower.lastIndexOf('.');
        String stem = dot > 0 ? lower.substring(0, dot) : lower;
        double s = 0;
        if (lower.equals(phrase) || stem.equals(phrase)) s += 1000;
        else if (lower.startsWith(phrase)) s += 600;
        else if (lower.contains(phrase)) s += 250;
        for (String t : terms) s += lower.startsWith(t) ? 60 : 25;
        FileKind k = f.kind(id);
        if (k == FileKind.APP) s += 80;
        else if (k == FileKind.FOLDER) s += 15;
        s -= f.depth(id) * 4;
        s -= Math.min(name.length(), 80) * 0.6;
        double ageDays = Math.max(0, (now - f.modified(id)) / (double) DAY);
        s += 40 / (1 + ageDays / 7);
        return s;
    }

    private Map<String, Object> hitJson(FileTable f, Scored s) {
        int id = s.id();
        String path = f.path(id);
        int slash = path.lastIndexOf('/');
        String dir = slash > 0 ? path.substring(0, slash) : "/";
        return Json.obj(
                "id", id,
                "name", s.name(),
                "path", path,
                "dir", dir,
                "kind", f.kind(id).id,
                "size", f.size(id),
                "modified", f.modified(id),
                "score", Math.round(s.score() * 10) / 10.0,
                "via", s.viaScan() ? "contains" : "index");
    }

    // ---------- substring scan ----------

    /** Splits the table into one slice per thread and scans the slices at the same time. */
    private IntList parallelContains(FileTable files, List<String> terms) {
        int n = files.count();
        int parts = Math.min(threads, Math.max(1, n / 20_000));
        int chunk = (n + parts - 1) / parts;
        List<Future<IntList>> futures = new ArrayList<>(parts);
        for (int p = 0; p < parts; p++) {
            int lo = p * chunk, hi = Math.min(n, lo + chunk);
            futures.add(scanPool.submit(() -> scanRange(files, lo, hi, terms)));
        }
        IntList out = new IntList();
        try {
            for (Future<IntList> f : futures) {
                IntList part = f.get();
                for (int i = 0; i < part.size(); i++) out.append(part.get(i));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            throw new IllegalStateException(e.getCause());
        }
        return out;
    }

    private static IntList scanRange(FileTable files, int lo, int hi, List<String> terms) {
        IntList out = new IntList();
        for (int id = lo; id < hi; id++) {
            String lower = files.lowerName(id);
            boolean all = true;
            for (String t : terms) {
                // One or two letters appear inside almost every name, so short words still have to start a word.
                boolean hit = t.length() >= 3 ? lower.contains(t) : Tokenizer.hasWordPrefix(files.name(id), lower, t);
                if (!hit) {
                    all = false;
                    break;
                }
            }
            if (all) out.append(id);
        }
        return out;
    }

    // ---------- suggestions ----------

    private record Suggestion(String key, int distance, int files) {}

    /** Index keys within one or two edits of the word, best first. */
    static List<Map<String, Object>> suggest(BTree<String, IntList> tree, String term) {
        if (term.length() < 3) return List.of();
        int max = term.length() <= 5 ? 1 : 2;
        char first = term.charAt(0);
        MinHeap<Suggestion> best = new MinHeap<>(Comparator
                .comparingInt((Suggestion s) -> -s.distance())
                .thenComparingInt(Suggestion::files));
        tree.forEachFrom(String.valueOf(first), (k, v) -> {
            if (k.isEmpty() || k.charAt(0) != first) return false;
            if (Math.abs(k.length() - term.length()) > max || !isWord(k)) return true;
            int d = EditDistance.bounded(term, k, max);
            if (d <= max && d > 0) best.offerBounded(new Suggestion(k, d, v.size()), 3);
            return true;
        });
        Suggestion[] out = new Suggestion[best.size()];
        for (int i = out.length - 1; i >= 0; i--) out[i] = best.pop();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Suggestion s : out) list.add(Json.obj("text", s.key(), "distance", s.distance(), "files", s.files()));
        return list;
    }

    private static boolean isWord(String k) {
        for (int i = 0; i < k.length(); i++) if (!Character.isLetterOrDigit(k.charAt(i))) return false;
        return true;
    }

    // ---------- inspector and benchmark ----------

    /** The path a lookup takes through the tree, for the "how it works" panel. */
    public Map<String, Object> inspect(String text) {
        Index idx = indexer.live();
        List<String> terms = Tokenizer.queryTerms(text);
        String term = terms.isEmpty() ? "" : terms.get(0);
        return idx.read(() -> {
            List<BTree.Step> steps = idx.tree.trace(term);
            List<Map<String, Object>> path = new ArrayList<>();
            int comparisons = 0;
            for (BTree.Step s : steps) {
                comparisons += s.comparisons();
                path.add(Json.obj("keys", s.keys(), "chosen", s.chosen(), "leaf", s.leaf(), "found", s.found(),
                        "comparisons", s.comparisons()));
            }
            int[] prefixKeys = {0};
            if (!term.isEmpty()) {
                idx.tree.forEachFrom(term, (k, v) -> {
                    if (!k.startsWith(term)) return false;
                    prefixKeys[0]++;
                    return true;
                });
            }
            return Json.obj(
                    "term", term,
                    "path", path,
                    "comparisons", comparisons,
                    "prefixKeys", prefixKeys[0],
                    "height", idx.tree.height(),
                    "nodes", idx.tree.nodeCount(),
                    "keys", idx.tree.size(),
                    "minDegree", idx.tree.minDegree(),
                    "files", idx.liveFiles());
        });
    }

    /**
     * Times the same question two ways on the live index: a B-tree prefix
     * lookup, and a scan over every file name checking each word. Reports the
     * median of several runs and both match counts, so the answers can be
     * seen to agree.
     */
    public Map<String, Object> benchmark(String text, int runs) {
        Index idx = indexer.live();
        List<String> terms = Tokenizer.queryTerms(text);
        if (terms.isEmpty()) return Json.obj("term", "", "runs", 0);
        String term = terms.get(0);
        int r = Math.max(3, Math.min(51, runs));
        return idx.read(() -> {
            FileTable files = idx.files;
            int n = files.count();
            int btMatches = 0, linMatches = 0;
            long[] bt = new long[r];
            long[] lin = new long[r];
            for (int round = -2; round < r; round++) {
                long t0 = System.nanoTime();
                List<IntList> lists = new ArrayList<>();
                idx.tree.forEachFrom(term, (k, v) -> {
                    if (!k.startsWith(term)) return false;
                    lists.add(v);
                    return true;
                });
                IntList union = IntList.unionAll(lists);
                long t1 = System.nanoTime();
                int count = 0;
                for (int id = 0; id < n; id++) {
                    if (files.isRemoved(id)) continue;
                    boolean match = files.parent(id) < 0
                            ? Tokenizer.hasWordPrefix(files.displayName(id), term)
                            : Tokenizer.hasWordPrefix(files.name(id), files.lowerName(id), term);
                    if (match) count++;
                }
                long t2 = System.nanoTime();
                if (round >= 0) {
                    bt[round] = t1 - t0;
                    lin[round] = t2 - t1;
                }
                btMatches = union.size();
                linMatches = count;
            }
            double btUs = median(bt) / 1000.0;
            double linUs = median(lin) / 1000.0;
            return Json.obj(
                    "term", term,
                    "runs", r,
                    "files", idx.liveFiles(),
                    "keys", idx.tree.size(),
                    "btreeMicros", Math.round(btUs * 10) / 10.0,
                    "linearMicros", Math.round(linUs * 10) / 10.0,
                    "speedup", btUs > 0 ? Math.round(linUs / btUs * 10) / 10.0 : null,
                    "btreeMatches", btMatches,
                    "linearMatches", linMatches);
        });
    }

    private static double median(long[] xs) {
        long[] s = xs.clone();
        Arrays.sort(s);
        return s.length % 2 == 1 ? s[s.length / 2] : (s[s.length / 2 - 1] + s[s.length / 2]) / 2.0;
    }

    private static double ms(long nanos) {
        return Math.round(nanos / 10_000.0) / 100.0;
    }
}

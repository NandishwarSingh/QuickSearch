package quicksearch;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;
import quicksearch.ds.BTree;
import quicksearch.ds.IntList;
import quicksearch.index.Crawler;
import quicksearch.index.FileKind;
import quicksearch.index.Index;
import quicksearch.index.Settings;
import quicksearch.index.Tokenizer;

/**
 * The measurements quoted in the report. Run it on any folders:
 *
 *   java -cp engine/build/classes:engine/build/test-classes quicksearch.Benchmark /usr /opt
 *
 * 1. Crawl time with 1, 2, 4 and 8 crawler threads.
 * 2. Prefix lookup through the B-tree against scanning every name, on
 *    indexes of growing size built from the crawled names.
 * 3. Height of the B-tree as keys are added, for several minimum degrees.
 *
 * Every time printed is the median of several runs after warm-up.
 */
public final class Benchmark {
    private static final String[] PREFIXES = {"a", "re", "lib", "conf", "test", "readme"};

    public static void main(String[] args) throws Exception {
        List<String> roots = new ArrayList<>();
        for (String a : args) roots.add(Path.of(a).toAbsolutePath().normalize().toString());
        if (roots.isEmpty()) roots.add(System.getProperty("user.home"));
        System.out.println("roots: " + roots + ", cores: " + Runtime.getRuntime().availableProcessors());

        Index full = crawlThreads(roots);
        lookupVsScan(full);
        heights();
    }

    private static Index crawl(List<String> roots, int threads) throws InterruptedException {
        Settings settings = Settings.defaults(System.getProperty("user.home"));
        settings.roots.clear();
        Index index = new Index();
        List<Integer> seeds = new ArrayList<>();
        for (String r : roots) {
            if (Files.isDirectory(Path.of(r))) seeds.add(index.addRoot(r, 0));
        }
        new Crawler(index, settings, new AtomicBoolean(), threads).crawl(seeds, p -> {});
        return index;
    }

    private static Index crawlThreads(List<String> roots) throws InterruptedException {
        System.out.println("\n# crawl time by thread count (warm file system cache, median of 3)");
        System.out.println("threads,files,median_ms");
        crawl(roots, 4);
        Index last = null;
        for (int threads : new int[] {1, 2, 4, 8}) {
            long[] t = new long[3];
            for (int r = 0; r < t.length; r++) {
                long t0 = System.nanoTime();
                last = crawl(roots, threads);
                t[r] = System.nanoTime() - t0;
            }
            System.out.printf(Locale.ROOT, "%d,%d,%.1f%n", threads, last.liveFiles(), median(t) / 1e6);
        }
        return last;
    }

    private static void lookupVsScan(Index full) {
        int total = full.files.count();
        System.out.println("\n# prefix lookup: B-tree vs scanning every name (median of 15, averaged over prefixes "
                + Arrays.toString(PREFIXES) + ")");
        System.out.println("files,keys,height,btree_us,scan_us,speedup,matches_agree");
        for (int n : new int[] {10_000, 25_000, 50_000, 100_000, total}) {
            if (n > total) continue;
            Index idx = new Index();
            int root = idx.addRoot("/bench", 0);
            String[] names = new String[n];
            for (int i = 0; i < n; i++) names[i] = full.files.displayName(i);
            idx.write(() -> {
                for (String name : names) {
                    int id = idx.files.add(root, name, 0, 0, FileKind.OTHER);
                    idx.insertTokens(id);
                }
            });
            double bt = 0, sc = 0;
            boolean agree = true;
            for (String prefix : PREFIXES) {
                long[] a = new long[15], b = new long[15];
                int btCount = 0, scCount = 0;
                for (int r = -3; r < 15; r++) {
                    long t0 = System.nanoTime();
                    List<IntList> lists = new ArrayList<>();
                    idx.tree.forEachFrom(prefix, (k, v) -> {
                        if (!k.startsWith(prefix)) return false;
                        lists.add(v);
                        return true;
                    });
                    btCount = IntList.unionAll(lists).size();
                    long t1 = System.nanoTime();
                    int c = 0;
                    for (int id = 0; id < idx.files.count(); id++) {
                        boolean hit = id == root
                                ? Tokenizer.hasWordPrefix(idx.files.displayName(id), prefix)
                                : Tokenizer.hasWordPrefix(idx.files.name(id), idx.files.lowerName(id), prefix);
                        if (hit) c++;
                    }
                    long t2 = System.nanoTime();
                    if (r >= 0) {
                        a[r] = t1 - t0;
                        b[r] = t2 - t1;
                    }
                    scCount = c;
                }
                agree &= btCount == scCount;
                bt += median(a) / 1e3;
                sc += median(b) / 1e3;
            }
            bt /= PREFIXES.length;
            sc /= PREFIXES.length;
            System.out.printf(Locale.ROOT, "%d,%d,%d,%.1f,%.1f,%.1f,%s%n", n, idx.tree.size(), idx.tree.height(), bt, sc,
                    sc / bt, agree);
        }
    }

    private static void heights() {
        System.out.println("\n# B-tree height as random keys are inserted");
        int[] degrees = {2, 4, 16, 32};
        int[] marks = {1_000, 10_000, 100_000, 1_000_000};
        System.out.println("keys," + String.join(",", Arrays.stream(degrees).mapToObj(d -> "t=" + d).toList()));
        List<BTree<String, Integer>> trees = new ArrayList<>();
        for (int d : degrees) trees.add(new BTree<>(d));
        Random rnd = new Random(42);
        int inserted = 0;
        for (int mark : marks) {
            while (inserted < mark) {
                String key = Long.toString(rnd.nextLong() & Long.MAX_VALUE, 36);
                for (BTree<String, Integer> t : trees) t.put(key, inserted);
                inserted++;
            }
            StringBuilder row = new StringBuilder().append(mark);
            for (BTree<String, Integer> t : trees) row.append(',').append(t.height());
            System.out.println(row);
        }
    }

    private static double median(long[] xs) {
        long[] s = xs.clone();
        Arrays.sort(s);
        return s.length % 2 == 1 ? s[s.length / 2] : (s[s.length / 2 - 1] + s[s.length / 2]) / 2.0;
    }
}

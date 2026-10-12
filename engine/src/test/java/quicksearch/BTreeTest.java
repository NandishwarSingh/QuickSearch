package quicksearch;

import static quicksearch.TestRunner.check;
import static quicksearch.TestRunner.equal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import quicksearch.ds.BTree;

/** The B-tree checked against java.util.TreeMap under random inserts and deletes. */
public final class BTreeTest {

    public static void testEmptyTree() {
        BTree<String, Integer> t = new BTree<>(3);
        equal(null, t.get("a"), "get on empty");
        equal(null, t.remove("a"), "remove on empty");
        equal(1, t.height(), "height of empty tree");
        t.checkInvariants();
    }

    public static void testInsertReplaceAndGet() {
        BTree<String, Integer> t = new BTree<>(2);
        for (int i = 0; i < 100; i++) t.put("k" + i, i);
        equal(100, t.size(), "size");
        equal(42, t.get("k42"), "get");
        equal(42, t.put("k42", 4200), "put returns old value");
        equal(4200, t.get("k42"), "replaced value");
        equal(100, t.size(), "size after replace");
        t.checkInvariants();
    }

    public static void testRandomAgainstTreeMap() {
        for (int degree : new int[] {2, 3, 4, 16, 32}) {
            Random rnd = new Random(degree * 7919L);
            BTree<Integer, Integer> t = new BTree<>(degree);
            TreeMap<Integer, Integer> ref = new TreeMap<>();
            for (int op = 0; op < 20_000; op++) {
                int k = rnd.nextInt(3000);
                if (rnd.nextInt(3) == 0) {
                    equal(ref.remove(k), t.remove(k), "remove " + k + " at t=" + degree);
                } else {
                    equal(ref.put(k, op), t.put(k, op), "put " + k + " at t=" + degree);
                }
                if (op % 1000 == 0) t.checkInvariants();
            }
            t.checkInvariants();
            equal(ref.size(), t.size(), "size at t=" + degree);
            for (Map.Entry<Integer, Integer> e : ref.entrySet()) equal(e.getValue(), t.get(e.getKey()), "value");
        }
    }

    public static void testDeleteEverything() {
        BTree<Integer, Integer> t = new BTree<>(3);
        List<Integer> keys = new ArrayList<>();
        for (int i = 0; i < 5000; i++) keys.add(i);
        java.util.Collections.shuffle(keys, new Random(1));
        for (int k : keys) t.put(k, k);
        java.util.Collections.shuffle(keys, new Random(2));
        for (int k : keys) {
            equal(k, t.remove(k), "remove");
            if (k % 250 == 0) t.checkInvariants();
        }
        equal(0, t.size(), "size after deleting all");
        equal(1, t.height(), "height after deleting all");
        t.checkInvariants();
    }

    public static void testOrderedScanFromKey() {
        BTree<String, Integer> t = new BTree<>(2);
        String[] words = {"report", "repo", "rep", "readme", "rest", "apple", "zebra", "rep2024", "reply"};
        for (int i = 0; i < words.length; i++) t.put(words[i], i);
        List<String> seen = new ArrayList<>();
        t.forEachFrom("rep", (k, v) -> {
            if (!k.startsWith("rep")) return false;
            seen.add(k);
            return true;
        });
        equal(List.of("rep", "rep2024", "reply", "repo", "report"), seen, "prefix scan");

        List<String> all = new ArrayList<>();
        t.forEachFrom(null, (k, v) -> all.add(k));
        List<String> sorted = new ArrayList<>(List.of(words));
        sorted.sort(null);
        equal(sorted, all, "full in-order walk");
    }

    public static void testScanMatchesTreeMapTail() {
        Random rnd = new Random(5);
        BTree<Integer, Integer> t = new BTree<>(4);
        TreeMap<Integer, Integer> ref = new TreeMap<>();
        for (int i = 0; i < 4000; i++) {
            int k = rnd.nextInt(100_000);
            t.put(k, k);
            ref.put(k, k);
        }
        for (int trial = 0; trial < 200; trial++) {
            int from = rnd.nextInt(100_000);
            List<Integer> got = new ArrayList<>();
            t.forEachFrom(from, (k, v) -> got.size() < 25 && got.add(k));
            List<Integer> want = new ArrayList<>(ref.tailMap(from, true).keySet());
            want = want.subList(0, Math.min(25, want.size()));
            equal(want, got, "scan from " + from);
        }
    }

    public static void testTraceEndsAtKeyOrLeaf() {
        BTree<String, Integer> t = new BTree<>(2);
        for (int i = 0; i < 200; i++) t.put(String.format("k%03d", i), i);
        List<BTree.Step> path = t.trace("k117");
        check(path.get(path.size() - 1).found(), "trace finds an existing key");
        check(path.size() <= t.height(), "trace is no longer than the height");
        List<BTree.Step> miss = t.trace("k117x");
        check(miss.get(miss.size() - 1).leaf(), "a miss ends at a leaf");
        equal(t.height(), miss.size(), "a miss visits one node per level");
    }

    public static void testHeightStaysLogarithmic() {
        BTree<Integer, Integer> t = new BTree<>(32);
        for (int i = 0; i < 1_000_000; i++) t.put(i, i);
        check(t.height() <= 4, "a million keys at t=32 fit in 4 levels, got " + t.height());
        t.checkInvariants();
    }
}

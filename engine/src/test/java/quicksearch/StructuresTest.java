package quicksearch;

import static quicksearch.TestRunner.check;
import static quicksearch.TestRunner.equal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import quicksearch.ds.ArrayStack;
import quicksearch.ds.EditDistance;
import quicksearch.ds.IntList;
import quicksearch.ds.LruCache;
import quicksearch.ds.MinHeap;

public final class StructuresTest {

    public static void testStackIsLastInFirstOut() {
        ArrayStack<String> s = new ArrayStack<>(10);
        s.push("a");
        s.push("b");
        s.push("c");
        equal("c", s.peek(), "peek");
        equal("c", s.pop(), "pop");
        equal("b", s.pop(), "pop");
        equal(1, s.size(), "size");
    }

    public static void testFullStackDropsOldest() {
        ArrayStack<Integer> s = new ArrayStack<>(3);
        for (int i = 1; i <= 3; i++) equal(null, s.push(i), "no drop while there is room");
        equal(1, s.push(4), "pushing onto a full stack drops the bottom");
        equal(List.of(4, 3, 2), s.topDown(), "contents top down");
        s.clear();
        check(s.isEmpty(), "clear");
        s.push(9);
        equal(9, s.pop(), "works after clear");
    }

    public static void testHeapPopsInOrder() {
        Random rnd = new Random(3);
        MinHeap<Integer> h = new MinHeap<>(Integer::compare);
        List<Integer> xs = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            int x = rnd.nextInt(100_000);
            xs.add(x);
            h.push(x);
        }
        Collections.sort(xs);
        for (int x : xs) equal(x, h.pop(), "heap order");
        check(h.isEmpty(), "empty at the end");
    }

    public static void testBoundedHeapKeepsTopK() {
        Random rnd = new Random(4);
        MinHeap<Integer> h = new MinHeap<>(Integer::compare);
        List<Integer> xs = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            int x = rnd.nextInt();
            xs.add(x);
            h.offerBounded(x, 10);
        }
        xs.sort(Collections.reverseOrder());
        List<Integer> got = new ArrayList<>();
        while (!h.isEmpty()) got.add(h.pop());
        Collections.reverse(got);
        equal(xs.subList(0, 10), got, "top 10");
    }

    public static void testIntListSortedOps() {
        IntList a = new IntList();
        for (int v : new int[] {5, 1, 9, 3, 7, 3}) a.addSorted(v);
        equal("[1, 3, 5, 7, 9]", java.util.Arrays.toString(a.toArray()), "addSorted keeps order and drops dupes");
        check(a.remove(5), "remove present");
        check(!a.remove(5), "remove absent");
        IntList b = new IntList();
        for (int v : new int[] {2, 3, 4, 7, 10}) b.append(v);
        equal("[3, 7]", java.util.Arrays.toString(IntList.intersect(a, b).toArray()), "intersect");
        equal("[1, 2, 3, 4, 7, 9, 10]", java.util.Arrays.toString(IntList.unionAll(List.of(a, b)).toArray()), "union");
    }

    public static void testUnionOfManyLists() {
        Random rnd = new Random(8);
        List<IntList> lists = new ArrayList<>();
        java.util.TreeSet<Integer> ref = new java.util.TreeSet<>();
        for (int k = 0; k < 50; k++) {
            IntList l = new IntList();
            for (int i = 0; i < 200; i++) {
                int v = rnd.nextInt(20_000);
                l.addSorted(v);
                ref.add(v);
            }
            lists.add(l);
        }
        IntList u = IntList.unionAll(lists);
        equal(ref.size(), u.size(), "union size");
        int i = 0;
        for (int v : ref) equal(v, u.get(i++), "union element");
    }

    public static void testLruEvictsLeastRecentlyUsed() {
        LruCache<String, Integer> c = new LruCache<>(2);
        c.put("a", 1);
        c.put("b", 2);
        equal(1, c.get("a"), "hit");
        c.put("c", 3);
        equal(null, c.get("b"), "b was least recently used and got evicted");
        equal(1, c.get("a"), "a survives");
        equal(3, c.get("c"), "c present");
    }

    public static void testEditDistance() {
        equal(0, EditDistance.bounded("report", "report", 2), "same");
        equal(2, EditDistance.bounded("reprot", "report", 2), "a swap costs two edits");
        equal(1, EditDistance.bounded("repor", "report", 2), "one insert");
        equal(1, EditDistance.bounded("rport", "report", 2), "one delete");
        equal(1, EditDistance.bounded("rebort", "report", 2), "one substitution");
        equal(3, EditDistance.bounded("abc", "xyz", 2), "beyond the limit reports max + 1");
        equal(3, EditDistance.bounded("a", "abcdef", 2), "length gap beyond the limit");
        // Unbounded reference for random pairs.
        Random rnd = new Random(11);
        for (int i = 0; i < 2000; i++) {
            String a = randomWord(rnd), b = randomWord(rnd);
            int want = Math.min(full(a, b), 3);
            equal(want, EditDistance.bounded(a, b, 2), "distance " + a + " / " + b);
        }
    }

    private static String randomWord(Random rnd) {
        int n = 1 + rnd.nextInt(6);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append((char) ('a' + rnd.nextInt(3)));
        return sb.toString();
    }

    private static int full(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++)
            for (int j = 1; j <= b.length(); j++)
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1),
                        d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
        return d[a.length()][b.length()];
    }
}

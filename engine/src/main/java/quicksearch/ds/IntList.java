package quicksearch.ds;

import java.util.Arrays;

/**
 * A growable array of ints kept in ascending order. This is the posting list
 * for one index key: the ids of every file whose name contains that word.
 * Plain ints instead of a List<Integer> keep each entry at 4 bytes.
 */
public final class IntList {
    private int[] a;
    private int n;

    public IntList() {
        this(4);
    }

    public IntList(int capacity) {
        a = new int[Math.max(1, capacity)];
    }

    public int size() {
        return n;
    }

    public boolean isEmpty() {
        return n == 0;
    }

    public int get(int i) {
        if (i >= n) throw new IndexOutOfBoundsException(i);
        return a[i];
    }

    /** Appends without checking order. Use only when values arrive sorted. */
    public void append(int v) {
        if (n == a.length) a = Arrays.copyOf(a, n + (n >> 1) + 1);
        a[n++] = v;
    }

    /**
     * Inserts v in sorted position, ignoring duplicates. Ids almost always
     * arrive in increasing order, so this is usually an append; the search
     * from the end keeps the occasional out-of-order id cheap.
     */
    public void addSorted(int v) {
        if (n == 0 || a[n - 1] < v) {
            append(v);
            return;
        }
        int i = Arrays.binarySearch(a, 0, n, v);
        if (i >= 0) return;
        int at = -(i + 1);
        if (n == a.length) a = Arrays.copyOf(a, n + (n >> 1) + 1);
        System.arraycopy(a, at, a, at + 1, n - at);
        a[at] = v;
        n++;
    }

    public boolean remove(int v) {
        int i = Arrays.binarySearch(a, 0, n, v);
        if (i < 0) return false;
        System.arraycopy(a, i + 1, a, i, n - i - 1);
        n--;
        return true;
    }

    public boolean contains(int v) {
        return Arrays.binarySearch(a, 0, n, v) >= 0;
    }

    public int[] toArray() {
        return Arrays.copyOf(a, n);
    }

    /** Two-pointer intersection of two sorted lists, O(|x| + |y|). */
    public static IntList intersect(IntList x, IntList y) {
        IntList out = new IntList(Math.min(x.n, y.n));
        int i = 0, j = 0;
        while (i < x.n && j < y.n) {
            int p = x.a[i], q = y.a[j];
            if (p < q) i++;
            else if (p > q) j++;
            else {
                out.append(p);
                i++;
                j++;
            }
        }
        return out;
    }

    /**
     * Merges any number of sorted lists into one sorted list without
     * duplicates. A min-heap holds one cursor per list, so the cost is
     * O(total * log k) for k lists instead of re-sorting everything.
     */
    public static IntList unionAll(java.util.List<IntList> lists) {
        if (lists.isEmpty()) return new IntList();
        if (lists.size() == 1) {
            IntList only = lists.get(0);
            IntList copy = new IntList(only.n);
            System.arraycopy(only.a, 0, copy.a, 0, only.n);
            copy.n = only.n;
            return copy;
        }
        int total = 0;
        MinHeap<int[]> heap = new MinHeap<>((p, q) -> Integer.compare(p[0], q[0]));
        for (int k = 0; k < lists.size(); k++) {
            IntList l = lists.get(k);
            total += l.n;
            if (l.n > 0) heap.push(new int[] {l.a[0], k, 0});
        }
        IntList out = new IntList(total);
        while (!heap.isEmpty()) {
            int[] c = heap.pop();
            if (out.n == 0 || out.a[out.n - 1] != c[0]) out.append(c[0]);
            IntList l = lists.get(c[1]);
            int next = c[2] + 1;
            if (next < l.n) {
                c[0] = l.a[next];
                c[2] = next;
                heap.push(c);
            }
        }
        return out;
    }
}

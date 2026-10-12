package quicksearch.ds;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Supplier;

/**
 * A B-tree of minimum degree t, as described in CLRS chapter 18.
 *
 * Every node except the root holds between t-1 and 2t-1 keys, and all leaves
 * sit at the same depth, so a lookup touches at most log_t(n) nodes. Inserts
 * split full nodes on the way down and deletes top up thin nodes on the way
 * down, so neither ever has to walk back up the tree.
 *
 * Not thread safe. The index wraps it in a read-write lock.
 */
public final class BTree<K extends Comparable<K>, V> {

    static final class Node<K, V> {
        int n;
        final Object[] keys;
        final Object[] vals;
        final Node<K, V>[] kids;
        boolean leaf;

        @SuppressWarnings({"unchecked", "rawtypes"})
        Node(int t, boolean leaf) {
            this.keys = new Object[2 * t - 1];
            this.vals = new Object[2 * t - 1];
            this.kids = leaf ? null : (Node<K, V>[]) new Node[2 * t];
            this.leaf = leaf;
        }

        @SuppressWarnings("unchecked")
        K key(int i) {
            return (K) keys[i];
        }

        @SuppressWarnings("unchecked")
        V val(int i) {
            return (V) vals[i];
        }
    }

    /** One node on the path a lookup takes, for the tree inspector. */
    public record Step(List<String> keys, int chosen, boolean leaf, boolean found, int comparisons) {}

    private final int t;
    private Node<K, V> root;
    private int size;

    public BTree(int minDegree) {
        if (minDegree < 2) throw new IllegalArgumentException("minimum degree must be at least 2");
        this.t = minDegree;
        this.root = new Node<>(t, true);
    }

    public int minDegree() {
        return t;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    /** Binary search inside one node: the index of the key, or -(insertion point + 1). */
    private int search(Node<K, V> x, K key) {
        int lo = 0, hi = x.n - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int c = x.key(mid).compareTo(key);
            if (c < 0) lo = mid + 1;
            else if (c > 0) hi = mid - 1;
            else return mid;
        }
        return -(lo + 1);
    }

    public V get(K key) {
        Node<K, V> x = root;
        while (true) {
            int i = search(x, key);
            if (i >= 0) return x.val(i);
            if (x.leaf) return null;
            x = x.kids[-(i + 1)];
        }
    }

    /** Returns the value for key, inserting the supplied one first if the key is new. */
    public V computeIfAbsent(K key, Supplier<V> make) {
        V v = get(key);
        if (v != null) return v;
        v = make.get();
        put(key, v);
        return v;
    }

    /** Inserts or replaces. Returns the previous value, or null. */
    public V put(K key, V value) {
        if (value == null) throw new IllegalArgumentException("null values are not stored");
        Node<K, V> r = root;
        if (r.n == 2 * t - 1) {
            Node<K, V> s = new Node<>(t, false);
            s.kids[0] = r;
            root = s;
            splitChild(s, 0);
        }
        Node<K, V> x = root;
        while (true) {
            int i = search(x, key);
            if (i >= 0) {
                V old = x.val(i);
                x.vals[i] = value;
                return old;
            }
            int at = -(i + 1);
            if (x.leaf) {
                System.arraycopy(x.keys, at, x.keys, at + 1, x.n - at);
                System.arraycopy(x.vals, at, x.vals, at + 1, x.n - at);
                x.keys[at] = key;
                x.vals[at] = value;
                x.n++;
                size++;
                return null;
            }
            if (x.kids[at].n == 2 * t - 1) {
                splitChild(x, at);
                int c = key.compareTo(x.key(at));
                if (c == 0) {
                    V old = x.val(at);
                    x.vals[at] = value;
                    return old;
                }
                if (c > 0) at++;
            }
            x = x.kids[at];
        }
    }

    /** Splits the full child x.kids[i] around its median, which moves up into x. */
    private void splitChild(Node<K, V> x, int i) {
        Node<K, V> y = x.kids[i];
        Node<K, V> z = new Node<>(t, y.leaf);
        z.n = t - 1;
        System.arraycopy(y.keys, t, z.keys, 0, t - 1);
        System.arraycopy(y.vals, t, z.vals, 0, t - 1);
        if (!y.leaf) {
            System.arraycopy(y.kids, t, z.kids, 0, t);
            for (int j = t; j < 2 * t; j++) y.kids[j] = null;
        }
        Object midKey = y.keys[t - 1];
        Object midVal = y.vals[t - 1];
        for (int j = t - 1; j < 2 * t - 1; j++) {
            y.keys[j] = null;
            y.vals[j] = null;
        }
        y.n = t - 1;

        System.arraycopy(x.kids, i + 1, x.kids, i + 2, x.n - i);
        x.kids[i + 1] = z;
        System.arraycopy(x.keys, i, x.keys, i + 1, x.n - i);
        System.arraycopy(x.vals, i, x.vals, i + 1, x.n - i);
        x.keys[i] = midKey;
        x.vals[i] = midVal;
        x.n++;
    }

    /** Removes key and returns its value, or null if it was not there. */
    public V remove(K key) {
        if (size == 0) return null;
        V old = delete(root, key);
        if (root.n == 0 && !root.leaf) root = root.kids[0];
        if (old != null) size--;
        return old;
    }

    private V delete(Node<K, V> x, K key) {
        while (true) {
            int i = search(x, key);
            if (i >= 0) {
                if (x.leaf) {
                    // Case 1: the key is in a leaf, just take it out.
                    V old = x.val(i);
                    removeFromNode(x, i);
                    return old;
                }
                V old = x.val(i);
                Node<K, V> y = x.kids[i];
                Node<K, V> z = x.kids[i + 1];
                if (y.n >= t) {
                    // Case 2a: replace with the predecessor, then delete that from the left subtree.
                    Node<K, V> p = y;
                    while (!p.leaf) p = p.kids[p.n];
                    K pk = p.key(p.n - 1);
                    x.keys[i] = pk;
                    x.vals[i] = p.vals[p.n - 1];
                    delete(y, pk);
                    return old;
                }
                if (z.n >= t) {
                    // Case 2b: replace with the successor, then delete that from the right subtree.
                    Node<K, V> s = z;
                    while (!s.leaf) s = s.kids[0];
                    K sk = s.key(0);
                    x.keys[i] = sk;
                    x.vals[i] = s.vals[0];
                    delete(z, sk);
                    return old;
                }
                // Case 2c: both children are thin, merge them around the key and recurse.
                merge(x, i);
                x = y;
                continue;
            }
            if (x.leaf) return null;
            int at = -(i + 1);
            Node<K, V> child = x.kids[at];
            if (child.n == t - 1) {
                // Case 3: make sure the child we descend into has at least t keys.
                if (at > 0 && x.kids[at - 1].n >= t) {
                    borrowFromLeft(x, at);
                } else if (at < x.n && x.kids[at + 1].n >= t) {
                    borrowFromRight(x, at);
                } else if (at < x.n) {
                    merge(x, at);
                } else {
                    merge(x, at - 1);
                    child = x.kids[at - 1];
                }
            }
            if (x.n == 0 && x == root && !x.leaf) {
                root = x.kids[0];
            }
            x = child;
        }
    }

    private void removeFromNode(Node<K, V> x, int i) {
        System.arraycopy(x.keys, i + 1, x.keys, i, x.n - i - 1);
        System.arraycopy(x.vals, i + 1, x.vals, i, x.n - i - 1);
        x.n--;
        x.keys[x.n] = null;
        x.vals[x.n] = null;
    }

    /** Merges x.kids[i+1] and the separating key into x.kids[i]. */
    private void merge(Node<K, V> x, int i) {
        Node<K, V> y = x.kids[i];
        Node<K, V> z = x.kids[i + 1];
        y.keys[y.n] = x.keys[i];
        y.vals[y.n] = x.vals[i];
        System.arraycopy(z.keys, 0, y.keys, y.n + 1, z.n);
        System.arraycopy(z.vals, 0, y.vals, y.n + 1, z.n);
        if (!y.leaf) System.arraycopy(z.kids, 0, y.kids, y.n + 1, z.n + 1);
        y.n += z.n + 1;

        removeFromNode(x, i);
        System.arraycopy(x.kids, i + 2, x.kids, i + 1, x.n - i);
        x.kids[x.n + 1] = null;
    }

    private void borrowFromLeft(Node<K, V> x, int i) {
        Node<K, V> child = x.kids[i];
        Node<K, V> left = x.kids[i - 1];
        System.arraycopy(child.keys, 0, child.keys, 1, child.n);
        System.arraycopy(child.vals, 0, child.vals, 1, child.n);
        if (!child.leaf) System.arraycopy(child.kids, 0, child.kids, 1, child.n + 1);
        child.keys[0] = x.keys[i - 1];
        child.vals[0] = x.vals[i - 1];
        if (!child.leaf) {
            child.kids[0] = left.kids[left.n];
            left.kids[left.n] = null;
        }
        x.keys[i - 1] = left.keys[left.n - 1];
        x.vals[i - 1] = left.vals[left.n - 1];
        left.keys[left.n - 1] = null;
        left.vals[left.n - 1] = null;
        left.n--;
        child.n++;
    }

    private void borrowFromRight(Node<K, V> x, int i) {
        Node<K, V> child = x.kids[i];
        Node<K, V> right = x.kids[i + 1];
        child.keys[child.n] = x.keys[i];
        child.vals[child.n] = x.vals[i];
        if (!child.leaf) child.kids[child.n + 1] = right.kids[0];
        child.n++;
        x.keys[i] = right.keys[0];
        x.vals[i] = right.vals[0];
        System.arraycopy(right.keys, 1, right.keys, 0, right.n - 1);
        System.arraycopy(right.vals, 1, right.vals, 0, right.n - 1);
        if (!right.leaf) {
            System.arraycopy(right.kids, 1, right.kids, 0, right.n);
            right.kids[right.n] = null;
        }
        right.n--;
        right.keys[right.n] = null;
        right.vals[right.n] = null;
    }

    /**
     * Visits keys in sorted order starting at the first key >= from (or the
     * smallest key if from is null). Stops as soon as the visitor returns false.
     * A prefix scan is "start at the prefix, stop at the first key that doesn't
     * start with it", which costs O(log n + matches).
     */
    public void forEachFrom(K from, BiPredicate<K, V> visitor) {
        if (size > 0) walk(root, from, visitor);
    }

    private boolean walk(Node<K, V> x, K from, BiPredicate<K, V> visitor) {
        int start = 0;
        if (from != null) {
            int i = search(x, from);
            start = i >= 0 ? i : -(i + 1);
        }
        for (int j = start; j < x.n; j++) {
            if (!x.leaf && !walk(x.kids[j], j == start ? from : null, visitor)) return false;
            if (!visitor.test(x.key(j), x.val(j))) return false;
        }
        if (!x.leaf) return walk(x.kids[x.n], start == x.n ? from : null, visitor);
        return true;
    }

    /** The nodes a lookup for key passes through, root first. */
    public List<Step> trace(K key) {
        List<Step> steps = new ArrayList<>();
        Node<K, V> x = root;
        while (x != null) {
            int comparisons = 0;
            int lo = 0, hi = x.n - 1, found = -1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                comparisons++;
                int c = x.key(mid).compareTo(key);
                if (c < 0) lo = mid + 1;
                else if (c > 0) hi = mid - 1;
                else {
                    found = mid;
                    break;
                }
            }
            List<String> keys = new ArrayList<>(x.n);
            for (int j = 0; j < x.n; j++) keys.add(String.valueOf(x.keys[j]));
            int chosen = found >= 0 ? found : lo;
            steps.add(new Step(keys, chosen, x.leaf, found >= 0, comparisons));
            if (found >= 0 || x.leaf) break;
            x = x.kids[lo];
        }
        return steps;
    }

    public int height() {
        int h = 1;
        Node<K, V> x = root;
        while (!x.leaf) {
            x = x.kids[0];
            h++;
        }
        return h;
    }

    public int nodeCount() {
        return countNodes(root);
    }

    private int countNodes(Node<K, V> x) {
        int c = 1;
        if (!x.leaf) for (int j = 0; j <= x.n; j++) c += countNodes(x.kids[j]);
        return c;
    }

    /**
     * Checks every B-tree property and throws if one fails. Used by the tests
     * after each batch of random operations.
     */
    public void checkInvariants() {
        int[] leafDepth = {-1};
        int counted = check(root, null, null, 1, leafDepth, true);
        if (counted != size) throw new IllegalStateException("size " + size + " but counted " + counted);
    }

    private int check(Node<K, V> x, K lo, K hi, int depth, int[] leafDepth, boolean isRoot) {
        if (!isRoot && (x.n < t - 1 || x.n > 2 * t - 1))
            throw new IllegalStateException("node has " + x.n + " keys, allowed " + (t - 1) + ".." + (2 * t - 1));
        for (int j = 0; j < x.n; j++) {
            K k = x.key(j);
            if (j > 0 && x.key(j - 1).compareTo(k) >= 0) throw new IllegalStateException("keys out of order");
            if (lo != null && k.compareTo(lo) <= 0) throw new IllegalStateException("key below its range");
            if (hi != null && k.compareTo(hi) >= 0) throw new IllegalStateException("key above its range");
        }
        if (x.leaf) {
            if (leafDepth[0] == -1) leafDepth[0] = depth;
            else if (leafDepth[0] != depth) throw new IllegalStateException("leaves at different depths");
            return x.n;
        }
        int total = x.n;
        for (int j = 0; j <= x.n; j++) {
            K a = j == 0 ? lo : x.key(j - 1);
            K b = j == x.n ? hi : x.key(j);
            total += check(x.kids[j], a, b, depth + 1, leafDepth, false);
        }
        return total;
    }
}

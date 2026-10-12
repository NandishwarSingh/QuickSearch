package quicksearch.ds;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Array-backed binary min-heap. Children of slot i live at 2i+1 and 2i+2, so
 * push and pop are O(log n) with no pointers at all.
 *
 * Used twice: as the k-way merge queue for posting lists, and (with a bound)
 * to keep only the best K search hits out of thousands of candidates.
 */
public final class MinHeap<T> {
    private Object[] heap = new Object[16];
    private int n;
    private final Comparator<? super T> cmp;

    public MinHeap(Comparator<? super T> cmp) {
        this.cmp = cmp;
    }

    public int size() {
        return n;
    }

    public boolean isEmpty() {
        return n == 0;
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        return n == 0 ? null : (T) heap[0];
    }

    public void push(T x) {
        if (n == heap.length) heap = Arrays.copyOf(heap, n * 2);
        heap[n] = x;
        siftUp(n++);
    }

    @SuppressWarnings("unchecked")
    public T pop() {
        if (n == 0) return null;
        T top = (T) heap[0];
        heap[0] = heap[--n];
        heap[n] = null;
        if (n > 0) siftDown(0);
        return top;
    }

    /**
     * Keeps the k largest items seen so far: the heap's root is the smallest
     * of them, so a new item only gets in if it beats the root.
     */
    public void offerBounded(T x, int k) {
        if (n < k) {
            push(x);
        } else if (k > 0 && compare(x, heap[0]) > 0) {
            heap[0] = x;
            siftDown(0);
        }
    }

    @SuppressWarnings("unchecked")
    private int compare(Object a, Object b) {
        return cmp.compare((T) a, (T) b);
    }

    private void siftUp(int i) {
        Object x = heap[i];
        while (i > 0) {
            int parent = (i - 1) >>> 1;
            if (compare(x, heap[parent]) >= 0) break;
            heap[i] = heap[parent];
            i = parent;
        }
        heap[i] = x;
    }

    private void siftDown(int i) {
        Object x = heap[i];
        int half = n >>> 1;
        while (i < half) {
            int child = 2 * i + 1;
            int right = child + 1;
            if (right < n && compare(heap[right], heap[child]) < 0) child = right;
            if (compare(x, heap[child]) <= 0) break;
            heap[i] = heap[child];
            i = child;
        }
        heap[i] = x;
    }
}

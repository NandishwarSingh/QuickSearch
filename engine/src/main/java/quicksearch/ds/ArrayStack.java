package quicksearch.ds;

import java.util.ArrayList;
import java.util.List;

/**
 * A LIFO stack with a fixed capacity, stored in a circular array. Pushing onto
 * a full stack drops the oldest item at the bottom, which is what an undo
 * history wants: the last N actions stay undoable and memory stays bounded.
 */
public final class ArrayStack<T> {
    private final Object[] items;
    private int bottom;
    private int size;

    public ArrayStack(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be positive");
        items = new Object[capacity];
    }

    public int size() {
        return size;
    }

    public int capacity() {
        return items.length;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    /** Pushes x. Returns the item that fell off the bottom, or null. */
    @SuppressWarnings("unchecked")
    public T push(T x) {
        T dropped = null;
        if (size == items.length) {
            dropped = (T) items[bottom];
            items[bottom] = null;
            bottom = (bottom + 1) % items.length;
            size--;
        }
        items[(bottom + size) % items.length] = x;
        size++;
        return dropped;
    }

    @SuppressWarnings("unchecked")
    public T pop() {
        if (size == 0) throw new IllegalStateException("stack is empty");
        int top = (bottom + size - 1) % items.length;
        T x = (T) items[top];
        items[top] = null;
        size--;
        return x;
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        if (size == 0) return null;
        return (T) items[(bottom + size - 1) % items.length];
    }

    public void clear() {
        for (int i = 0; i < size; i++) items[(bottom + i) % items.length] = null;
        bottom = 0;
        size = 0;
    }

    /** Items from the top of the stack down. */
    @SuppressWarnings("unchecked")
    public List<T> topDown() {
        List<T> out = new ArrayList<>(size);
        for (int i = size - 1; i >= 0; i--) out.add((T) items[(bottom + i) % items.length]);
        return out;
    }
}

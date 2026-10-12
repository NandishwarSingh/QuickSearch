package quicksearch.ds;

import java.util.HashMap;
import java.util.Map;

/**
 * Least-recently-used cache: a hash map for O(1) lookup plus a doubly linked
 * list in use order. A hit moves the entry to the front; when the cache is
 * full the entry at the back is evicted. Typing "rep", backspace, "rep" again
 * is answered from here.
 */
public final class LruCache<K, V> {
    private static final class Entry<K, V> {
        final K key;
        V value;
        Entry<K, V> prev, next;

        Entry(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private final int capacity;
    private final Map<K, Entry<K, V>> map = new HashMap<>();
    private final Entry<K, V> head = new Entry<>(null, null);
    private final Entry<K, V> tail = new Entry<>(null, null);
    private long hits, misses;

    public LruCache(int capacity) {
        this.capacity = capacity;
        head.next = tail;
        tail.prev = head;
    }

    public synchronized V get(K key) {
        Entry<K, V> e = map.get(key);
        if (e == null) {
            misses++;
            return null;
        }
        hits++;
        unlink(e);
        linkFront(e);
        return e.value;
    }

    public synchronized void put(K key, V value) {
        Entry<K, V> e = map.get(key);
        if (e != null) {
            e.value = value;
            unlink(e);
            linkFront(e);
            return;
        }
        e = new Entry<>(key, value);
        map.put(key, e);
        linkFront(e);
        if (map.size() > capacity) {
            Entry<K, V> last = tail.prev;
            unlink(last);
            map.remove(last.key);
        }
    }

    public synchronized void clear() {
        map.clear();
        head.next = tail;
        tail.prev = head;
    }

    public synchronized int size() {
        return map.size();
    }

    public synchronized long hits() {
        return hits;
    }

    public synchronized long misses() {
        return misses;
    }

    private void unlink(Entry<K, V> e) {
        e.prev.next = e.next;
        e.next.prev = e.prev;
    }

    private void linkFront(Entry<K, V> e) {
        e.next = head.next;
        e.prev = head;
        head.next.prev = e;
        head.next = e;
    }
}

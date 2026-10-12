package quicksearch.index;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;
import quicksearch.ds.BTree;
import quicksearch.ds.IntList;

/**
 * One complete index: the file table plus a B-tree from every word in every
 * file name to the sorted ids of the files that contain it.
 *
 * Searches take the read lock, so any number run at once. Inserting and
 * removing words takes the write lock. The version number goes up on every
 * change, which is how cached search results know they're stale.
 */
public final class Index {
    /** 32 gives nodes of up to 63 keys: a few cache lines of key references, height 3 or 4 for a million keys. */
    public static final int MIN_DEGREE = 32;

    public final FileTable files = new FileTable();
    public final BTree<String, IntList> tree;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final AtomicLong version = new AtomicLong();
    private final Map<String, Integer> roots = new ConcurrentHashMap<>();
    private volatile long builtAt;

    public Index() {
        this(MIN_DEGREE);
    }

    public Index(int minDegree) {
        tree = new BTree<>(minDegree);
    }

    public long version() {
        return version.get();
    }

    public long builtAt() {
        return builtAt;
    }

    public void markBuilt() {
        builtAt = System.currentTimeMillis();
    }

    public void markBuilt(long when) {
        builtAt = when;
    }

    public <T> T read(Supplier<T> body) {
        lock.readLock().lock();
        try {
            return body.get();
        } finally {
            lock.readLock().unlock();
        }
    }

    public <T> T write(Supplier<T> body) {
        lock.writeLock().lock();
        try {
            T out = body.get();
            version.incrementAndGet();
            return out;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public void write(Runnable body) {
        write(() -> {
            body.run();
            return null;
        });
    }

    /** The words a file is filed under. A root is filed under its folder name, not its whole path. */
    private Iterable<String> tokensOf(int id) {
        return Tokenizer.tokens(files.displayName(id));
    }

    /** Caller holds the write lock. */
    public void insertTokens(int id) {
        for (String tok : tokensOf(id)) tree.computeIfAbsent(tok, IntList::new).addSorted(id);
    }

    /** Caller holds the write lock. Keys left with no files are deleted from the tree. */
    public void removeTokens(int id) {
        for (String tok : tokensOf(id)) {
            IntList ids = tree.get(tok);
            if (ids == null) continue;
            ids.remove(id);
            if (ids.isEmpty()) tree.remove(tok);
        }
    }

    public int addRoot(String path, long modified) {
        int id = files.add(-1, path, 0, modified, FileKind.FOLDER);
        write(() -> insertTokens(id));
        roots.put(path, id);
        return id;
    }

    public Integer rootId(String path) {
        return roots.get(path);
    }

    public List<String> rootPaths() {
        return new ArrayList<>(roots.keySet());
    }

    /**
     * The id of the file at path, or -1. Uses the index itself: look up the
     * file's whole name as a key, then check the few candidates' full paths.
     * Caller holds a lock.
     */
    public int find(String path) {
        Integer root = roots.get(path);
        if (root != null) return files.isRemoved(root) ? -1 : root;
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        IntList ids = tree.get(Tokenizer.fullKey(name));
        if (ids == null) return -1;
        for (int i = 0; i < ids.size(); i++) {
            int id = ids.get(i);
            if (files.name(id).equals(name) && files.path(id).equals(path) && !files.isRemoved(id)) return id;
        }
        return -1;
    }

    /** Every live id at or below id, in id order. Caller holds a lock. */
    public IntList subtree(int id) {
        IntList out = new IntList();
        int n = files.count();
        for (int i = id; i < n; i++) {
            if (!files.isRemoved(i) && files.isWithin(i, id)) out.append(i);
        }
        return out;
    }

    /** Takes a file or folder (and everything inside) out of the index. Returns the ids taken out. */
    public IntList hide(String path) {
        return write(() -> {
            int id = find(path);
            if (id < 0) return new IntList();
            IntList ids = subtree(id);
            for (int i = 0; i < ids.size(); i++) {
                int x = ids.get(i);
                files.setRemoved(x, true);
                removeTokens(x);
            }
            return ids;
        });
    }

    /** Puts back ids that hide() took out. */
    public void unhide(IntList ids) {
        write(() -> {
            for (int i = 0; i < ids.size(); i++) {
                int x = ids.get(i);
                if (!files.isRemoved(x)) continue;
                files.setRemoved(x, false);
                insertTokens(x);
            }
        });
    }

    /** Re-files a renamed file under its new words. Returns false if the path isn't indexed. */
    public boolean rename(String oldPath, String newName) {
        return write(() -> {
            int id = find(oldPath);
            if (id < 0) return false;
            removeTokens(id);
            files.rename(id, newName);
            insertTokens(id);
            return true;
        });
    }

    public void removeRoot(String path) {
        Integer id = roots.get(path);
        if (id == null) return;
        write(() -> {
            IntList ids = subtree(id);
            for (int i = 0; i < ids.size(); i++) {
                files.setRemoved(ids.get(i), true);
                removeTokens(ids.get(i));
            }
        });
        roots.remove(path);
    }

    public int liveFiles() {
        return files.count() - files.removedCount();
    }
}

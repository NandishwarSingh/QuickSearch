package quicksearch.index;

import java.util.Arrays;
import java.util.BitSet;

/**
 * Every file the crawler has seen, stored as parallel arrays indexed by id.
 *
 * A file keeps only its own name and its parent's id, not its full path, so a
 * folder's path is stored once no matter how many files are inside it. The
 * full path is rebuilt on demand by following parent links up to the root,
 * and renaming a folder renames everything under it for free.
 *
 * Crawler threads append concurrently through add(). Readers only look at ids
 * below count(), which is published after the row is written.
 */
public final class FileTable {
    private int[] parent = new int[1024];
    private String[] name = new String[1024];
    /** Lower-case copy of each name. Usually the same String object, since most names have no capitals. */
    private String[] lower = new String[1024];
    private long[] size = new long[1024];
    private long[] modified = new long[1024];
    private byte[] kind = new byte[1024];
    private final BitSet removed = new BitSet();
    private volatile int count;

    public synchronized int add(int parentId, String fileName, long bytes, long modifiedMillis, FileKind k) {
        int id = count;
        if (id == parent.length) {
            int cap = id + (id >> 1);
            parent = Arrays.copyOf(parent, cap);
            name = Arrays.copyOf(name, cap);
            lower = Arrays.copyOf(lower, cap);
            size = Arrays.copyOf(size, cap);
            modified = Arrays.copyOf(modified, cap);
            kind = Arrays.copyOf(kind, cap);
        }
        parent[id] = parentId;
        name[id] = fileName;
        lower[id] = Tokenizer.lower(fileName);
        size[id] = bytes;
        modified[id] = modifiedMillis;
        kind[id] = (byte) k.ordinal();
        count = id + 1;
        return id;
    }

    public int count() {
        return count;
    }

    public int parent(int id) {
        return parent[id];
    }

    public String name(int id) {
        return name[id];
    }

    public String lowerName(int id) {
        return lower[id];
    }

    /** The last path component; for a root that's the folder's own name. */
    public String displayName(int id) {
        String n = name[id];
        if (parent[id] >= 0) return n;
        int slash = n.lastIndexOf('/', n.length() - 2);
        String last = slash >= 0 ? n.substring(slash + 1) : n;
        return last.endsWith("/") && last.length() > 1 ? last.substring(0, last.length() - 1) : last;
    }

    public long size(int id) {
        return size[id];
    }

    public long modified(int id) {
        return modified[id];
    }

    public FileKind kind(int id) {
        return FileKind.values()[kind[id]];
    }

    public boolean isRemoved(int id) {
        synchronized (removed) {
            return removed.get(id);
        }
    }

    public void setRemoved(int id, boolean value) {
        synchronized (removed) {
            removed.set(id, value);
        }
    }

    public int removedCount() {
        synchronized (removed) {
            return removed.cardinality();
        }
    }

    public synchronized void rename(int id, String newName) {
        name[id] = newName;
        lower[id] = Tokenizer.lower(newName);
    }

    public synchronized void touch(int id, long bytes, long modifiedMillis) {
        size[id] = bytes;
        modified[id] = modifiedMillis;
    }

    /** Absolute path, rebuilt by walking up the parent links. */
    public String path(int id) {
        int depth = 0;
        for (int p = id; p >= 0; p = parent[p]) depth++;
        String[] parts = new String[depth];
        for (int p = id, i = depth - 1; p >= 0; p = parent[p], i--) parts[i] = name[p];
        StringBuilder sb = new StringBuilder(parts[0]);
        for (int i = 1; i < depth; i++) {
            if (sb.charAt(sb.length() - 1) != '/') sb.append('/');
            sb.append(parts[i]);
        }
        return sb.toString();
    }

    public int depth(int id) {
        int d = 0;
        for (int p = parent[id]; p >= 0; p = parent[p]) d++;
        return d;
    }

    /** True if id is ancestor itself or anywhere below it. */
    public boolean isWithin(int id, int ancestor) {
        for (int p = id; p >= 0; p = parent[p]) if (p == ancestor) return true;
        return false;
    }

    /** True if the file or any folder above it has been removed from the index. */
    public boolean isHidden(int id) {
        synchronized (removed) {
            for (int p = id; p >= 0; p = parent[p]) if (removed.get(p)) return true;
        }
        return false;
    }
}

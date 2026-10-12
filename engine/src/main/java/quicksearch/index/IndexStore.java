package quicksearch.index;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Saves the file table to disk and loads it back, so the app opens with its
 * index ready instead of crawling again. Only the table is stored; the B-tree
 * is rebuilt from the names on load, which is quick and keeps the format
 * independent of the tree's node layout.
 */
public final class IndexStore {
    private static final int MAGIC = 0x51534958; // "QSIX"
    private static final int VERSION = 2;

    private IndexStore() {}

    public static void save(Index index, Path file) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        index.read(() -> {
            try (DataOutputStream out = new DataOutputStream(
                    new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(tmp), 1 << 16)))) {
                FileTable f = index.files;
                int n = f.count();
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                out.writeLong(index.builtAt());
                out.writeInt(n);
                for (int id = 0; id < n; id++) {
                    out.writeInt(f.parent(id));
                    out.writeUTF(f.name(id));
                    out.writeLong(f.size(id));
                    out.writeLong(f.modified(id));
                    out.writeByte(f.kind(id).ordinal());
                    out.writeBoolean(f.isRemoved(id));
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return null;
        });
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Loads a saved index, or returns null if there is none or it can't be read. */
    public static Index load(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file), 1 << 16)))) {
            if (in.readInt() != MAGIC || in.readInt() != VERSION) return null;
            long builtAt = in.readLong();
            int n = in.readInt();
            Index index = new Index();
            FileKind[] kinds = FileKind.values();
            for (int id = 0; id < n; id++) {
                int parent = in.readInt();
                String name = in.readUTF();
                long size = in.readLong();
                long modified = in.readLong();
                FileKind kind = kinds[in.readByte()];
                boolean removed = in.readBoolean();
                if (parent < 0 && !removed) {
                    index.addRoot(name, modified);
                } else {
                    index.files.add(parent, name, size, modified, kind);
                }
                if (removed) index.files.setRemoved(id, true);
            }
            index.write(() -> {
                for (int id = 0; id < n; id++) {
                    if (!index.files.isRemoved(id) && index.files.parent(id) >= 0) index.insertTokens(id);
                }
            });
            index.markBuilt(builtAt);
            return index;
        } catch (IOException | RuntimeException e) {
            System.err.println("saved index unreadable, will rebuild: " + e);
            return null;
        }
    }
}

package quicksearch.history;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import quicksearch.UserError;
import quicksearch.index.Indexer;

/** Adds a folder to the index or removes one. Each is the other's undo. */
public final class FolderCommand implements Command {
    private final Indexer indexer;
    private final String path;
    private final boolean add;

    private FolderCommand(Indexer indexer, String path, boolean add) {
        this.indexer = indexer;
        this.path = path;
        this.add = add;
    }

    public static FolderCommand add(Indexer indexer, String rawPath) {
        String path = Indexer.normalize(rawPath);
        if (!Files.isDirectory(Path.of(path))) throw new UserError("not-folder", "That isn't a folder QuickSearch can open.");
        List<String> roots;
        synchronized (indexer.settings()) {
            roots = List.copyOf(indexer.settings().roots);
        }
        for (String r : roots) {
            if (r.equals(path)) throw new UserError("duplicate", "That folder is already indexed.");
            if (path.startsWith(r.endsWith("/") ? r : r + "/"))
                throw new UserError("covered", "That folder is already covered by " + r + ".");
            if (r.startsWith(path.endsWith("/") ? path : path + "/"))
                throw new UserError("contains-root", "It contains " + r + ", which is indexed on its own. Remove that one first.");
        }
        return new FolderCommand(indexer, path, true);
    }

    public static FolderCommand remove(Indexer indexer, String rawPath) {
        String path = Indexer.normalize(rawPath);
        boolean known;
        synchronized (indexer.settings()) {
            known = indexer.settings().roots.contains(path);
        }
        if (!known) throw new UserError("not-root", "That folder isn't in the index.");
        return new FolderCommand(indexer, path, false);
    }

    @Override
    public String kind() {
        return add ? "add-folder" : "remove-folder";
    }

    @Override
    public String label() {
        return (add ? "Added " : "Removed ") + path;
    }

    @Override
    public void apply() {
        if (add) indexer.addRoot(path);
        else indexer.removeRoot(path);
    }

    @Override
    public void revert() {
        if (add) indexer.removeRoot(path);
        else indexer.addRoot(path);
    }
}

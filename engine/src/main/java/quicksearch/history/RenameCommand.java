package quicksearch.history;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import quicksearch.UserError;
import quicksearch.index.Indexer;

/** Renames a file on disk and re-files it in the index. Undo renames it back. */
public final class RenameCommand implements Command {
    private final Indexer indexer;
    private final Path from;
    private final Path to;

    public RenameCommand(Indexer indexer, String path, String newName) {
        String name = newName == null ? "" : newName.strip();
        if (name.isEmpty()) throw new UserError("invalid-name", "Type a name first.");
        if (name.equals(".") || name.equals("..") || name.contains("/") || name.indexOf('\0') >= 0)
            throw new UserError("invalid-name", "Names can't contain a slash or be “.” or “..”.");
        if (name.getBytes(StandardCharsets.UTF_8).length > 255)
            throw new UserError("invalid-name", "That name is too long.");
        this.indexer = indexer;
        this.from = Path.of(path);
        this.to = from.resolveSibling(name);
        if (indexer.live().rootId(from.toString()) != null)
            throw new UserError("is-root", "That's one of your indexed folders. Remove it from the index before renaming it.");
        if (from.equals(to)) throw new UserError("same-name", "That's already its name.");
    }

    @Override
    public String kind() {
        return "rename";
    }

    @Override
    public String label() {
        return "Renamed " + from.getFileName() + " to " + to.getFileName();
    }

    @Override
    public void apply() throws IOException {
        move(from, to);
    }

    @Override
    public void revert() throws IOException {
        move(to, from);
    }

    private void move(Path a, Path b) throws IOException {
        if (!Files.exists(a, LinkOption.NOFOLLOW_LINKS))
            throw new UserError("missing", "“" + a.getFileName() + "” isn't there any more. It may have been moved or deleted.");
        // On a case-insensitive disk, "notes" and "Notes" are the same file, and that rename is allowed.
        if (Files.exists(b, LinkOption.NOFOLLOW_LINKS) && !Files.isSameFile(a, b))
            throw new UserError("exists", "There's already something called “" + b.getFileName() + "” in that folder.");
        Files.move(a, b);
        indexer.rename(a.toString(), b.getFileName().toString());
    }
}

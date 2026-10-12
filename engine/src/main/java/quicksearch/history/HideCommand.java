package quicksearch.history;

import java.nio.file.Path;
import quicksearch.UserError;
import quicksearch.index.Indexer;

/** Takes a file or folder out of the index and out of future crawls. Nothing on disk changes. */
public final class HideCommand implements Command {
    private final Indexer indexer;
    private final String path;
    private Indexer.Hidden hidden;

    public HideCommand(Indexer indexer, String path) {
        if (indexer.live().rootId(path) != null)
            throw new UserError("is-root", "That's one of your indexed folders. Use Remove folder instead.");
        this.indexer = indexer;
        this.path = path;
    }

    @Override
    public String kind() {
        return "hide";
    }

    @Override
    public String label() {
        return "Hid " + Path.of(path).getFileName() + " from results";
    }

    @Override
    public void apply() {
        Indexer.Hidden h = indexer.hide(path);
        if (h == null || h.ids().isEmpty()) {
            indexer.unhide(path, h);
            throw new UserError("missing", "That item isn't in the index any more.");
        }
        hidden = h;
    }

    @Override
    public void revert() {
        indexer.unhide(path, hidden);
    }
}

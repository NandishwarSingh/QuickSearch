package quicksearch.history;

/**
 * An action that can be done and undone. apply() and revert() must be exact
 * opposites, so the history can move back and forth through them any number
 * of times.
 */
public interface Command {
    /** Short past-tense description shown in the history panel, e.g. "Renamed a.txt to b.txt". */
    String label();

    /** A short machine-friendly kind: rename, hide, add-folder, remove-folder. */
    String kind();

    void apply() throws Exception;

    void revert() throws Exception;
}

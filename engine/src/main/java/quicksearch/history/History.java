package quicksearch.history;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import quicksearch.ds.ArrayStack;
import quicksearch.json.Json;

/**
 * Undo and redo with two stacks.
 *
 * Doing something pushes it on the undo stack and empties the redo stack
 * (a new action makes the old "future" meaningless). Undo pops from the undo
 * stack, reverts, and pushes onto redo; redo does the mirror image. Both
 * stacks are bounded, so the oldest actions quietly fall off the bottom.
 *
 * If an apply or revert throws, the stacks are left exactly as they were and
 * the error goes back to the caller.
 */
public final class History {
    public static final int CAPACITY = 50;

    private final ArrayStack<Command> undo = new ArrayStack<>(CAPACITY);
    private final ArrayStack<Command> redo = new ArrayStack<>(CAPACITY);

    public synchronized void run(Command c) throws Exception {
        c.apply();
        undo.push(c);
        redo.clear();
    }

    /** Returns the command that was undone, or null if there was nothing to undo. */
    public synchronized Command undo() throws Exception {
        Command c = undo.peek();
        if (c == null) return null;
        c.revert();
        undo.pop();
        redo.push(c);
        return c;
    }

    public synchronized Command redo() throws Exception {
        Command c = redo.peek();
        if (c == null) return null;
        c.apply();
        redo.pop();
        undo.push(c);
        return c;
    }

    public synchronized Map<String, Object> toJson() {
        return Json.obj("undo", describe(undo.topDown()), "redo", describe(redo.topDown()), "capacity", CAPACITY);
    }

    private static List<Map<String, Object>> describe(List<Command> cs) {
        List<Map<String, Object>> out = new ArrayList<>(cs.size());
        for (Command c : cs) out.add(Json.obj("label", c.label(), "kind", c.kind()));
        return out;
    }
}

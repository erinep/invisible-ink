package ca.invisibleink;

import java.util.ArrayDeque;
import java.util.Deque;

/** Per-section session history. Ink samples are immutable and shared across snapshots. */
public final class SectionHistory {
    private static final int LIMIT = 60;
    private static final long TEXT_BUDGET = 8 * 1024 * 1024;
    private static final class Action {
        Notebook.Section before, after;
        String label;
        long time;
        boolean mergeable;
        Action(Notebook.Section before, Notebook.Section after, String label, long time, boolean mergeable) {
            this.before = before.copy(); this.after = after.copy(); this.label = label; this.time = time; this.mergeable = mergeable;
        }
    }
    private final Deque<Action> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private long generation;
    public long generation() { return generation; }
    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }
    public String undoLabel() { return canUndo() ? undo.peekLast().label : ""; }
    public String redoLabel() { return canRedo() ? redo.peekLast().label : ""; }

    public void record(Notebook.Section before, Notebook.Section after, String label, long now, boolean coalesce) {
        if (sameDocument(before, after)) return;
        Action previous = undo.peekLast();
        boolean merge = coalesce && redo.isEmpty() && previous != null && previous.mergeable && previous.label.equals(label)
                && now >= previous.time && now - previous.time <= 750
                && previous.after.caret == before.caret && sameDocument(previous.after, before);
        redo.clear();
        if (merge) { previous.after = after.copy(); previous.time = now; }
        else undo.addLast(new Action(before, after, label, now, coalesce));
        trim();
    }
    public String undo(Notebook.Section section) {
        if (!canUndo()) return "";
        Action action = undo.removeLast();
        // Cursor movement is navigation, so redo returns to the actual pre-undo caret.
        action.after = section.copy();
        apply(section, action.before); redo.addLast(action); generation++;
        return action.label;
    }
    public String redo(Notebook.Section section) {
        if (!canRedo()) return "";
        Action action = redo.removeLast(); apply(section, action.after); undo.addLast(action); generation++;
        return action.label;
    }
    private void trim() {
        long bytes = 0;
        for (Action action : undo) bytes += 2L * (action.before.text.length() + action.after.text.length());
        while (undo.size() > LIMIT || (bytes > TEXT_BUDGET && undo.size() > 1)) {
            Action removed = undo.removeFirst();
            bytes -= 2L * (removed.before.text.length() + removed.after.text.length());
        }
    }
    static void apply(Notebook.Section section, Notebook.Section snapshot) {
        Notebook.Section copy = snapshot.copy();
        section.text = copy.text; section.caret = copy.caret;
        section.styles.clear(); section.styles.addAll(copy.styles);
        section.pending.clear(); section.pending.addAll(copy.pending);
        section.entries.clear(); section.entries.addAll(copy.entries);
        // Renaming, reordering and trash are outside document edit history.
    }
    private static boolean sameDocument(Notebook.Section a, Notebook.Section b) {
        if (!a.text.equals(b.text) || a.pending.size() != b.pending.size() || !TextFormatting.equal(a.styles,b.styles)) return false;
        for (int i = 0; i < a.pending.size(); i++) {
            Notebook.Group x = a.pending.get(i), y = b.pending.get(i);
            if (!x.id.equals(y.id) || x.anchor != y.anchor || x.strokes.size() != y.strokes.size()) return false;
            for (int j = 0; j < x.strokes.size(); j++) if (!x.strokes.get(j).id.equals(y.strokes.get(j).id)) return false;
        }
        return true;
    }
}

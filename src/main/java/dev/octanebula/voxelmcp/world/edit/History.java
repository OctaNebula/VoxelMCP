package dev.octanebula.voxelmcp.world.edit;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Undo and redo stacks for one server. Server thread only. Old entries are dropped when the
 * total recorded block count or operation count passes the configured caps.
 */
public final class History {
    private final Deque<ChangeSet> undo = new ArrayDeque<>();
    private final Deque<ChangeSet> redo = new ArrayDeque<>();
    private final int maxOperations;
    private final long maxBlocks;
    private long undoBlocks;

    public History(int maxOperations, long maxBlocks) {
        this.maxOperations = maxOperations;
        this.maxBlocks = maxBlocks;
    }

    /** Records a completed operation as the newest undoable step and clears the redo stack. */
    public void push(ChangeSet set) {
        if (set.size() == 0) return;
        redo.clear();
        undo.push(set);
        undoBlocks += set.size();
        while (undo.size() > 1 && (undo.size() > maxOperations || undoBlocks > maxBlocks)) {
            undoBlocks -= undo.removeLast().size();
        }
    }

    public ChangeSet popUndo() {
        ChangeSet set = undo.poll();
        if (set != null) {
            undoBlocks -= set.size();
            redo.push(set);
        }
        return set;
    }

    public ChangeSet popRedo() {
        ChangeSet set = redo.poll();
        if (set != null) {
            undo.push(set);
            undoBlocks += set.size();
        }
        return set;
    }

    /** Newest first. */
    public java.util.List<ChangeSet> undoList() {
        return java.util.List.copyOf(undo);
    }

    /** Next to redo first. */
    public java.util.List<ChangeSet> redoList() {
        return java.util.List.copyOf(redo);
    }

    public int undoDepth() {
        return undo.size();
    }

    public int redoDepth() {
        return redo.size();
    }
}

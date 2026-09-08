package dev.octanebula.voxelmcp.world.edit;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Undo and redo stacks for one client, backed by a {@link HistoryStore} so they survive
 * restarts. Server thread only. Old entries are dropped (and their files deleted) when the
 * recorded block count or operation count passes the configured caps.
 */
public final class History {
    private final String key;
    private final HistoryStore store;
    private final Deque<HistoryEntry> undo = new ArrayDeque<>();
    private final Deque<HistoryEntry> redo = new ArrayDeque<>();
    private final int maxOperations;
    private final long maxBlocks;
    private long undoBlocks;
    private long nextSeq;

    public History(String key, int maxOperations, long maxBlocks, HistoryStore store) {
        this.key = key;
        this.store = store;
        this.maxOperations = maxOperations;
        this.maxBlocks = maxBlocks;
        HistoryStore.Loaded loaded = store.load(key);
        for (HistoryEntry e : loaded.undo()) {
            undo.addLast(e);
            undoBlocks += e.size();
        }
        redo.addAll(loaded.redo());
        nextSeq = loaded.nextSeq();
    }

    public String key() {
        return key;
    }

    /** Records a completed operation as the newest undoable step and clears the redo stack. */
    public void push(ChangeSet set) {
        if (set.size() == 0) return;
        for (HistoryEntry e : redo) store.delete(e);
        redo.clear();
        HistoryEntry entry = store.create(key, nextSeq++, set);
        undo.push(entry);
        undoBlocks += entry.size();
        while (undo.size() > 1 && (undo.size() > maxOperations || undoBlocks > maxBlocks)) {
            HistoryEntry old = undo.removeLast();
            undoBlocks -= old.size();
            store.delete(old);
        }
        // keep only the newest few change sets in memory; the rest come back from disk on demand
        int i = 0;
        for (HistoryEntry e : undo) if (i++ >= 3) e.unload();
        save();
    }

    public HistoryEntry popUndo() {
        HistoryEntry e = undo.poll();
        if (e != null) {
            undoBlocks -= e.size();
            redo.push(e);
            save();
        }
        return e;
    }

    public HistoryEntry popRedo() {
        HistoryEntry e = redo.poll();
        if (e != null) {
            undo.push(e);
            undoBlocks += e.size();
            save();
        }
        return e;
    }

    private void save() {
        store.saveIndex(key, List.copyOf(undo), List.copyOf(redo), nextSeq);
    }

    /** Newest first. */
    public List<HistoryEntry> undoList() {
        return List.copyOf(undo);
    }

    /** Next to redo first. */
    public List<HistoryEntry> redoList() {
        return List.copyOf(redo);
    }

    public int undoDepth() {
        return undo.size();
    }

    public int redoDepth() {
        return redo.size();
    }
}

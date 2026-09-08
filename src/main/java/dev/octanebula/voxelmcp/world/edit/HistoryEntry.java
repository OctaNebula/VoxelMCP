package dev.octanebula.voxelmcp.world.edit;

import java.nio.file.Path;

/** One undoable step: metadata always in memory, the block list loaded from disk on demand. */
public final class HistoryEntry {
    final long seq;
    final String description;
    final String dimension;
    final int size;
    final Path file;
    private final HistoryStore store;
    private ChangeSet set;

    HistoryEntry(long seq, String description, String dimension, int size, Path file, HistoryStore store, ChangeSet set) {
        this.seq = seq;
        this.description = description;
        this.dimension = dimension;
        this.size = size;
        this.file = file;
        this.store = store;
        this.set = set;
    }

    public String description() {
        return description;
    }

    public int size() {
        return size;
    }

    public String dimension() {
        return dimension;
    }

    /** The recorded blocks, reading them from the world save if they are not in memory. */
    public ChangeSet changeSet() {
        if (set == null && store != null) set = store.read(this);
        return set;
    }

    /** Drops the in-memory copy once it is safely on disk; it can be re-read. */
    void unload() {
        if (store != null && store.isWritten(this)) set = null;
    }
}

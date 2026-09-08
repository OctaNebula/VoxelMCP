package dev.octanebula.voxelmcp.world.edit;

import java.util.concurrent.CompletableFuture;

/** Unit of work the {@link Editor} runs in time-boxed slices on the server thread. */
public interface EditJob {
    String description();

    CompletableFuture<EditStats> future();

    /** Bounding-box volume for the per-operation cap; 0 when not applicable. */
    long volume();

    /** Called once on the server thread before the first slice. */
    void begin();

    /** Runs until done or the deadline passes. Returns true when finished. */
    boolean step(long deadlineNanos);

    void finish(History history);

    void fail(History history, Throwable t);

    /** The client history this job records into; set by the editor before queueing. */
    void setHistory(History history);

    History history();
}

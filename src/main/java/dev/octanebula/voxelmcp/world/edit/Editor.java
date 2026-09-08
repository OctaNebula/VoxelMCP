package dev.octanebula.voxelmcp.world.edit;

import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.VoxelMcpConfig;
import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs {@link Job}s one at a time on the server thread in time-boxed slices and keeps the
 * {@link History}. Tools call {@link #run} from HTTP threads and block until their job completes.
 *
 * <p>Slices are chained through the server's task queue rather than a tick hook: the server
 * runs queued tasks in the spare time of each tick, or after three ticks when it is behind,
 * and keeps running them while it is paused for having no players. A tick hook would stall
 * a large edit on an empty server.
 */
public final class Editor {
    private final MinecraftServer server;
    private final VoxelMcpConfig config;
    private final HistoryStore store;
    private final Map<String, History> histories = new ConcurrentHashMap<>();
    private final ArrayDeque<EditJob> queue = new ArrayDeque<>();
    private EditJob current;
    private volatile EditOptions defaults = EditOptions.DEFAULT;

    public Editor(MinecraftServer server, VoxelMcpConfig config) {
        this.server = server;
        this.config = config;
        this.store = new HistoryStore(server);
    }

    /** The undo history of one client, loaded from the world save on first use. */
    public History history(String key) {
        return histories.computeIfAbsent(dev.octanebula.voxelmcp.mcp.Session.sanitize(key),
                k -> new History(k, config.historyMaxOperations, config.historyMaxBlocks, store));
    }

    /** Clients with recorded history other than {@code key}. */
    public java.util.List<String> otherHistories(String key) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String k : store.knownKeys()) if (!k.equals(key)) out.add(k);
        return out;
    }

    /** Session-wide defaults applied when a tool call does not say otherwise. */
    public EditOptions defaults() {
        return defaults;
    }

    public void setDefaults(EditOptions options) {
        this.defaults = options;
    }

    /** Submits a job on behalf of a client and waits for it. Call from any thread except the server thread. */
    public EditStats run(EditJob job, String key) throws ToolException {
        job.setHistory(history(key));
        if (job.volume() > config.maxBlocksPerOperation) {
            throw new ToolException("the bounding box of '" + job.description() + "' is " + String.format("%,d", job.volume())
                    + " blocks; the limit is " + String.format("%,d", config.maxBlocksPerOperation)
                    + " per operation (maxBlocksPerOperation in config/voxelmcp.json). Split it up.");
        }
        server.execute(() -> {
            queue.add(job);
            if (current == null) pump();
        });
        try {
            return job.future().get(config.operationTimeoutSeconds, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            VoxelMcp.LOGGER.error("edit '{}' failed", job.description(), cause);
            throw new ToolException("edit failed part-way: " + cause + "; what was placed is still undoable", cause);
        } catch (TimeoutException e) {
            throw new ToolException("edit did not finish within " + config.operationTimeoutSeconds + " s; it keeps running on the server");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ToolException("interrupted while waiting for the edit");
        }
    }

    /** Reverts the client's newest recorded edit; runs after anything already queued. */
    public EditStats undo(String key) throws ToolException {
        History h = history(key);
        return run(new RevertJob(server, true, h::popUndo), key);
    }

    public EditStats redo(String key) throws ToolException {
        History h = history(key);
        return run(new RevertJob(server, false, h::popRedo), key);
    }

    /** One slice of work on the server thread; re-queues itself while there is more to do. */
    private void pump() {
        long deadline = System.nanoTime() + config.tickBudgetMs * 1_000_000L;
        while (true) {
            if (current == null) {
                current = queue.poll();
                if (current == null) return;
                current.begin();
            }
            boolean done;
            try {
                done = current.step(deadline);
            } catch (RuntimeException e) {
                current.fail(current.history(), e);
                current = null;
                continue;
            }
            if (!done) {
                server.execute(this::pump);
                return;
            }
            current.finish(current.history());
            current = null;
        }
    }
}

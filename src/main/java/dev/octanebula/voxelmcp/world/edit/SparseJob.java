package dev.octanebula.voxelmcp.world.edit;

import dev.octanebula.voxelmcp.world.Frame;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.CompletableFuture;

/**
 * Places an explicit list of (local position, local state) pairs: the batch tool and scripts.
 * Same flags, slicing and undo recording as {@link Job}; positions outside the world are counted
 * and skipped.
 */
public final class SparseJob implements EditJob {
    private final String description;
    private final ServerLevel level;
    private final Frame frame;
    private final long[] positions;     // local, packed with BlockPos.asLong
    private final BlockState[] states;  // local orientation
    private final EditOptions options;
    private final CompletableFuture<EditStats> future = new CompletableFuture<>();
    private final ChangeSet changes;
    private final int flags;
    private int cursor, notifyCursor;
    private long unchanged, outOfBounds, startNanos;
    private boolean placing = true;

    public SparseJob(String description, ServerLevel level, Frame frame, long[] positions, BlockState[] states, EditOptions options) {
        this.description = description;
        this.level = level;
        this.frame = frame;
        this.positions = positions;
        this.states = states;
        this.options = options;
        this.flags = options.placeFlags();
        this.changes = new ChangeSet(description, frame.dimension());
    }

    private History history;

    @Override
    public void setHistory(History history) {
        this.history = history;
    }

    @Override
    public History history() {
        return history;
    }

    @Override
    public String description() {
        return description;
    }

    @Override
    public CompletableFuture<EditStats> future() {
        return future;
    }

    @Override
    public long volume() {
        return positions.length;
    }

    @Override
    public void begin() {
        startNanos = System.nanoTime();
    }

    @Override
    public boolean step(long deadlineNanos) {
        if (placing) {
            while (cursor < positions.length) {
                int i = cursor++;
                long p = positions[i];
                BlockPos world = frame.toWorld(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
                if (!level.isInWorldBounds(world)) {
                    outOfBounds++;
                    continue;
                }
                BlockState next = frame.toWorld(states[i]);
                BlockState current = level.getBlockState(world);
                if (next == current) {
                    unchanged++;
                    continue;
                }
                if (level.getBlockEntity(world) instanceof Clearable c) c.clearContent();
                level.setBlock(world, next, flags);
                changes.add(world.asLong(), current, next);
                if ((i & 255) == 0 && System.nanoTime() > deadlineNanos) return false;
            }
            placing = false;
            if (!options.physics()) return true;
        }
        while (notifyCursor < changes.size()) {
            int i = notifyCursor++;
            BlockPos pos = BlockPos.of(changes.position(i));
            level.updateNeighborsAt(pos, changes.after(i).getBlock());
            if ((i & 255) == 0 && System.nanoTime() > deadlineNanos) return false;
        }
        return true;
    }

    @Override
    public void finish(History history) {
        history.push(changes);
        long millis = (System.nanoTime() - startNanos) / 1_000_000;
        future.complete(new EditStats(description, positions.length, changes.size(), unchanged, 0, outOfBounds, millis));
    }

    @Override
    public void fail(History history, Throwable t) {
        history.push(changes);
        future.completeExceptionally(t);
    }
}

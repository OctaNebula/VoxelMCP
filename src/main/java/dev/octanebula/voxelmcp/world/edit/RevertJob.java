package dev.octanebula.voxelmcp.world.edit;

import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Restores a {@link ChangeSet}: undo replays the "before" states newest-first, redo replays
 * the "after" states oldest-first. Blocks are written with no shape updates so the world comes
 * back exactly as recorded; neighbours outside the change set that reacted to the original
 * edit (a fence that connected, say) are not tracked and keep their state.
 */
public final class RevertJob implements EditJob {
    private final MinecraftServer server;
    private final boolean undo;
    private final Supplier<ChangeSet> source;
    private final CompletableFuture<EditStats> future = new CompletableFuture<>();
    private ChangeSet set;
    private ServerLevel level;
    private int cursor;
    private int changed;
    private long startNanos;

    /** @param source pops the change set from the history; evaluated on the server thread in {@link #begin}. */
    public RevertJob(MinecraftServer server, boolean undo, Supplier<ChangeSet> source) {
        this.server = server;
        this.undo = undo;
        this.source = source;
    }

    @Override
    public String description() {
        return undo ? "undo" : "redo";
    }

    @Override
    public CompletableFuture<EditStats> future() {
        return future;
    }

    @Override
    public long volume() {
        return 0;
    }

    @Override
    public void begin() {
        startNanos = System.nanoTime();
        set = source.get();
        if (set != null) {
            try {
                level = Worlds.level(server, set.dimension());
            } catch (Exception e) {
                level = null;
            }
        }
    }

    @Override
    public boolean step(long deadlineNanos) {
        if (set == null || level == null) return true;
        int n = set.size();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_SKIP_ON_PLACE | Block.UPDATE_KNOWN_SHAPE;
        while (cursor < n) {
            int i = undo ? n - 1 - cursor : cursor;
            cursor++;
            BlockPos pos = BlockPos.of(set.position(i));
            BlockState target = undo ? set.before(i) : set.after(i);
            if (level.getBlockState(pos) != target) {
                if (level.getBlockEntity(pos) instanceof Clearable c) c.clearContent();
                level.setBlock(pos, target, flags);
                changed++;
            }
            if ((cursor & 255) == 0 && System.nanoTime() > deadlineNanos) return false;
        }
        return true;
    }

    @Override
    public void finish(History history) {
        long millis = (System.nanoTime() - startNanos) / 1_000_000;
        String what = set == null ? (undo ? "nothing to undo" : "nothing to redo")
                : (undo ? "undid " : "redid ") + set.description();
        future.complete(new EditStats(what, set == null ? 0 : set.size(), changed, set == null ? 0 : set.size() - changed, 0, 0, millis));
    }

    @Override
    public void fail(History history, Throwable t) {
        future.completeExceptionally(t);
    }

    public ChangeSet changeSet() {
        return set;
    }
}

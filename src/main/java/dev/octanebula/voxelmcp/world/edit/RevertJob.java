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
    private final Supplier<HistoryEntry> source;
    private final CompletableFuture<EditStats> future = new CompletableFuture<>();
    private HistoryEntry entry;
    private ChangeSet set;
    private ServerLevel level;
    private int cursor;
    private int changed;
    private long startNanos;

    /** @param source pops the entry from the history; evaluated on the server thread in {@link #begin}. */
    public RevertJob(MinecraftServer server, boolean undo, Supplier<HistoryEntry> source) {
        this.server = server;
        this.undo = undo;
        this.source = source;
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
        entry = source.get();
        set = entry == null ? null : entry.changeSet();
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
        String what = entry == null ? (undo ? "nothing to undo" : "nothing to redo")
                : (undo ? "undid " : "redid ") + entry.description();
        future.complete(new EditStats(what, entry == null ? 0 : entry.size(), changed, entry == null ? 0 : entry.size() - changed, 0, 0, millis));
    }

    @Override
    public void fail(History history, Throwable t) {
        future.completeExceptionally(t);
    }

}

package dev.octanebula.voxelmcp.world.edit;

import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.LocalWorld;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.mask.Mask;
import dev.octanebula.voxelmcp.world.pattern.Pattern;
import dev.octanebula.voxelmcp.world.pattern.PatternContext;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;
import java.util.concurrent.CompletableFuture;

/**
 * One bulk edit: every position of a local region, filtered by an optional shape predicate
 * and mask, set from a pattern. Runs on the server thread in time-boxed slices so the game
 * keeps ticking during large operations.
 *
 * <p>See {@link EditOptions} for what happens around each placed block.
 */
public final class Job implements EditJob {
    @FunctionalInterface
    public interface ShapeFilter {
        boolean includes(int x, int y, int z);
    }

    private enum Phase { PLACE, NOTIFY, DONE }

    final String description;
    final ServerLevel level;
    final Frame frame;
    final Region region;
    final ShapeFilter shape;
    final Pattern pattern;
    final Mask mask;
    final EditOptions options;
    final CompletableFuture<EditStats> future = new CompletableFuture<>();

    private final int flags;
    private final ChangeSet changes;
    private final LocalWorld reader;
    private final PatternContext patternContext;
    private Phase phase = Phase.PLACE;
    private long cursor;
    private int notifyCursor;
    private long visited, unchanged, masked, outOfBounds;
    private long startNanos;

    public Job(String description, ServerLevel level, Frame frame, Region region, ShapeFilter shape,
               Pattern pattern, Mask mask, EditOptions options) {
        this(description, level, frame, region, shape, pattern, mask, options, region.center(), null);
    }

    /** @param center what {@code facing=inward} points at; null when the operation has no meaningful centre */
    public Job(String description, ServerLevel level, Frame frame, Region region, ShapeFilter shape,
               Pattern pattern, Mask mask, EditOptions options, double[] center, Direction.Axis lineAxis) {
        this.description = description;
        this.level = level;
        this.frame = frame;
        this.region = region;
        this.shape = shape;
        this.pattern = pattern;
        this.mask = mask;
        this.options = options;
        this.flags = options.placeFlags();
        this.changes = new ChangeSet(description, frame.dimension());
        this.reader = (x, y, z) -> {
            BlockPos w = frame.toWorld(x, y, z);
            return level.isInWorldBounds(w) ? frame.toLocal(level.getBlockState(w)) : Blocks.AIR.defaultBlockState();
        };
        this.patternContext = new PatternContext(reader, new Random(), center, lineAxis);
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
    public void begin() {
        startNanos = System.nanoTime();
    }

    /** Runs until done or the deadline passes. Returns true when the job is finished. */
    @Override
    public boolean step(long deadlineNanos) {
        if (phase == Phase.PLACE && place(deadlineNanos)) phase = options.physics() ? Phase.NOTIFY : Phase.DONE;
        if (phase == Phase.NOTIFY && notify(deadlineNanos)) phase = Phase.DONE;
        return phase == Phase.DONE;
    }

    private boolean place(long deadline) {
        final long volume = region.volume();
        final int sx = region.sizeX(), sy = region.sizeY();
        final int minX = region.minX(), minY = region.minY(), minZ = region.minZ();
        while (cursor < volume) {
            long i = cursor++;
            int x = minX + (int) (i % sx);
            int y = minY + (int) ((i / sx) % sy);
            int z = minZ + (int) (i / ((long) sx * sy));
            if (shape != null && !shape.includes(x, y, z)) continue;
            visited++;
            BlockPos world = frame.toWorld(x, y, z);
            if (!level.isInWorldBounds(world)) {
                outOfBounds++;
                continue;
            }
            BlockState currentWorld = level.getBlockState(world);
            BlockState currentLocal = frame.toLocal(currentWorld);
            if (mask != null && !mask.test(reader, x, y, z, currentLocal)) {
                masked++;
                continue;
            }
            BlockState nextWorld = frame.toWorld(pattern.apply(patternContext, x, y, z, currentLocal));
            if (nextWorld == currentWorld) {
                unchanged++;
                continue;
            }
            if (level.getBlockEntity(world) instanceof Clearable c) c.clearContent();
            level.setBlock(world, nextWorld, flags);
            changes.add(world.asLong(), currentWorld, nextWorld);
            if ((visited & 255) == 0 && System.nanoTime() > deadline) return false;
        }
        return true;
    }

    private boolean notify(long deadline) {
        while (notifyCursor < changes.size()) {
            int i = notifyCursor++;
            BlockPos pos = BlockPos.of(changes.position(i));
            level.updateNeighborsAt(pos, changes.after(i).getBlock());
            if ((i & 255) == 0 && System.nanoTime() > deadline) return false;
        }
        return true;
    }

    @Override
    public void finish(History history) {
        history.push(changes);
        long millis = (System.nanoTime() - startNanos) / 1_000_000;
        future.complete(new EditStats(description, visited, changes.size(), unchanged, masked, outOfBounds, millis));
    }

    @Override
    public void fail(History history, Throwable t) {
        history.push(changes); // keep what was done undoable
        future.completeExceptionally(t);
    }

    @Override
    public long volume() {
        return region.volume();
    }
}

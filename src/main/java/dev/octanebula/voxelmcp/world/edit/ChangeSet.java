package dev.octanebula.voxelmcp.world.edit;

import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/** Every block one operation changed, in world coordinates, oldest first. Compact parallel arrays. */
public final class ChangeSet {
    private final String description;
    private final String dimension;
    private long[] positions = new long[256];
    private BlockState[] before = new BlockState[256];
    private BlockState[] after = new BlockState[256];
    private int size;

    public ChangeSet(String description, String dimension) {
        this.description = description;
        this.dimension = dimension;
    }

    public void add(long pos, BlockState from, BlockState to) {
        if (size == positions.length) {
            int n = size * 2;
            positions = Arrays.copyOf(positions, n);
            before = Arrays.copyOf(before, n);
            after = Arrays.copyOf(after, n);
        }
        positions[size] = pos;
        before[size] = from;
        after[size] = to;
        size++;
    }

    public int size() {
        return size;
    }

    public long position(int i) {
        return positions[i];
    }

    public BlockState before(int i) {
        return before[i];
    }

    public BlockState after(int i) {
        return after[i];
    }

    public String description() {
        return description;
    }

    public String dimension() {
        return dimension;
    }
}

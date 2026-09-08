package dev.octanebula.voxelmcp.world.clipboard;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.Blocks;

/**
 * A box of block states in local orientation, with an anchor: the cell that lands on the
 * paste position. Transforms return new clipboards; block states are rotated and mirrored with
 * vanilla's own logic, which covers every directional property for quarter turns and mirrors.
 */
public final class Clipboard {
    public final int sizeX, sizeY, sizeZ;
    /** Anchor relative to the minimum corner; may lie outside the box. */
    public final int anchorX, anchorY, anchorZ;
    public final String source;
    private final BlockState[] states;

    public Clipboard(int sizeX, int sizeY, int sizeZ, int anchorX, int anchorY, int anchorZ, BlockState[] states, String source) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.states = states;
        this.source = source;
    }

    public static int index(int sizeX, int sizeY, int x, int y, int z) {
        return (z * sizeY + y) * sizeX + x;
    }

    public BlockState get(int x, int y, int z) {
        return states[index(sizeX, sizeY, x, y, z)];
    }

    public long volume() {
        return (long) sizeX * sizeY * sizeZ;
    }

    public long nonAir() {
        long n = 0;
        for (BlockState s : states) if (!s.isAir()) n++;
        return n;
    }

    public String describe() {
        return sizeX + "x" + sizeY + "x" + sizeZ + ", anchor at (" + anchorX + ", " + anchorY + ", " + anchorZ + ") from the min corner, "
                + String.format("%,d", nonAir()) + " non-air blocks";
    }

    /** Quarter turns about the vertical axis through the anchor. */
    public Clipboard rotated(Rotation rotation) {
        if (rotation == Rotation.NONE) return this;
        return transformed(p -> p.rotate(rotation), s -> s.rotate(rotation));
    }

    /** {@code Mirror.FRONT_BACK} flips east-west (x), {@code Mirror.LEFT_RIGHT} flips north-south (z). */
    public Clipboard mirrored(Mirror mirror) {
        if (mirror == Mirror.NONE) return this;
        return transformed(p -> mirror == Mirror.FRONT_BACK ? new BlockPos(-p.getX(), p.getY(), p.getZ()) : new BlockPos(p.getX(), p.getY(), -p.getZ()),
                s -> s.mirror(mirror));
    }

    /** Upside down: swaps the halves of stairs, slabs, trapdoors and two-block plants, and up/down facings. */
    public Clipboard flippedVertically() {
        return transformed(p -> new BlockPos(p.getX(), -p.getY(), p.getZ()), Clipboard::flipStateVertically);
    }

    static BlockState flipStateVertically(BlockState s) {
        if (s.hasProperty(BlockStateProperties.HALF)) {
            s = s.setValue(BlockStateProperties.HALF, s.getValue(BlockStateProperties.HALF) == Half.TOP ? Half.BOTTOM : Half.TOP);
        }
        if (s.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            SlabType t = s.getValue(BlockStateProperties.SLAB_TYPE);
            if (t != SlabType.DOUBLE) s = s.setValue(BlockStateProperties.SLAB_TYPE, t == SlabType.TOP ? SlabType.BOTTOM : SlabType.TOP);
        }
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            DoubleBlockHalf h = s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            s = s.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, h == DoubleBlockHalf.UPPER ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
        }
        if (s.hasProperty(BlockStateProperties.FACING)) {
            Direction d = s.getValue(BlockStateProperties.FACING);
            if (d.getAxis().isVertical()) s = s.setValue(BlockStateProperties.FACING, d.getOpposite());
        }
        return s;
    }

    private interface PosMap {
        BlockPos apply(BlockPos relativeToAnchor);
    }

    private interface StateMap {
        BlockState apply(BlockState state);
    }

    private Clipboard transformed(PosMap pos, StateMap state) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int cx = 0; cx < 2; cx++) for (int cy = 0; cy < 2; cy++) for (int cz = 0; cz < 2; cz++) {
            BlockPos p = pos.apply(new BlockPos((cx == 0 ? 0 : sizeX - 1) - anchorX, (cy == 0 ? 0 : sizeY - 1) - anchorY, (cz == 0 ? 0 : sizeZ - 1) - anchorZ));
            minX = Math.min(minX, p.getX()); maxX = Math.max(maxX, p.getX());
            minY = Math.min(minY, p.getY()); maxY = Math.max(maxY, p.getY());
            minZ = Math.min(minZ, p.getZ()); maxZ = Math.max(maxZ, p.getZ());
        }
        int nx = maxX - minX + 1, ny = maxY - minY + 1, nz = maxZ - minZ + 1;
        BlockState[] out = new BlockState[nx * ny * nz];
        java.util.Arrays.fill(out, Blocks.AIR.defaultBlockState());
        for (int z = 0; z < sizeZ; z++) {
            for (int y = 0; y < sizeY; y++) {
                for (int x = 0; x < sizeX; x++) {
                    BlockPos p = pos.apply(new BlockPos(x - anchorX, y - anchorY, z - anchorZ));
                    out[index(nx, ny, p.getX() - minX, p.getY() - minY, p.getZ() - minZ)] = state.apply(get(x, y, z));
                }
            }
        }
        return new Clipboard(nx, ny, nz, -minX, -minY, -minZ, out, source);
    }
}

package dev.octanebula.voxelmcp.world;

import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.core.BlockPos;

/** An inclusive axis-aligned box in local coordinates. */
public record Region(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public static Region of(BlockPos a, BlockPos b) {
        return new Region(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()),
                Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
    }

    /** Reads {@code from} plus exactly one of {@code to} (inclusive corner) or {@code size} (extent). */
    public static Region fromArgs(Args args) throws ToolException {
        BlockPos from = args.pos("from");
        boolean hasTo = args.has("to"), hasSize = args.has("size");
        if (hasTo == hasSize) throw new ToolException("give exactly one of 'to' (the opposite corner, inclusive) or 'size' ([width, height, depth])");
        if (hasTo) return of(from, args.pos("to"));
        BlockPos size = args.pos("size");
        if (size.getX() < 1 || size.getY() < 1 || size.getZ() < 1) {
            throw new ToolException("'size' entries must all be at least 1, got " + size.toShortString());
        }
        return of(from, from.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1));
    }

    public int sizeX() {
        return maxX - minX + 1;
    }

    public int sizeY() {
        return maxY - minY + 1;
    }

    public int sizeZ() {
        return maxZ - minZ + 1;
    }

    public long volume() {
        return (long) sizeX() * sizeY() * sizeZ();
    }

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    /** On any of the six faces. */
    public boolean onFaces(int x, int y, int z) {
        return x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
    }

    /** On any of the four vertical sides. */
    public boolean onWalls(int x, int y, int z) {
        return x == minX || x == maxX || z == minZ || z == maxZ;
    }

    public double[] center() {
        return new double[]{(minX + maxX) / 2.0, (minY + maxY) / 2.0, (minZ + maxZ) / 2.0};
    }

    public String describe() {
        return "(" + minX + ", " + minY + ", " + minZ + ") to (" + maxX + ", " + maxY + ", " + maxZ + "), "
                + sizeX() + "x" + sizeY() + "x" + sizeZ();
    }
}

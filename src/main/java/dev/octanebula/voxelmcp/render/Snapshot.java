package dev.octanebula.voxelmcp.render;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A copy of a world-aligned box of block states plus, per distinct state, its visual shape as
 * a list of boxes. Taken on the server thread so the raycaster can run anywhere.
 */
public final class Snapshot {
    public final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    /** Index into {@link #states}; 0 is air. */
    private final short[] cells;
    private final BlockState[] states;
    /** Per state index: flat [minX,minY,minZ,maxX,maxY,maxZ,...] boxes within the block, or null for a full cube. */
    private final double[][] shapes;
    private final boolean[] fullCube;

    public static final double[] FULL = {0, 0, 0, 1, 1, 1};

    private Snapshot(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, short[] cells, BlockState[] states, double[][] shapes, boolean[] fullCube) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.cells = cells;
        this.states = states;
        this.shapes = shapes;
        this.fullCube = fullCube;
    }

    /** Must run on the server thread. */
    public static Snapshot take(ServerLevel level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        int sx = maxX - minX + 1, sy = maxY - minY + 1, sz = maxZ - minZ + 1;
        short[] cells = new short[sx * sy * sz];
        Map<BlockState, Short> index = new HashMap<>();
        List<BlockState> states = new java.util.ArrayList<>();
        List<double[]> shapes = new java.util.ArrayList<>();
        List<Boolean> full = new java.util.ArrayList<>();
        states.add(null);
        shapes.add(null);
        full.add(false);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int i = 0;
        for (int z = 0; z < sz; z++) {
            for (int y = 0; y < sy; y++) {
                for (int x = 0; x < sx; x++, i++) {
                    pos.set(minX + x, minY + y, minZ + z);
                    if (!level.isInWorldBounds(pos)) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()) continue;
                    Short idx = index.get(state);
                    if (idx == null) {
                        if (states.size() >= Short.MAX_VALUE) continue;
                        idx = (short) states.size();
                        index.put(state, idx);
                        states.add(state);
                        double[] boxes;
                        boolean isFull;
                        // isSolidRender means an opaque full cube; canOcclude is also true for stairs and slabs, so it must not be used here
                        if (state.isSolidRender()) {
                            boxes = FULL;
                            isFull = true;
                        } else if (!state.getFluidState().isEmpty() && state.getShape(level, pos).isEmpty()) {
                            // fluids have no block shape; draw them at their fluid height
                            double h = Math.clamp(state.getFluidState().getOwnHeight(), 0.125, 1.0);
                            boxes = new double[]{0, 0, 0, 1, h, 1};
                            isFull = false;
                        } else {
                            VoxelShape shape = state.getShape(level, pos);
                            List<AABB> aabbs = shape.isEmpty() ? List.of() : shape.toAabbs();
                            if (aabbs.isEmpty()) {
                                // no visual shape (light, structure void): draw a small marker so it is not invisible
                                boxes = new double[]{0.4, 0.4, 0.4, 0.6, 0.6, 0.6};
                            } else {
                                boxes = new double[aabbs.size() * 6];
                                int k = 0;
                                for (AABB b : aabbs) {
                                    boxes[k++] = b.minX;
                                    boxes[k++] = b.minY;
                                    boxes[k++] = b.minZ;
                                    boxes[k++] = b.maxX;
                                    boxes[k++] = b.maxY;
                                    boxes[k++] = b.maxZ;
                                }
                            }
                            isFull = aabbs.size() == 1 && boxes[0] <= 0 && boxes[1] <= 0 && boxes[2] <= 0 && boxes[3] >= 1 && boxes[4] >= 1 && boxes[5] >= 1;
                        }
                        shapes.add(boxes);
                        full.add(isFull);
                    }
                    cells[i] = idx;
                }
            }
        }
        boolean[] fullArr = new boolean[full.size()];
        for (int k = 0; k < fullArr.length; k++) fullArr[k] = full.get(k);
        return new Snapshot(minX, minY, minZ, sx, sy, sz, cells, states.toArray(new BlockState[0]), shapes.toArray(new double[0][]), fullArr);
    }

    public boolean contains(int wx, int wy, int wz) {
        return wx >= minX && wx < minX + sizeX && wy >= minY && wy < minY + sizeY && wz >= minZ && wz < minZ + sizeZ;
    }

    /** State index at world coordinates, 0 for air or outside. */
    public int index(int wx, int wy, int wz) {
        if (!contains(wx, wy, wz)) return 0;
        return cells[((wz - minZ) * sizeY + (wy - minY)) * sizeX + (wx - minX)];
    }

    public BlockState state(int idx) {
        return states[idx];
    }

    public double[] shape(int idx) {
        return shapes[idx];
    }

    public boolean isFullCube(int idx) {
        return fullCube[idx];
    }

    public int stateCount() {
        return states.length;
    }
}

package dev.octanebula.voxelmcp.world;

import net.minecraft.world.level.block.state.BlockState;

/** Read access to the world in local coordinates and local block-state orientation. */
@FunctionalInterface
public interface LocalWorld {
    BlockState get(int x, int y, int z);
}

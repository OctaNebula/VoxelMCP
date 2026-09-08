package dev.octanebula.voxelmcp.world;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;

/** Block entity data (chest contents, sign text, ...) as SNBT. Server thread only. */
public final class BlockEntities {
    private BlockEntities() {}

    public static CompoundTag parse(String snbt) throws ToolException {
        try {
            return TagParser.parseCompoundFully(snbt);
        } catch (CommandSyntaxException e) {
            throw new ToolException("invalid SNBT: " + e.getMessage() + ". Example: {Items:[{Slot:0b,id:\"minecraft:diamond\",count:3}]}");
        }
    }

    /** The block entity's data without id/position metadata, or null when the block has none. */
    public static CompoundTag read(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        return be == null ? null : be.saveWithoutMetadata(level.registryAccess());
    }

    /** Merges {@code patch} into the block entity at {@code pos}; returns the resulting data. */
    public static CompoundTag merge(ServerLevel level, BlockPos pos, CompoundTag patch) throws ToolException {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            BlockState state = level.getBlockState(pos);
            throw new ToolException("no block entity at (" + pos.toShortString() + "): " + BlockParser.toString(state)
                    + " holds no data. Containers, signs, banners, skulls, lecterns and the like do.");
        }
        CompoundTag current = be.saveWithoutMetadata(level.registryAccess());
        CompoundTag merged = current.copy();
        merged.merge(patch);
        be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), merged));
        be.setChanged();
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        return be.saveWithoutMetadata(level.registryAccess());
    }
}

package dev.octanebula.voxelmcp.world;

import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** Dimension lookup, bounds checks and block solidity. */
public final class Worlds {
    private Worlds() {}

    public static String id(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    public static List<String> ids(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) out.add(id(level));
        return out;
    }

    /** {@code null} or blank selects the overworld. Accepts "the_nether" or "minecraft:the_nether". */
    public static ServerLevel level(MinecraftServer server, String dimension) throws ToolException {
        if (dimension == null || dimension.isBlank()) return server.overworld();
        Identifier wanted = Identifier.tryParse(dimension.contains(":") ? dimension : "minecraft:" + dimension);
        if (wanted != null) {
            for (ServerLevel level : server.getAllLevels()) {
                if (level.dimension().identifier().equals(wanted)) return level;
            }
        }
        throw new ToolException("unknown dimension '" + dimension + "'; available: " + String.join(", ", ids(server)));
    }

    /**
     * Whether a block stops movement. 26.3 replaced {@code BlockState.blocksMotion()} with the
     * {@code #blocks_motion} tag; this keeps the old rule, which also covers modded blocks that
     * are not in the tag.
     */
    public static boolean blocksMotion(BlockState state) {
        return state.isSolid() && !state.is(Blocks.COBWEB) && !state.is(Blocks.BAMBOO_SAPLING);
    }

    public static void checkInBounds(ServerLevel level, BlockPos pos) throws ToolException {
        checkInBounds(level, pos, null);
    }

    /**
     * @param frame when given, the error names the local position the model passed and the
     *              local y range, since the world position means nothing to it
     */
    public static void checkInBounds(ServerLevel level, BlockPos pos, Frame frame) throws ToolException {
        if (level.isInWorldBounds(pos)) return;
        if (frame == null) {
            throw new ToolException("position (" + pos.toShortString() + ") is outside the world; y must be within ["
                    + level.getMinY() + ", " + level.getMaxY() + "] and |x|,|z| < 30000000");
        }
        BlockPos local = frame.toLocal(pos);
        throw new ToolException("local position (" + local.toShortString() + ") is outside the world; local y must be within ["
                + (level.getMinY() - frame.origin().getY()) + ", " + (level.getMaxY() - frame.origin().getY())
                + "] for this origin, and world |x|,|z| < 30000000");
    }
}

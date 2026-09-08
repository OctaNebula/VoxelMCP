package dev.octanebula.voxelmcp.tools;

import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.clipboard.Clipboard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

final class ClipboardSupport {
    private ClipboardSupport() {}

    /** Reads a local region into a clipboard (local orientation) on the server thread. */
    static Clipboard read(ToolContext ctx, Frame frame, Region region, BlockPos anchor, String source) throws ToolException {
        if (region.volume() > VoxelMcp.config().maxBlocksPerOperation) {
            throw new ToolException("region " + region.describe() + " is " + String.format("%,d", region.volume()) + " blocks; the limit is "
                    + String.format("%,d", VoxelMcp.config().maxBlocksPerOperation));
        }
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        int sx = region.sizeX(), sy = region.sizeY(), sz = region.sizeZ();
        return ServerThread.call(ctx.server(), 120, () -> {
            BlockState[] states = new BlockState[sx * sy * sz];
            BlockState air = Blocks.AIR.defaultBlockState();
            for (int z = 0; z < sz; z++) {
                for (int y = 0; y < sy; y++) {
                    for (int x = 0; x < sx; x++) {
                        BlockPos w = frame.toWorld(region.minX() + x, region.minY() + y, region.minZ() + z);
                        states[Clipboard.index(sx, sy, x, y, z)] = level.isInWorldBounds(w) ? frame.toLocal(level.getBlockState(w)) : air;
                    }
                }
            }
            return new Clipboard(sx, sy, sz, anchor.getX() - region.minX(), anchor.getY() - region.minY(), anchor.getZ() - region.minZ(), states, source);
        });
    }

    /** A direction name (local) as a unit step. */
    static BlockPos direction(String name) throws ToolException {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "north" -> new BlockPos(0, 0, -1);
            case "south" -> new BlockPos(0, 0, 1);
            case "east" -> new BlockPos(1, 0, 0);
            case "west" -> new BlockPos(-1, 0, 0);
            case "up" -> new BlockPos(0, 1, 0);
            case "down" -> new BlockPos(0, -1, 0);
            default -> throw new ToolException("direction must be north, south, east, west, up, or down; got '" + name + "'");
        };
    }

    /** Reads either an explicit [dx, dy, dz] 'offset' or 'direction' (+ optional 'distance'). */
    static BlockPos offsetArg(Args args, int defaultDistance) throws ToolException {
        boolean hasOffset = args.has("offset"), hasDirection = args.has("direction");
        if (hasOffset == hasDirection) throw new ToolException("give exactly one of 'offset' ([dx, dy, dz]) or 'direction'");
        if (hasOffset) return args.pos("offset");
        BlockPos d = direction(args.string("direction"));
        int distance = args.integer("distance", defaultDistance);
        return d.multiply(distance);
    }

}

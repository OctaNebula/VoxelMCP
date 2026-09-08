package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.clipboard.Clipboard;
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.SparseJob;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class MoveTool implements Tool {
    @Override
    public String name() {
        return "move";
    }

    @Override
    public String description() {
        return "Move a box by an offset, like WorldEdit //move: everything in it, air included, shifts, and the vacated space "
                + "is filled with 'leave' (air by default). Use it to nudge a build that landed in the wrong place. One undo step.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner of the box, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                opt("offset", Schema.array("[dx, dy, dz] to move by; use instead of 'direction'", Schema.integer(null))),
                opt("direction", Schema.enumOf("which way to move", "north", "south", "east", "west", "up", "down")),
                opt("distance", Schema.withDefault(Schema.integer("blocks to move when using 'direction'"), 1)),
                opt("leave", Schema.withDefault(Schema.string("block to leave behind"), "air")),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Region region = Region.fromArgs(args);
        BlockPos offset = ClipboardSupport.offsetArg(args, 1);
        if (offset.equals(BlockPos.ZERO)) throw new ToolException("the offset is zero");
        BlockState leave = BlockParser.parse(ctx.server(), args.string("leave", "air"));
        Clipboard clip = ClipboardSupport.read(ctx, frame, region, new BlockPos(region.minX(), region.minY(), region.minZ()), "move source");
        long n = clip.volume();
        if (n * 2 > dev.octanebula.voxelmcp.VoxelMcp.config().maxBlocksPerOperation) {
            throw new ToolException("moving " + String.format("%,d", n) + " blocks exceeds the per-operation limit");
        }
        long[] positions = new long[(int) (n * 2)];
        BlockState[] states = new BlockState[(int) (n * 2)];
        int i = 0;
        // clear the source first, then write the destination; overlapping cells end up with the moved block
        for (int z = 0; z < clip.sizeZ; z++) for (int y = 0; y < clip.sizeY; y++) for (int x = 0; x < clip.sizeX; x++) {
            positions[i] = BlockPos.asLong(region.minX() + x, region.minY() + y, region.minZ() + z);
            states[i++] = leave;
        }
        for (int z = 0; z < clip.sizeZ; z++) for (int y = 0; y < clip.sizeY; y++) for (int x = 0; x < clip.sizeX; x++) {
            positions[i] = BlockPos.asLong(region.minX() + x + offset.getX(), region.minY() + y + offset.getY(), region.minZ() + z + offset.getZ());
            states[i++] = clip.get(x, y, z);
        }
        String description = "move " + region.describe() + " by (" + offset.toShortString() + ")";
        EditStats stats = ctx.editor().run(new SparseJob(description, Worlds.level(ctx.server(), frame.dimension()), frame, positions, states,
                EditSupport.options(args, ctx)), ctx.session());
        JsonObject o = stats.toJson();
        Region dest = new Region(region.minX() + offset.getX(), region.minY() + offset.getY(), region.minZ() + offset.getZ(),
                region.maxX() + offset.getX(), region.maxY() + offset.getY(), region.maxZ() + offset.getZ());
        o.addProperty("destination", dest.describe());
        return ToolResult.text(stats.text() + "; now at " + dest.describe(), o);
    }
}

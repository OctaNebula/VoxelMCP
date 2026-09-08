package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.clipboard.Clipboard;
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.SparseJob;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class StackTool implements Tool {
    @Override
    public String name() {
        return "stack";
    }

    @Override
    public String description() {
        return "Repeat a box 'count' times in a direction, like WorldEdit //stack: columns along a colonnade, floors of a "
                + "tower, fence sections, window bays. Each copy is placed one box-length further (plus 'spacing'). Air in the box "
                + "is skipped unless 'paste_air'. One undo step.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner of the box to repeat, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                req("count", Schema.integer("number of copies to add")),
                opt("direction", Schema.enumOf("which way to repeat", "north", "south", "east", "west", "up", "down")),
                opt("offset", Schema.array("explicit step per copy [dx, dy, dz]; use instead of 'direction'", Schema.integer(null))),
                opt("spacing", Schema.withDefault(Schema.integer("gap in blocks between copies when using 'direction'"), 0)),
                opt("paste_air", Schema.withDefault(Schema.bool("also copy air cells"), false)),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Region region = Region.fromArgs(args);
        int count = args.integer("count");
        if (count < 1) throw new ToolException("count must be at least 1");
        BlockPos step;
        if (args.has("offset")) {
            step = args.pos("offset");
        } else if (args.has("direction")) {
            BlockPos d = ClipboardSupport.direction(args.string("direction"));
            int spacing = args.integer("spacing", 0);
            step = new BlockPos(d.getX() * (region.sizeX() + spacing), d.getY() * (region.sizeY() + spacing), d.getZ() * (region.sizeZ() + spacing));
        } else {
            throw new ToolException("give 'direction' or 'offset'");
        }
        if (step.equals(BlockPos.ZERO)) throw new ToolException("the step is zero");
        Clipboard clip = ClipboardSupport.read(ctx, frame, region, new BlockPos(region.minX(), region.minY(), region.minZ()), "stack source");
        boolean pasteAir = args.bool("paste_air", false);
        long per = pasteAir ? clip.volume() : clip.nonAir();
        if (per * count > dev.octanebula.voxelmcp.VoxelMcp.config().maxBlocksPerOperation) {
            throw new ToolException("that is " + String.format("%,d", per * count) + " blocks; the limit is "
                    + String.format("%,d", dev.octanebula.voxelmcp.VoxelMcp.config().maxBlocksPerOperation));
        }
        long[] positions = new long[(int) (per * count)];
        BlockState[] states = new BlockState[(int) (per * count)];
        int i = 0;
        for (int c = 1; c <= count; c++) {
            int ox = region.minX() + step.getX() * c, oy = region.minY() + step.getY() * c, oz = region.minZ() + step.getZ() * c;
            for (int z = 0; z < clip.sizeZ; z++) {
                for (int y = 0; y < clip.sizeY; y++) {
                    for (int x = 0; x < clip.sizeX; x++) {
                        BlockState s = clip.get(x, y, z);
                        if (!pasteAir && s.isAir()) continue;
                        positions[i] = BlockPos.asLong(ox + x, oy + y, oz + z);
                        states[i++] = s;
                    }
                }
            }
        }
        String description = "stack " + region.describe() + " x" + count + " step (" + step.toShortString() + ")" + EditSupport.maskSuffix(args);
        EditStats stats = ctx.editor().run(new SparseJob(description, Worlds.level(ctx.server(), frame.dimension()), frame, positions, states,
                EditSupport.options(args, ctx), EditSupport.mask(args, ctx)), ctx.session());
        JsonObject o = stats.toJson();
        o.addProperty("copies", count);
        o.addProperty("lastCopyMin", (region.minX() + step.getX() * count) + ", " + (region.minY() + step.getY() * count) + ", " + (region.minZ() + step.getZ() * count));
        return ToolResult.text(stats.text() + "; last copy's min corner at (" + o.get("lastCopyMin").getAsString() + ")", o);
    }
}

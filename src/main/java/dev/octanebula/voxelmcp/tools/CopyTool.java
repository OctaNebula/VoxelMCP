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
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.pattern.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class CopyTool implements Tool {
    @Override
    public String name() {
        return "copy";
    }

    @Override
    public String description() {
        return "Copy a box into your clipboard, like WorldEdit //copy. The 'anchor' is the block that will land on the paste "
                + "position (default: the box's minimum corner); pick something meaningful such as a door's floor block or a "
                + "trunk base. 'cut' also clears the box to air (one undo step). Directional blocks keep their local orientation.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive, local [x, y, z]", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                opt("anchor", Schema.array("local [x, y, z] that paste places at its 'at'; default: the minimum corner", Schema.integer(null))),
                opt("cut", Schema.withDefault(Schema.bool("clear the box to air after copying"), false))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Region region = Region.fromArgs(args);
        BlockPos anchor = args.has("anchor") ? args.pos("anchor") : new BlockPos(region.minX(), region.minY(), region.minZ());
        Clipboard clip = ClipboardSupport.read(ctx, frame, region, anchor, "copy of " + region.describe());
        ctx.clipboards().set(ctx.session(), clip);
        String text = "copied " + clip.describe();
        JsonObject o = new JsonObject();
        o.addProperty("width", clip.sizeX);
        o.addProperty("height", clip.sizeY);
        o.addProperty("depth", clip.sizeZ);
        o.addProperty("nonAir", clip.nonAir());
        if (args.bool("cut", false)) {
            EditStats stats = ctx.editor().run(new Job("cut " + region.describe(), Worlds.level(ctx.server(), frame.dimension()), frame, region, null,
                    new Pattern.Constant(Blocks.AIR.defaultBlockState(), "air"), null, EditSupport.options(args, ctx)), ctx.session());
            text += "; " + stats.text();
            o.addProperty("cleared", stats.changed());
        }
        return ToolResult.text(text, o);
    }
}

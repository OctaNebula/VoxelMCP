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
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.mask.Mask;
import dev.octanebula.voxelmcp.world.pattern.Pattern;
import net.minecraft.server.level.ServerLevel;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class ReplaceTool implements Tool {
    @Override
    public String name() {
        return "replace";
    }

    @Override
    public String description() {
        return "Replace the blocks matching a mask inside a box with a pattern, like WorldEdit //replace. Use it to change "
                + "materials, e.g. mask \"stone\" pattern \"^stone_bricks\", or texture a surface, e.g. mask \"#exposed stone_bricks\" "
                + "pattern \"80%stone_bricks,20%mossy_stone_bricks\". Same box arguments as fill.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive, local [x, y, z]", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                req("mask", Schema.string("which existing blocks to replace, e.g. \"stone\", \"stone,cobblestone\", \"##logs\", \"!air\"")),
                req("pattern", Schema.string("what to put there, e.g. \"cobblestone\" or \"^deepslate_bricks\"")),
                opt("physics", Schema.withDefault(Schema.bool("apply gravity, fluid flow and neighbour updates after placing"), false))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Region region = Region.fromArgs(args);
        Mask mask = Mask.parse(ctx.server(), args.string("mask"));
        Pattern pattern = Pattern.parse(ctx.server(), args.string("pattern"));
        boolean physics = args.bool("physics", false);
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        String description = "replace " + args.string("mask") + " with " + args.string("pattern") + " in " + region.describe();
        EditStats stats = ctx.editor().run(new Job(description, level, frame, region, null, pattern, mask, physics));
        return ToolResult.text(stats.text(), stats.toJson());
    }
}

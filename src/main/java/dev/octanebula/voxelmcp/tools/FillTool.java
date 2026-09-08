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

public final class FillTool implements Tool {
    @Override
    public String name() {
        return "fill";
    }

    @Override
    public String description() {
        return "Fill a box with a pattern, like WorldEdit //set. Corners are inclusive local coordinates; give 'to' or 'size'. "
                + "mode 'solid' (default) fills everything, 'walls' only the four vertical sides, 'faces' all six sides, "
                + "leaving the interior untouched. With a mask only matching blocks are replaced (see the server instructions "
                + "for pattern and mask syntax). Physics is off unless asked for.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive, local [x, y, z]", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                req("pattern", Schema.string("what to place, e.g. \"stone_bricks\" or \"70%stone_bricks,30%cracked_stone_bricks\"")),
                opt("mask", Schema.string("only replace existing blocks matching this, e.g. \"air\" to fill only empty space or \"#existing\" to leave air alone")),
                opt("mode", Schema.withDefault(Schema.enumOf("solid, walls, or faces", "solid", "walls", "faces"), "solid")),
                opt("physics", Schema.withDefault(Schema.bool("apply gravity, fluid flow and neighbour updates after placing"), false))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Region region = Region.fromArgs(args);
        Pattern pattern = Pattern.parse(ctx.server(), args.string("pattern"));
        Mask mask = args.has("mask") ? Mask.parse(ctx.server(), args.string("mask")) : null;
        String mode = args.string("mode", "solid").toLowerCase();
        Job.ShapeFilter shape = switch (mode) {
            case "solid" -> null;
            case "walls" -> region::onWalls;
            case "faces" -> region::onFaces;
            default -> throw new ToolException("mode must be solid, walls, or faces; got '" + mode + "'");
        };
        boolean physics = args.bool("physics", false);
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        String description = "fill " + mode + " " + region.describe() + " with " + args.string("pattern")
                + (mask != null ? " where " + args.string("mask") : "");
        EditStats stats = ctx.editor().run(new Job(description, level, frame, region, shape, pattern, mask, physics));
        return ToolResult.text(stats.text(), stats.toJson());
    }
}

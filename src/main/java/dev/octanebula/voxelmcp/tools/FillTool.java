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
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.mask.Mask;
import dev.octanebula.voxelmcp.world.pattern.Pattern;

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
                + "leaving the interior untouched. With a mask only matching blocks are replaced.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive, local [x, y, z]", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                EditSupport.patternProp("\"stone_bricks\" or \"70%stone_bricks,30%cracked_stone_bricks\""),
                EditSupport.maskProp(),
                opt("mode", Schema.withDefault(Schema.enumOf("solid, walls, or faces", "solid", "walls", "faces"), "solid")),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Region region = Region.fromArgs(args);
        Pattern pattern = EditSupport.pattern(args, ctx);
        Mask mask = EditSupport.mask(args, ctx);
        String mode = args.string("mode", "solid").toLowerCase();
        Job.ShapeFilter shape = switch (mode) {
            case "solid" -> null;
            case "walls" -> region::onWalls;
            case "faces" -> region::onFaces;
            default -> throw new ToolException("mode must be solid, walls, or faces; got '" + mode + "'");
        };
        String description = "fill " + mode + " " + region.describe() + " with " + args.string("pattern") + EditSupport.maskSuffix(args);
        return EditSupport.run(ctx, description, frame, region, shape, pattern, mask, EditSupport.options(args, ctx));
    }
}

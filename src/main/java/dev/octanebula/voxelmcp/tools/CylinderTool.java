package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.shape.Shapes;
import net.minecraft.core.BlockPos;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class CylinderTool implements Tool {
    @Override
    public String name() {
        return "cylinder";
    }

    @Override
    public String description() {
        return "Place a vertical cylinder standing on a base block, like WorldEdit //cyl: towers, pillars, wells, round rooms. "
                + "'radius' or 'radii' [x, z] for an ellipse; a negative height extends downward. 'hollow' keeps the wall only, "
                + "so a hollow cylinder plus a disc (height 1) on top is a round tower.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("base", Schema.array("centre of the bottom layer, local [x, y, z]", Schema.integer(null))),
                opt("radius", Schema.number("radius in blocks (use this or 'radii')")),
                opt("radii", Schema.array("per-axis radii [x, z]", Schema.number(null))),
                req("height", Schema.integer("number of layers; negative goes down from the base")),
                EditSupport.patternProp("\"stone_bricks\""),
                EditSupport.hollowProp(),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        BlockPos base = args.pos("base");
        double rx, rz;
        if (args.has("radii") == args.has("radius")) throw new ToolException("give exactly one of 'radius' or 'radii'");
        if (args.has("radius")) {
            rx = rz = args.number("radius");
        } else {
            double[] r = args.numbers("radii", 2);
            rx = r[0];
            rz = r[1];
        }
        if (rx < 0 || rz < 0) throw new ToolException("radii must be 0 or more");
        int height = args.integer("height");
        if (height == 0) throw new ToolException("height must not be 0");
        boolean hollow = args.bool("hollow", false);
        String description = (hollow ? "hollow " : "") + "cylinder r=" + (args.has("radius") ? rx : rx + "/" + rz) + " h=" + height
                + " at (" + base.toShortString() + ") of " + args.string("pattern");
        return EditSupport.runShape(args, ctx, description, Shapes.cylinder(base, rx, rz, height, hollow));
    }
}

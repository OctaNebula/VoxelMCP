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

public final class SphereTool implements Tool {
    @Override
    public String name() {
        return "sphere";
    }

    @Override
    public String description() {
        return "Place a sphere or ellipsoid centred on a block, like WorldEdit //sphere. Give 'radius' for a sphere or 'radii' "
                + "[x, y, z] for an ellipsoid; a radius of 0 is one block. 'hollow' keeps a one-block shell, good for domes when "
                + "combined with a mask or a later cut.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("center", Schema.array("centre block, local [x, y, z]", Schema.integer(null))),
                opt("radius", Schema.number("radius in blocks (use this or 'radii')")),
                opt("radii", Schema.array("per-axis radii [x, y, z] for an ellipsoid", Schema.number(null))),
                EditSupport.patternProp("\"glass\" or \"50%stone,50%cobblestone\""),
                EditSupport.hollowProp(),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        BlockPos center = args.pos("center");
        double rx, ry, rz;
        if (args.has("radii") == args.has("radius")) throw new ToolException("give exactly one of 'radius' or 'radii'");
        if (args.has("radius")) {
            rx = ry = rz = args.number("radius");
        } else {
            double[] r = args.numbers("radii", 3);
            rx = r[0];
            ry = r[1];
            rz = r[2];
        }
        if (rx < 0 || ry < 0 || rz < 0) throw new ToolException("radii must be 0 or more");
        boolean hollow = args.bool("hollow", false);
        String description = (hollow ? "hollow " : "") + "sphere r=" + (args.has("radius") ? rx : rx + "/" + ry + "/" + rz)
                + " at (" + center.toShortString() + ") of " + args.string("pattern");
        return EditSupport.runShape(args, ctx, description, Shapes.sphere(center, rx, ry, rz, hollow));
    }
}

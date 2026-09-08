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

public final class LineTool implements Tool {
    @Override
    public String name() {
        return "line";
    }

    @Override
    public String description() {
        return "Place a straight line of blocks between two points, like WorldEdit //line: beams, diagonal braces, cables, "
                + "sloped supports. 'thickness' is a radius around the line; 0 is a single block wide.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("start, local [x, y, z]", Schema.integer(null))),
                req("to", Schema.array("end, local [x, y, z]", Schema.integer(null))),
                opt("thickness", Schema.withDefault(Schema.number("radius around the line in blocks"), 0)),
                EditSupport.patternProp("\"oak_log[axis=x]\""),
                EditSupport.hollowProp(),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        BlockPos from = args.pos("from"), to = args.pos("to");
        double thickness = args.number("thickness", 0);
        if (thickness < 0) throw new ToolException("thickness must be 0 or more");
        boolean hollow = args.bool("hollow", false);
        String description = "line (" + from.toShortString() + ") to (" + to.toShortString() + ")"
                + (thickness > 0 ? " thickness " + thickness : "") + " of " + args.string("pattern");
        return EditSupport.runShape(args, ctx, description, Shapes.line(from, to, thickness, hollow));
    }
}

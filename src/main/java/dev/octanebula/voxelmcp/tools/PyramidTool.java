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

import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class PyramidTool implements Tool {
    @Override
    public String name() {
        return "pyramid";
    }

    @Override
    public String description() {
        return "Place a square stepped pyramid with its base centred on a block, like WorldEdit //pyramid. 'size' is the number "
                + "of layers; the base is 2*size-1 wide. Also handy for roofs: a hollow pyramid is the outer ring of each layer.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("base", Schema.array("centre of the bottom layer, local [x, y, z]", Schema.integer(null))),
                req("size", Schema.integer("number of layers (height); base width is 2*size-1")),
                EditSupport.patternProp("\"sandstone\""),
                EditSupport.hollowProp(),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        BlockPos base = args.pos("base");
        int size = args.integer("size");
        if (size < 1) throw new ToolException("size must be at least 1");
        boolean hollow = args.bool("hollow", false);
        String description = (hollow ? "hollow " : "") + "pyramid size=" + size + " at (" + base.toShortString() + ") of " + args.string("pattern");
        return EditSupport.runShape(args, ctx, description, Shapes.pyramid(base, size, hollow));
    }
}

package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.expr.Expression;
import dev.octanebula.voxelmcp.world.expr.ExpressionException;
import dev.octanebula.voxelmcp.world.shape.Shapes;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class GenerateTool implements Tool {
    @Override
    public String name() {
        return "generate";
    }

    @Override
    public String description() {
        return "Place the pattern at every block of a box where an expression is true (> 0), like WorldEdit //generate. "
                + "Use it for terrain, organic shapes, cones, tori, arches, anything a formula describes. Expression syntax is "
                + "WorldEdit's: x, y, z; + - * / % ^; comparisons; && || !; cond ? a : b; a = ...; sequences with ';'; "
                + "functions sin cos tan sqrt abs floor ceil round min max atan2 exp log random and noise "
                + "perlin(seed,x,y,z,frequency,octaves,persistence), voronoi(seed,x,y,z,frequency), ridgedmulti(seed,x,y,z,frequency,octaves). "
                + "By default x, y, z run from -1 to 1 across the box ('unit'); 'center' gives blocks from the box centre; "
                + "'local' gives plain local coordinates. Examples: unit sphere \"x^2+y^2+z^2 < 1\"; rolling hills in local coords "
                + "\"y < 4 + perlin(1, x, 0, z, 0.05, 3, 0.5) * 6\"; a cone \"sqrt(x^2+z^2) < (1-y)/2\".";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner of the box, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive, local [x, y, z]", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                req("expression", Schema.string("true (> 0) where a block goes")),
                opt("coordinates", Schema.withDefault(Schema.enumOf("what x, y, z mean inside the expression", "unit", "center", "local"), "unit")),
                EditSupport.patternProp("\"stone\" or \"70%grass_block,30%moss_block\""),
                EditSupport.hollowProp(),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Region region = Region.fromArgs(args);
        Expression expression;
        try {
            expression = Expression.compile(args.string("expression"));
        } catch (ExpressionException e) {
            throw new ToolException(e.getMessage());
        }
        Shapes.Coords coords;
        try {
            coords = Shapes.Coords.parse(args.string("coordinates", "unit"));
        } catch (IllegalArgumentException e) {
            throw new ToolException(e.getMessage());
        }
        boolean hollow = args.bool("hollow", false);
        String description = (hollow ? "hollow " : "") + "generate \"" + expression + "\" (" + coords.name().toLowerCase() + ") in "
                + region.describe() + " of " + args.string("pattern");
        return EditSupport.runShape(args, ctx, description, Shapes.generate(region, expression, coords, hollow));
    }
}

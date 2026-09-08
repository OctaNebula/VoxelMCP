package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.edit.EditOptions;
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.mask.Mask;
import dev.octanebula.voxelmcp.world.pattern.Pattern;
import dev.octanebula.voxelmcp.world.shape.Shape;
import net.minecraft.server.level.ServerLevel;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

/** The arguments and plumbing every editing tool shares: pattern, mask, updates, physics. */
final class EditSupport {
    private EditSupport() {}

    static Schema.Prop patternProp(String example) {
        return req("pattern", Schema.string("what to place, e.g. " + example + " (WorldEdit pattern syntax, see instructions)"));
    }

    static Schema.Prop maskProp() {
        return opt("mask", Schema.string("only replace existing blocks matching this, e.g. \"air\" to fill only empty space or \"#existing\" to leave air alone"));
    }

    static Schema.Prop hollowProp() {
        return opt("hollow", Schema.withDefault(Schema.bool("only the one-block-thick shell"), false));
    }

    static Schema.Prop updatesProp() {
        return opt("updates", Schema.enumOf("'connect' lets fences, walls and stair corners connect but may pop fragile neighbours; "
                + "'none' touches nothing else and keeps any block anywhere. Default: the session setting (see edit_settings)", "connect", "none"));
    }

    static Schema.Prop physicsProp() {
        return opt("physics", Schema.bool("apply gravity, fluid flow, redstone and neighbour updates after placing. Default: the session setting"));
    }

    static EditOptions options(Args args, ToolContext ctx) throws ToolException {
        EditOptions d = ctx.editor().defaults();
        EditOptions.Updates updates = d.updates();
        if (args.has("updates")) {
            try {
                updates = EditOptions.Updates.parse(args.string("updates"));
            } catch (IllegalArgumentException e) {
                throw new ToolException(e.getMessage());
            }
        }
        boolean physics = args.bool("physics", d.physics());
        if (physics && updates == EditOptions.Updates.NONE) {
            throw new ToolException("physics needs block updates; use updates 'connect' with physics, or drop physics");
        }
        return new EditOptions(updates, physics);
    }

    static Pattern pattern(Args args, ToolContext ctx) throws ToolException {
        return Pattern.parse(ctx.server(), args.string("pattern"));
    }

    static Mask mask(Args args, ToolContext ctx) throws ToolException {
        return args.has("mask") ? Mask.parse(ctx.server(), args.string("mask")) : null;
    }

    static String maskSuffix(Args args) throws ToolException {
        return args.has("mask") ? " where " + args.string("mask") : "";
    }

    /** Runs a shape with the standard pattern/mask/options arguments. */
    static ToolResult runShape(Args args, ToolContext ctx, String description, Shape shape) throws ToolException {
        Frame frame = ctx.frame();
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        EditStats stats = ctx.editor().run(new Job(description + maskSuffix(args), level, frame, shape.bounds(), shape.filter(),
                pattern(args, ctx), mask(args, ctx), options(args, ctx), shape.center(), shape.lineAxis()), ctx.session());
        return ToolResult.text(stats.text(), stats.toJson());
    }

    /** Runs a job over {@code region} filtered by {@code shape} and formats the result. */
    static ToolResult run(ToolContext ctx, String description, Frame frame, Region region, Job.ShapeFilter shape,
                          Pattern pattern, Mask mask, EditOptions options) throws ToolException {
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        EditStats stats = ctx.editor().run(new Job(description, level, frame, region, shape, pattern, mask, options), ctx.session());
        JsonObject o = stats.toJson();
        return ToolResult.text(stats.text(), o);
    }
}

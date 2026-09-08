package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.edit.EditOptions;
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.pattern.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class SetBlockTool implements Tool {
    @Override
    public String name() {
        return "set_block";
    }

    @Override
    public String description() {
        return "Place one block at a local position, replacing whatever is there. Block-state directions are local. For anything larger than a handful of blocks use fill or the shape tools.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("x", Schema.integer("local X")),
                req("y", Schema.integer("local Y")),
                req("z", Schema.integer("local Z")),
                req("block", Schema.string("block in command syntax, e.g. \"stone\" or \"oak_stairs[facing=north]\"")),
                opt("data", Schema.string("optional SNBT block entity data to merge after placing, e.g. chest contents or sign text")),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        int lx = args.integer("x"), ly = args.integer("y"), lz = args.integer("z");
        BlockPos local = new BlockPos(lx, ly, lz);
        BlockPos world = frame.toWorld(local);
        if (args.string("block").contains("=auto") || args.string("block").contains("=inward") || args.string("block").contains("=outward")) {
            throw new ToolException("auto orientation (facing=inward/outward, half=auto, axis=auto) needs a shape; use fill or a shape tool, or give the facing explicitly");
        }
        BlockState state = BlockParser.parse(ctx.server(), args.string("block"));
        EditOptions options = EditSupport.options(args, ctx);
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        String before = ServerThread.call(ctx.server(), 10, () -> {
            Worlds.checkInBounds(level, world, frame);
            return BlockParser.toString(frame.toLocal(level.getBlockState(world)));
        });
        String description = "set_block " + args.string("block") + " at (" + lx + ", " + ly + ", " + lz + ")";
        ctx.editor().run(new Job(description, level, frame, Region.of(local, local), null, new Pattern.Constant(state, args.string("block")), null, options), ctx.session());
        String after = ServerThread.call(ctx.server(), 10, () -> BlockParser.toString(frame.toLocal(level.getBlockState(world))));
        JsonObject o = new JsonObject();
        o.addProperty("before", before);
        o.addProperty("after", after);
        String dataNote = "";
        if (args.has("data")) {
            var patch = dev.octanebula.voxelmcp.world.BlockEntities.parse(args.string("data"));
            var result = ServerThread.call(ctx.server(), 10, () -> dev.octanebula.voxelmcp.world.BlockEntities.merge(level, world, patch));
            o.addProperty("data", result.toString());
            dataNote = " with data " + result;
        }
        return ToolResult.text("placed " + after + " at (" + lx + ", " + ly + ", " + lz + ") (was " + before + ")" + dataNote, o);
    }
}

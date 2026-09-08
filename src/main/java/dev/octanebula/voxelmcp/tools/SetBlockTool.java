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
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class SetBlockTool implements Tool {
    @Override
    public String name() {
        return "set_block";
    }

    @Override
    public String description() {
        return "Place one block at a local position, replacing whatever is there. Block-state directions are local. For anything larger than a handful of blocks use the bulk tools instead.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("x", Schema.integer("local X")),
                req("y", Schema.integer("local Y")),
                req("z", Schema.integer("local Z")),
                req("block", Schema.string("block in command syntax, e.g. \"stone\" or \"oak_stairs[facing=north]\""))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        int lx = args.integer("x"), ly = args.integer("y"), lz = args.integer("z");
        BlockPos pos = frame.toWorld(lx, ly, lz);
        String blockString = args.string("block");
        return ServerThread.call(ctx.server(), 10, () -> {
            ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
            Worlds.checkInBounds(level, pos, frame);
            BlockState state = frame.toWorld(BlockParser.parse(ctx.server(), blockString));
            String before = BlockParser.toString(frame.toLocal(level.getBlockState(pos)));
            level.setBlock(pos, state, Block.UPDATE_ALL);
            String after = BlockParser.toString(frame.toLocal(level.getBlockState(pos)));
            JsonObject o = new JsonObject();
            o.addProperty("before", before);
            o.addProperty("after", after);
            return ToolResult.text("placed " + after + " at (" + lx + ", " + ly + ", " + lz + ") (was " + before + ")", o);
        });
    }
}

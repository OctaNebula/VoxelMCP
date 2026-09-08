package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class GetBlockTool implements Tool {
    @Override
    public String name() {
        return "get_block";
    }

    @Override
    public String description() {
        return "Read the block at one world position. Returns the block in command syntax, e.g. oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false].";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("x", Schema.integer("world X")),
                req("y", Schema.integer("world Y")),
                req("z", Schema.integer("world Z")),
                opt("dimension", Schema.string("overworld (default), the_nether, or the_end"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        BlockPos pos = new BlockPos(args.integer("x"), args.integer("y"), args.integer("z"));
        String dimension = args.string("dimension", null);
        return ServerThread.call(ctx.server(), 10, () -> {
            ServerLevel level = Worlds.level(ctx.server(), dimension);
            Worlds.checkInBounds(level, pos);
            String block = BlockParser.toString(level.getBlockState(pos));
            JsonObject o = new JsonObject();
            o.addProperty("block", block);
            return ToolResult.text(block, o);
        });
    }
}

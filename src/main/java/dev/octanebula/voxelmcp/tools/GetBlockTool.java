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

import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class GetBlockTool implements Tool {
    @Override
    public String name() {
        return "get_block";
    }

    @Override
    public String description() {
        return "Read the block at one local position. Returns it in command syntax with directions in local terms, e.g. oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=false].";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("x", Schema.integer("local X")),
                req("y", Schema.integer("local Y")),
                req("z", Schema.integer("local Z"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        BlockPos pos = frame.toWorld(args.integer("x"), args.integer("y"), args.integer("z"));
        return ServerThread.call(ctx.server(), 10, () -> {
            ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
            Worlds.checkInBounds(level, pos, frame);
            String block = BlockParser.toString(frame.toLocal(level.getBlockState(pos)));
            boolean hasData = level.getBlockEntity(pos) != null;
            JsonObject o = new JsonObject();
            o.addProperty("block", block);
            o.addProperty("hasData", hasData);
            return ToolResult.text(block + (hasData ? " (has block entity data; block_entity get reads it)" : ""), o);
        });
    }
}

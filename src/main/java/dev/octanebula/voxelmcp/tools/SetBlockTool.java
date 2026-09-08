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
import net.minecraft.world.level.block.Block;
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
        return "Place one block at a world position, replacing whatever is there. For anything larger than a handful of blocks use the bulk tools instead.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("x", Schema.integer("world X")),
                req("y", Schema.integer("world Y")),
                req("z", Schema.integer("world Z")),
                req("block", Schema.string("block in command syntax, e.g. \"stone\" or \"oak_stairs[facing=north]\"")),
                opt("dimension", Schema.string("overworld (default), the_nether, or the_end"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        BlockPos pos = new BlockPos(args.integer("x"), args.integer("y"), args.integer("z"));
        String blockString = args.string("block");
        String dimension = args.string("dimension", null);
        return ServerThread.call(ctx.server(), 10, () -> {
            ServerLevel level = Worlds.level(ctx.server(), dimension);
            Worlds.checkInBounds(level, pos);
            BlockState state = BlockParser.parse(ctx.server(), blockString);
            String before = BlockParser.toString(level.getBlockState(pos));
            level.setBlock(pos, state, Block.UPDATE_ALL);
            String after = BlockParser.toString(level.getBlockState(pos));
            JsonObject o = new JsonObject();
            o.addProperty("before", before);
            o.addProperty("after", after);
            return ToolResult.text("placed " + after + " at " + pos.toShortString() + " (was " + before + ")", o);
        });
    }
}

package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.BlockEntities;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import java.util.Locale;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class BlockEntityTool implements Tool {
    @Override
    public String name() {
        return "block_entity";
    }

    @Override
    public String description() {
        return "Read or merge the data behind a block (SNBT, the vanilla /data format): chest and barrel contents, sign text, banner "
                + "patterns, lectern books, jukebox discs, beehives, spawners, command blocks. 'get' returns the current data; "
                + "'merge' applies your compound on top of it, like /data merge block. For the common cases set_sign and "
                + "set_container are simpler. Contents are not part of undo; undo restores blocks only.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("action", Schema.enumOf("get or merge", "get", "merge")),
                req("x", Schema.integer("local X")),
                req("y", Schema.integer("local Y")),
                req("z", Schema.integer("local Z")),
                opt("data", Schema.string("SNBT compound to merge, e.g. {Items:[{Slot:0b,id:\"minecraft:diamond\",count:3}]}"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        String action = args.string("action").toLowerCase(Locale.ROOT);
        int lx = args.integer("x"), ly = args.integer("y"), lz = args.integer("z");
        BlockPos world = frame.toWorld(lx, ly, lz);
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        CompoundTag patch = action.equals("merge") ? BlockEntities.parse(args.string("data")) : null;
        if (action.equals("merge") && patch.isEmpty()) throw new ToolException("'data' is empty");
        return ServerThread.call(ctx.server(), 10, () -> {
            Worlds.checkInBounds(level, world, frame);
            String block = BlockParser.toString(frame.toLocal(level.getBlockState(world)));
            CompoundTag result;
            if (action.equals("get")) {
                result = BlockEntities.read(level, world);
                if (result == null) {
                    return ToolResult.text(block + " at (" + lx + ", " + ly + ", " + lz + ") has no block entity data");
                }
            } else if (action.equals("merge")) {
                result = BlockEntities.merge(level, world, patch);
            } else {
                throw new ToolException("action must be get or merge");
            }
            JsonObject o = new JsonObject();
            o.addProperty("block", block);
            o.addProperty("data", result.toString());
            return ToolResult.text(block + " at (" + lx + ", " + ly + ", " + lz + "): " + result, o);
        });
    }
}

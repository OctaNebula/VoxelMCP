package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.edit.EditOptions;
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.SparseJob;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class SetBlocksTool implements Tool {
    @Override
    public String name() {
        return "set_blocks";
    }

    @Override
    public String description() {
        return "Place many individual blocks in one call, as one undo step: detail work, pixel art, or output computed by your own "
                + "code. Each entry is [x, y, z, block] with the block as a command-syntax string, or [x, y, z, i] indexing the "
                + "'palette' array to keep the payload small. Later entries at the same position win. For solid regions and "
                + "shapes prefer fill, sphere and the other bulk tools; for anything procedural at scale prefer run_script.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject entry = new JsonObject();
        entry.addProperty("type", "array");
        entry.addProperty("description", "[x, y, z, block] or [x, y, z, paletteIndex]");
        return Schema.object(
                req("blocks", Schema.array("entries to place, local coordinates", entry)),
                opt("palette", Schema.array("block strings referenced by index from entries, e.g. [\"stone\", \"oak_stairs[facing=north]\"]", Schema.string(null))),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        EditOptions options = EditSupport.options(args, ctx);
        JsonElement blocksEl = args.raw().get("blocks");
        if (blocksEl == null || !blocksEl.isJsonArray()) throw new ToolException("'blocks' must be an array of [x, y, z, block] entries");
        List<BlockState> palette = new ArrayList<>();
        if (args.has("palette")) {
            JsonElement pe = args.raw().get("palette");
            if (!pe.isJsonArray()) throw new ToolException("'palette' must be an array of block strings");
            for (JsonElement e : pe.getAsJsonArray()) {
                if (!(e instanceof JsonPrimitive p) || !p.isString()) throw new ToolException("'palette' entries must be block strings");
                palette.add(BlockParser.parse(ctx.server(), p.getAsString()));
            }
        }
        Map<String, BlockState> parsed = new HashMap<>();
        Long2ObjectLinkedOpenHashMap<BlockState> buffer = new Long2ObjectLinkedOpenHashMap<>();
        long cap = VoxelMcp.config().maxBlocksPerOperation;
        int n = 0;
        for (JsonElement e : blocksEl.getAsJsonArray()) {
            n++;
            if (!e.isJsonArray() || e.getAsJsonArray().size() != 4) {
                throw new ToolException("entry " + n + " must be [x, y, z, block]; got " + e);
            }
            JsonArray a = e.getAsJsonArray();
            int x = intAt(a, 0, n), y = intAt(a, 1, n), z = intAt(a, 2, n);
            JsonElement b = a.get(3);
            BlockState state;
            if (b instanceof JsonPrimitive p && p.isNumber()) {
                int idx = p.getAsInt();
                if (idx < 0 || idx >= palette.size()) {
                    throw new ToolException("entry " + n + " uses palette index " + idx + " but the palette has " + palette.size() + " entries");
                }
                state = palette.get(idx);
            } else if (b instanceof JsonPrimitive p && p.isString()) {
                String s = p.getAsString();
                if (s.contains("=auto") || s.contains("=inward") || s.contains("=outward")) {
                    throw new ToolException("entry " + n + ": auto orientation needs a shape; give facing explicitly in set_blocks");
                }
                state = parsed.get(s);
                if (state == null) {
                    state = BlockParser.parse(ctx.server(), s);
                    parsed.put(s, state);
                }
            } else {
                throw new ToolException("entry " + n + ": the 4th element must be a block string or a palette index");
            }
            long key = BlockPos.asLong(x, y, z);
            buffer.remove(key); // keep insertion order = last write wins and lands last
            buffer.put(key, state);
            if (buffer.size() > cap) throw new ToolException("more than " + cap + " blocks in one call; split it up");
        }
        if (buffer.isEmpty()) throw new ToolException("'blocks' is empty");
        long[] positions = new long[buffer.size()];
        BlockState[] states = new BlockState[buffer.size()];
        int i = 0;
        for (var it = buffer.long2ObjectEntrySet().fastIterator(); it.hasNext(); ) {
            var en = it.next();
            positions[i] = en.getLongKey();
            states[i++] = en.getValue();
        }
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        String description = "set_blocks (" + positions.length + " blocks)";
        EditStats stats = ctx.editor().run(new SparseJob(description, level, frame, positions, states, options), ctx.session());
        return ToolResult.text(stats.text(), stats.toJson());
    }

    private static int intAt(JsonArray a, int i, int entry) throws ToolException {
        JsonElement e = a.get(i);
        if (!(e instanceof JsonPrimitive p) || !p.isNumber() || p.getAsDouble() != Math.rint(p.getAsDouble())) {
            throw new ToolException("entry " + entry + ": coordinate " + i + " must be an integer, got " + e);
        }
        return (int) p.getAsDouble();
    }
}

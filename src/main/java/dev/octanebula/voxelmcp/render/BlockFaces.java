package dev.octanebula.voxelmcp.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.octanebula.voxelmcp.VoxelMcp;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Which texture each block face uses and how it is tinted, baked from the Minecraft models at
 * build time ({@code assets/voxelmcp/block_faces.json}), with average colours as a fallback
 * when the textures themselves are unavailable.
 */
public final class BlockFaces {
    /** A face: texture name (e.g. {@code block/stone}), tint as 0xRRGGBB or -1, and the average colour fallback. */
    public record Face(String texture, int tint) {
    }

    public record Entry(Face top, Face side, Face bottom, int avgTop, int avgSide, int opacity) {
    }

    private static final Map<String, Entry> TABLE = load();
    private static final Map<Block, Entry> CACHE = new HashMap<>();

    private BlockFaces() {}

    private static Map<String, Entry> load() {
        Map<String, Entry> map = new HashMap<>();
        try (InputStream in = BlockFaces.class.getResourceAsStream("/assets/voxelmcp/block_faces.json")) {
            if (in == null) {
                VoxelMcp.LOGGER.warn("block_faces.json missing; renders will use map colours only");
                return map;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                JsonArray avg = o.getAsJsonArray("avg");
                JsonArray up = avg.get(0).getAsJsonArray(), side = avg.get(1).getAsJsonArray();
                map.put(e.getKey(), new Entry(face(o.getAsJsonArray("top")), face(o.getAsJsonArray("side")), face(o.getAsJsonArray("bottom")),
                        rgb(up), rgb(side), Math.min(up.get(3).getAsInt(), side.get(3).getAsInt())));
            }
        } catch (Exception ex) {
            VoxelMcp.LOGGER.warn("could not read block_faces.json", ex);
        }
        return map;
    }

    private static Face face(JsonArray a) {
        int tint = -1;
        if (a.size() > 1 && !a.get(1).isJsonNull()) tint = rgb(a.get(1).getAsJsonArray());
        return new Face(a.get(0).getAsString(), tint);
    }

    private static int rgb(JsonArray a) {
        return (a.get(0).getAsInt() << 16) | (a.get(1).getAsInt() << 8) | a.get(2).getAsInt();
    }

    public static synchronized Entry of(BlockState state) {
        Block block = state.getBlock();
        Entry e = CACHE.get(block);
        if (e == null) {
            String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
            e = TABLE.get(path);
            if (e == null) {
                int c = block.defaultMapColor().col;
                Face f = new Face(null, -1);
                e = new Entry(f, f, f, c, c, 100);
            }
            CACHE.put(block, e);
        }
        return e;
    }
}

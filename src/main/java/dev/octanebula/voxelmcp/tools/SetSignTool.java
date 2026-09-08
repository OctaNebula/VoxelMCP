package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonElement;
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
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.SignBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class SetSignTool implements Tool {
    private static final List<String> COLORS = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

    @Override
    public String name() {
        return "set_sign";
    }

    @Override
    public String description() {
        return "Write text on an existing sign or hanging sign (place e.g. oak_sign[rotation=8] or oak_wall_sign[facing=north] first). "
                + "Up to four lines per side; missing lines are blanked. Optional dye colour, glow, and waxing so players cannot edit it.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("x", Schema.integer("local X")),
                req("y", Schema.integer("local Y")),
                req("z", Schema.integer("local Z")),
                req("lines", Schema.array("up to 4 lines of plain text", Schema.string(null))),
                opt("side", Schema.withDefault(Schema.enumOf("which face", "front", "back"), "front")),
                opt("color", Schema.enumOf("dye colour of the text", COLORS.toArray(new String[0]))),
                opt("glowing", Schema.withDefault(Schema.bool("glow ink"), false)),
                opt("waxed", Schema.withDefault(Schema.bool("lock the sign against in-game editing"), false))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        int lx = args.integer("x"), ly = args.integer("y"), lz = args.integer("z");
        JsonElement le = args.raw().get("lines");
        if (le == null || !le.isJsonArray() || le.getAsJsonArray().size() > 4) throw new ToolException("'lines' must be an array of up to 4 strings");
        List<String> lines = new ArrayList<>();
        for (JsonElement e : le.getAsJsonArray()) {
            if (!e.isJsonPrimitive()) throw new ToolException("each line must be a string");
            lines.add(e.getAsString());
        }
        while (lines.size() < 4) lines.add("");
        String side = args.string("side", "front").toLowerCase(Locale.ROOT);
        if (!side.equals("front") && !side.equals("back")) throw new ToolException("side must be front or back");
        String color = args.has("color") ? args.string("color").toLowerCase(Locale.ROOT) : null;
        if (color != null && !COLORS.contains(color)) throw new ToolException("color must be one of " + String.join(", ", COLORS));
        boolean glowing = args.bool("glowing", false), waxed = args.bool("waxed", false);

        CompoundTag text = new CompoundTag();
        ListTag messages = new ListTag();
        for (String l : lines) messages.add(StringTag.valueOf(l));
        text.put("messages", messages);
        text.putBoolean("has_glowing_text", glowing);
        if (color != null) text.putString("color", color);
        CompoundTag patch = new CompoundTag();
        patch.put(side + "_text", text);
        patch.putBoolean("is_waxed", waxed);

        BlockPos world = frame.toWorld(lx, ly, lz);
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        return ServerThread.call(ctx.server(), 10, () -> {
            Worlds.checkInBounds(level, world, frame);
            if (!(level.getBlockEntity(world) instanceof SignBlockEntity)) {
                throw new ToolException("no sign at (" + lx + ", " + ly + ", " + lz + "): found " + BlockParser.toString(frame.toLocal(level.getBlockState(world)))
                        + ". Place a sign first, e.g. set_block with oak_sign[rotation=8] (standing, rotation 0-15) or oak_wall_sign[facing=north].");
            }
            CompoundTag result = BlockEntities.merge(level, world, patch);
            JsonObject o = new JsonObject();
            o.addProperty("data", result.toString());
            return ToolResult.text("sign at (" + lx + ", " + ly + ", " + lz + ") " + side + " now reads: " + String.join(" / ", lines).replaceAll("( / )+$", ""), o);
        });
    }
}

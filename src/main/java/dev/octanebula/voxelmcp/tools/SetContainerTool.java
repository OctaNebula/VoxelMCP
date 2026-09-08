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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;

import java.util.ArrayList;
import java.util.List;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class SetContainerTool implements Tool {
    @Override
    public String name() {
        return "set_container";
    }

    @Override
    public String description() {
        return "Put items into an existing container block: chest, barrel, shulker box, hopper, dispenser, dropper, furnace, "
                + "brewing stand, decorated pot, campfire. Each entry names a slot (0-based; a chest has 27, a double chest's "
                + "halves are separate blocks), an item id and a count. Existing contents are cleared unless 'keep' is set. "
                + "Optional per-item 'components' SNBT for names, enchantments, and so on.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject item = new JsonObject();
        item.addProperty("type", "object");
        item.addProperty("description", "{slot: int, item: \"diamond\", count: 3, components: \"{custom_name:'Sword'}\"}");
        return Schema.object(
                req("x", Schema.integer("local X")),
                req("y", Schema.integer("local Y")),
                req("z", Schema.integer("local Z")),
                req("items", Schema.array("items to place", item)),
                opt("keep", Schema.withDefault(Schema.bool("keep existing contents in other slots"), false))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        int lx = args.integer("x"), ly = args.integer("y"), lz = args.integer("z");
        JsonElement ie = args.raw().get("items");
        if (ie == null || !ie.isJsonArray()) throw new ToolException("'items' must be an array of {slot, item, count}");
        ListTag items = new ListTag();
        List<String> summary = new ArrayList<>();
        int n = 0;
        for (JsonElement e : ie.getAsJsonArray()) {
            n++;
            if (!e.isJsonObject()) throw new ToolException("item " + n + " must be an object {slot, item, count}");
            JsonObject o = e.getAsJsonObject();
            if (!o.has("slot") || !o.has("item")) throw new ToolException("item " + n + " needs 'slot' and 'item'");
            int slot = o.get("slot").getAsInt();
            if (slot < 0 || slot > 53) throw new ToolException("item " + n + ": slot must be 0-53");
            int count = o.has("count") ? o.get("count").getAsInt() : 1;
            if (count < 1 || count > 99) throw new ToolException("item " + n + ": count must be 1-99");
            String raw = o.get("item").getAsString().trim();
            Identifier id = Identifier.tryParse(raw.contains(":") ? raw : "minecraft:" + raw);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                throw new ToolException("item " + n + ": unknown item '" + raw + "'" + suggest(raw));
            }
            CompoundTag tag = new CompoundTag();
            tag.putByte("Slot", (byte) slot);
            tag.putString("id", id.toString());
            tag.putInt("count", count);
            if (o.has("components")) {
                tag.put("components", BlockEntities.parse(o.get("components").getAsString()));
            }
            items.add(tag);
            summary.add(count + "x " + id.getPath() + " in slot " + slot);
        }
        boolean keep = args.bool("keep", false);
        BlockPos world = frame.toWorld(lx, ly, lz);
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        return ServerThread.call(ctx.server(), 10, () -> {
            Worlds.checkInBounds(level, world, frame);
            if (!(level.getBlockEntity(world) instanceof Container container)) {
                throw new ToolException("no container at (" + lx + ", " + ly + ", " + lz + "): found "
                        + BlockParser.toString(frame.toLocal(level.getBlockState(world))) + ". Place a chest, barrel or similar first.");
            }
            int size = container.getContainerSize();
            for (int i = 0; i < items.size(); i++) {
                int slot = items.getCompound(i).map(c -> c.getByteOr("Slot", (byte) 0) & 0xFF).orElse(0);
                if (slot >= size) throw new ToolException("slot " + slot + " is beyond this container's " + size + " slots");
            }
            if (!keep) container.clearContent();
            CompoundTag patch = new CompoundTag();
            patch.put("Items", items);
            if (keep) {
                // merge would replace the whole Items list; rebuild it from what is there plus ours
                CompoundTag current = BlockEntities.read(level, world);
                ListTag existing = current == null ? new ListTag() : current.getList("Items").orElse(new ListTag());
                ListTag combined = new ListTag();
                java.util.Set<Integer> ours = new java.util.HashSet<>();
                for (int i = 0; i < items.size(); i++) ours.add(items.getCompound(i).map(c -> c.getByteOr("Slot", (byte) 0) & 0xFF).orElse(0));
                for (int i = 0; i < existing.size(); i++) {
                    CompoundTag c = existing.getCompound(i).orElse(null);
                    if (c != null && !ours.contains(c.getByteOr("Slot", (byte) 0) & 0xFF)) combined.add(c);
                }
                for (int i = 0; i < items.size(); i++) combined.add(items.get(i));
                patch.put("Items", combined);
            }
            CompoundTag result = BlockEntities.merge(level, world, patch);
            JsonObject o = new JsonObject();
            o.addProperty("slots", size);
            o.addProperty("data", result.toString());
            return ToolResult.text("container at (" + lx + ", " + ly + ", " + lz + ") (" + size + " slots) now holds: " + String.join(", ", summary), o);
        });
    }

    private static String suggest(String wanted) {
        List<String> out = dev.octanebula.voxelmcp.world.Suggest.closest(BuiltInRegistries.ITEM.keySet(), wanted, 3);
        return out.isEmpty() ? "" : ". Did you mean: " + String.join(", ", out) + "?";
    }
}

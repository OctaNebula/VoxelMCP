package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonElement;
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
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import dev.octanebula.voxelmcp.world.edit.EditStats;
import dev.octanebula.voxelmcp.world.edit.Job;
import dev.octanebula.voxelmcp.world.pattern.Pattern;
import dev.octanebula.voxelmcp.world.pattern.PatternContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class SetPropertiesTool implements Tool {
    @Override
    public String name() {
        return "set_properties";
    }

    @Override
    public String description() {
        return "Change block-state properties in place without restating the block: turn stairs, open doors and trapdoors, "
                + "light furnaces, set slab type, waterlog, rotate logs. Give one position (x, y, z) or a box (from + to/size); "
                + "in a box every block that has the property gets it, blocks without it are left alone, and a mask narrows it "
                + "further (e.g. mask \"oak_door\" with properties {open: true}). Values are the same words as in block strings.";
    }

    @Override
    public JsonObject inputSchema() {
        JsonObject props = new JsonObject();
        props.addProperty("type", "object");
        props.addProperty("description", "property name to value, e.g. {\"facing\": \"west\", \"half\": \"top\"} or {\"open\": true}");
        return Schema.object(
                opt("x", Schema.integer("single block, local X")),
                opt("y", Schema.integer("single block, local Y")),
                opt("z", Schema.integer("single block, local Z")),
                opt("from", Schema.array("box corner, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]", Schema.integer(null))),
                req("properties", props),
                EditSupport.maskProp(),
                EditSupport.updatesProp(),
                EditSupport.physicsProp()
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        JsonElement pe = args.raw().get("properties");
        if (pe == null || !pe.isJsonObject() || pe.getAsJsonObject().isEmpty()) {
            throw new ToolException("'properties' must be a non-empty object like {\"facing\": \"north\"}");
        }
        Map<String, String> wanted = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : pe.getAsJsonObject().entrySet()) {
            if (!e.getValue().isJsonPrimitive()) throw new ToolException("property '" + e.getKey() + "' must be a string, number or boolean");
            wanted.put(e.getKey(), e.getValue().getAsString());
        }
        boolean single = args.has("x") || args.has("y") || args.has("z");
        Region region;
        if (single) {
            BlockPos p = new BlockPos(args.integer("x"), args.integer("y"), args.integer("z"));
            region = Region.of(p, p);
        } else {
            region = Region.fromArgs(args);
        }
        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        if (single) {
            // one block: be strict and explain what is valid
            BlockPos world = frame.toWorld(region.minX(), region.minY(), region.minZ());
            String problem = ServerThread.call(ctx.server(), 10, () -> {
                Worlds.checkInBounds(level, world, frame);
                BlockState local = frame.toLocal(level.getBlockState(world));
                for (Map.Entry<String, String> w : wanted.entrySet()) {
                    Property<?> p = local.getBlock().getStateDefinition().getProperty(w.getKey());
                    if (p == null) {
                        return BlockParser.toString(local) + " has no property '" + w.getKey() + "'; it has: " + names(local);
                    }
                    if (p.getValue(w.getValue()).isEmpty()) {
                        return "'" + w.getValue() + "' is not a valid " + w.getKey() + " for " + BlockParser.toString(local) + "; valid: " + values(p);
                    }
                }
                return null;
            });
            if (problem != null) throw new ToolException(problem);
        }
        AtomicLong missing = new AtomicLong(), invalid = new AtomicLong();
        Pattern pattern = new Pattern() {
            @Override
            public BlockState apply(PatternContext c, int x, int y, int z, BlockState current) {
                BlockState out = current;
                boolean any = false;
                for (Map.Entry<String, String> w : wanted.entrySet()) {
                    Property<?> p = out.getBlock().getStateDefinition().getProperty(w.getKey());
                    if (p == null) {
                        missing.incrementAndGet();
                        continue;
                    }
                    BlockState next = with(out, p, w.getValue());
                    if (next == null) {
                        invalid.incrementAndGet();
                        continue;
                    }
                    any = true;
                    out = next;
                }
                return any ? out : current;
            }
        };
        String description = "set " + wanted + (single ? " at (" + region.minX() + ", " + region.minY() + ", " + region.minZ() + ")" : " in " + region.describe())
                + EditSupport.maskSuffix(args);
        EditStats stats = ctx.editor().run(new Job(description, level, frame, region, null, pattern, EditSupport.mask(args, ctx), EditSupport.options(args, ctx)), ctx.session());
        JsonObject o = stats.toJson();
        o.addProperty("withoutProperty", missing.get());
        o.addProperty("invalidValue", invalid.get());
        StringBuilder text = new StringBuilder(stats.text());
        if (missing.get() > 0) text.append("; ").append(missing.get()).append(" block(s) lacked a property and were left alone");
        if (invalid.get() > 0) text.append("; ").append(invalid.get()).append(" block(s) do not accept that value");
        if (single) {
            String after = ServerThread.call(ctx.server(), 10, () -> BlockParser.toString(frame.toLocal(level.getBlockState(frame.toWorld(region.minX(), region.minY(), region.minZ())))));
            text.append("; now ").append(after);
            o.addProperty("block", after);
        }
        return ToolResult.text(text.toString(), o);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState with(BlockState state, Property<?> p, String value) {
        Optional<?> v = p.getValue(value);
        if (v.isEmpty()) return null;
        return state.setValue((Property) p, (Comparable) v.get());
    }

    private static String names(BlockState s) {
        List<String> out = new java.util.ArrayList<>();
        for (Property<?> p : s.getProperties()) out.add(p.getName() + "=" + values(p));
        return out.isEmpty() ? "(none)" : String.join(", ", out);
    }

    private static <T extends Comparable<T>> String values(Property<T> p) {
        List<String> vals = new java.util.ArrayList<>();
        for (T v : p.getPossibleValues()) vals.add(p.getName(v));
        return String.join("|", vals);
    }
}

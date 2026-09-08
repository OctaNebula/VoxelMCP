package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.clipboard.Clipboard;
import dev.octanebula.voxelmcp.world.clipboard.SpongeSchematic;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class SchematicTool implements Tool {
    @Override
    public String name() {
        return "schematic";
    }

    @Override
    public String description() {
        return "Save the clipboard as a Sponge .schem file, load one into the clipboard, list, inspect or delete them. Files live in "
                + "config/voxelmcp/schematics/ and are the format WorldEdit and most tools use, so builds can be shared and reused "
                + "across worlds. After 'load', use paste.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("action", Schema.enumOf("what to do", "list", "save", "load", "info", "delete")),
                opt("name", Schema.string("schematic name (letters, digits, - and _); required except for list")),
                opt("overwrite", Schema.withDefault(Schema.bool("allow save to replace an existing file"), false))
        );
    }

    private static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("voxelmcp").resolve("schematics").toAbsolutePath().normalize();
    }

    private static Path file(String name) throws ToolException {
        if (name == null || name.isBlank()) throw new ToolException("'name' is required");
        String n = name.trim();
        if (n.endsWith(".schem")) n = n.substring(0, n.length() - 6);
        if (!n.matches("[A-Za-z0-9_-]{1,64}")) throw new ToolException("name must be 1-64 letters, digits, '-' or '_'; got '" + name + "'");
        return dir().resolve(n + ".schem");
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        String action = args.string("action").toLowerCase(Locale.ROOT);
        switch (action) {
            case "list" -> {
                List<String> names = new ArrayList<>();
                JsonArray arr = new JsonArray();
                if (Files.isDirectory(dir())) {
                    try (Stream<Path> s = Files.list(dir())) {
                        s.filter(p -> p.getFileName().toString().endsWith(".schem")).sorted().forEach(p -> {
                            String n = p.getFileName().toString().replaceAll("\\.schem$", "");
                            long kb = 0;
                            try {
                                kb = Files.size(p) / 1024;
                            } catch (IOException ignored) {
                            }
                            names.add(n + " (" + kb + " KB)");
                            arr.add(n);
                        });
                    } catch (IOException e) {
                        throw new ToolException("could not list " + dir() + ": " + e.getMessage());
                    }
                }
                JsonObject o = new JsonObject();
                o.add("names", arr);
                o.addProperty("directory", dir().toString());
                return ToolResult.text(names.isEmpty() ? "no schematics in " + dir() : "schematics in " + dir() + ":\n  " + String.join("\n  ", names), o);
            }
            case "save" -> {
                Clipboard clip = ctx.clipboards().require(ctx.session());
                Path f = file(args.string("name", null));
                if (Files.exists(f) && !args.bool("overwrite", false)) {
                    throw new ToolException("'" + f.getFileName() + "' exists; pass overwrite: true to replace it");
                }
                try {
                    Files.createDirectories(f.getParent());
                    SpongeSchematic.write(clip, f, f.getFileName().toString().replaceAll("\\.schem$", ""));
                } catch (IOException e) {
                    throw new ToolException("could not write " + f + ": " + e.getMessage());
                }
                JsonObject o = new JsonObject();
                o.addProperty("file", f.toString());
                return ToolResult.text("saved " + clip.describe() + " to " + f, o);
            }
            case "load", "info" -> {
                Path f = file(args.string("name", null));
                if (!Files.exists(f)) throw new ToolException("no schematic '" + f.getFileName() + "' in " + dir() + "; use action list");
                SpongeSchematic.ReadResult r;
                try {
                    r = SpongeSchematic.read(ctx.server(), f, "schematic " + f.getFileName());
                } catch (IOException e) {
                    throw new ToolException("could not read " + f + ": " + e.getMessage());
                }
                JsonObject o = new JsonObject();
                o.addProperty("width", r.clipboard().sizeX);
                o.addProperty("height", r.clipboard().sizeY);
                o.addProperty("depth", r.clipboard().sizeZ);
                o.addProperty("nonAir", r.clipboard().nonAir());
                o.addProperty("unknownStates", r.unknownStates());
                o.addProperty("dataVersion", r.dataVersion());
                String warn = r.unknownStates() > 0 ? " (" + r.unknownStates() + " block states unknown to this version became air)" : "";
                if (action.equals("info")) return ToolResult.text(f.getFileName() + ": " + r.clipboard().describe() + warn, o);
                ctx.clipboards().set(ctx.session(), r.clipboard());
                return ToolResult.text("loaded " + f.getFileName() + " into the clipboard: " + r.clipboard().describe() + warn + ". Use paste to place it.", o);
            }
            case "delete" -> {
                Path f = file(args.string("name", null));
                try {
                    if (!Files.deleteIfExists(f)) throw new ToolException("no schematic '" + f.getFileName() + "'");
                } catch (IOException e) {
                    throw new ToolException("could not delete " + f + ": " + e.getMessage());
                }
                return ToolResult.text("deleted " + f.getFileName());
            }
            default -> throw new ToolException("action must be list, save, load, info, or delete");
        }
    }
}

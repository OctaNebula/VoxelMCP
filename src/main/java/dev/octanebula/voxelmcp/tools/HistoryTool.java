package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.edit.ChangeSet;

import java.util.List;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;

public final class HistoryTool implements Tool {
    @Override
    public String name() {
        return "history";
    }

    @Override
    public String description() {
        return "List recent edits, newest first, with how many blocks each changed, plus anything available to redo. Use it to decide how many steps to undo.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                opt("limit", Schema.withDefault(Schema.integer("how many entries to show"), 15))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        int limit = Math.max(1, args.integer("limit", 15));
        return ServerThread.call(ctx.server(), 10, () -> {
            List<ChangeSet> undo = ctx.editor().history().undoList();
            List<ChangeSet> redo = ctx.editor().history().redoList();
            StringBuilder text = new StringBuilder();
            JsonArray undoArr = new JsonArray(), redoArr = new JsonArray();
            if (undo.isEmpty()) {
                text.append("No edits to undo.");
            } else {
                text.append("Undo stack (1 = most recent):");
                for (int i = 0; i < Math.min(limit, undo.size()); i++) {
                    ChangeSet c = undo.get(i);
                    text.append("\n  ").append(i + 1).append(". ").append(c.description()).append(" [").append(String.format("%,d", c.size())).append(" blocks]");
                    undoArr.add(entry(c));
                }
                if (undo.size() > limit) text.append("\n  ... ").append(undo.size() - limit).append(" more");
            }
            if (!redo.isEmpty()) {
                text.append("\nRedo stack (1 = next to redo):");
                for (int i = 0; i < Math.min(limit, redo.size()); i++) {
                    ChangeSet c = redo.get(i);
                    text.append("\n  ").append(i + 1).append(". ").append(c.description()).append(" [").append(String.format("%,d", c.size())).append(" blocks]");
                    redoArr.add(entry(c));
                }
            }
            JsonObject o = new JsonObject();
            o.add("undo", undoArr);
            o.add("redo", redoArr);
            return ToolResult.text(text.toString(), o);
        });
    }

    private static JsonObject entry(ChangeSet c) {
        JsonObject e = new JsonObject();
        e.addProperty("description", c.description());
        e.addProperty("blocks", c.size());
        return e;
    }
}

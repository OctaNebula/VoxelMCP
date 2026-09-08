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
import dev.octanebula.voxelmcp.world.edit.HistoryEntry;

import java.util.List;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;

public final class HistoryTool implements Tool {
    @Override
    public String name() {
        return "history";
    }

    @Override
    public String description() {
        return "List this client's recent edits, newest first, with how many blocks each changed, plus anything available to redo. "
                + "Use it to decide how many steps to undo. History and origin are per client and persist with the world.";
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
            List<HistoryEntry> undo = ctx.editor().history(ctx.session()).undoList();
            List<HistoryEntry> redo = ctx.editor().history(ctx.session()).redoList();
            StringBuilder text = new StringBuilder();
            JsonArray undoArr = new JsonArray(), redoArr = new JsonArray();
            if (undo.isEmpty()) {
                text.append("No edits to undo for client '").append(ctx.session()).append("'.");
            } else {
                text.append("Undo stack for client '").append(ctx.session()).append("' (1 = most recent):");
                for (int i = 0; i < Math.min(limit, undo.size()); i++) {
                    HistoryEntry c = undo.get(i);
                    text.append("\n  ").append(i + 1).append(". ").append(c.description()).append(" [").append(String.format("%,d", c.size())).append(" blocks]");
                    undoArr.add(entry(c));
                }
                if (undo.size() > limit) text.append("\n  ... ").append(undo.size() - limit).append(" more");
            }
            if (!redo.isEmpty()) {
                text.append("\nRedo stack (1 = next to redo):");
                for (int i = 0; i < Math.min(limit, redo.size()); i++) {
                    HistoryEntry c = redo.get(i);
                    text.append("\n  ").append(i + 1).append(". ").append(c.description()).append(" [").append(String.format("%,d", c.size())).append(" blocks]");
                    redoArr.add(entry(c));
                }
            }
            List<String> others = ctx.editor().otherHistories(ctx.session());
            if (!others.isEmpty()) text.append("\nOther clients with their own history: ").append(String.join(", ", others));
            JsonObject o = new JsonObject();
            o.addProperty("client", ctx.session());
            o.add("undo", undoArr);
            o.add("redo", redoArr);
            return ToolResult.text(text.toString(), o);
        });
    }

    private static JsonObject entry(HistoryEntry c) {
        JsonObject e = new JsonObject();
        e.addProperty("description", c.description());
        e.addProperty("blocks", c.size());
        return e;
    }
}

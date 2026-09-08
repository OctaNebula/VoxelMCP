package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.edit.EditStats;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;

/** Shared implementation of undo and redo. */
public final class UndoTool implements Tool {
    private final boolean undo;

    public UndoTool(boolean undo) {
        this.undo = undo;
    }

    @Override
    public String name() {
        return undo ? "undo" : "redo";
    }

    @Override
    public String description() {
        return undo
                ? "Revert the most recent edit (or several). Every building tool call is one step. Use history to see what the steps are."
                : "Re-apply the most recently undone edit (or several). A new edit clears the redo stack.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                opt("steps", Schema.withDefault(Schema.integer("how many edits to " + (undo ? "undo" : "redo")), 1))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        int steps = args.integer("steps", 1);
        if (steps < 1) throw new ToolException("steps must be at least 1");
        StringBuilder text = new StringBuilder();
        JsonArray done = new JsonArray();
        int performed = 0;
        for (int i = 0; i < steps; i++) {
            EditStats stats = undo ? ctx.editor().undo(ctx.session()) : ctx.editor().redo(ctx.session());
            if (stats.visited() == 0) {
                if (i == 0) text.append(stats.description());
                else text.append("\n").append(stats.description()).append(" after ").append(performed).append(" step(s)");
                break;
            }
            performed++;
            if (!text.isEmpty()) text.append('\n');
            text.append(stats.description()).append(" (").append(String.format("%,d", stats.changed())).append(" blocks restored)");
            done.add(stats.toJson());
        }
        JsonObject o = new JsonObject();
        o.addProperty("performed", performed);
        o.add("steps", done);
        return ToolResult.text(text.toString(), o);
    }
}

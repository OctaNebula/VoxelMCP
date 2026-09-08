package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.edit.EditOptions;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;

public final class EditSettingsTool implements Tool {
    @Override
    public String name() {
        return "edit_settings";
    }

    @Override
    public String description() {
        return "Show or change the session defaults every editing tool uses unless a call overrides them. "
                + "updates 'connect' (default) lets fences, walls and stair corners connect but a fragile block next to an edit "
                + "can pop; 'none' disables all block updates so torches, doors, rails or anything else stay exactly where you "
                + "put them, at the cost of spelling out connections yourself. physics adds gravity, fluids and redstone.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                opt("updates", Schema.enumOf("block update behaviour for subsequent edits", "connect", "none")),
                opt("physics", Schema.bool("physics for subsequent edits"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        EditOptions current = ctx.editor().defaults();
        if (args.has("updates") || args.has("physics")) {
            EditOptions next = EditSupport.options(args, ctx);
            ctx.editor().setDefaults(next);
            current = next;
        }
        JsonObject o = new JsonObject();
        o.addProperty("updates", current.updates().key());
        o.addProperty("physics", current.physics());
        String text = "updates: " + current.updates().key() + (current.updates() == EditOptions.Updates.NONE
                ? " (no block updates: nothing pops, nothing connects unless spelled out)"
                : " (fences, walls, panes and stair corners connect; fragile neighbours may pop)")
                + "\nphysics: " + current.physics();
        return ToolResult.text(text, o);
    }
}

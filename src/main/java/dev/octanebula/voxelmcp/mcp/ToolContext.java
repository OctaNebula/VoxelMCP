package dev.octanebula.voxelmcp.mcp;

import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.OriginStore;
import dev.octanebula.voxelmcp.world.clipboard.ClipboardStore;
import dev.octanebula.voxelmcp.world.edit.Editor;
import net.minecraft.server.MinecraftServer;

/**
 * What a tool has access to: the server-wide services plus the calling session's key, which
 * selects that client's own origin and undo history.
 */
public record ToolContext(MinecraftServer server, OriginStore origins, Editor editor, ClipboardStore clipboards, String session) {

    public ToolContext(MinecraftServer server, OriginStore origins, Editor editor, ClipboardStore clipboards) {
        this(server, origins, editor, clipboards, Session.ANONYMOUS);
    }

    public ToolContext forSession(String key) {
        return new ToolContext(server, origins, editor, clipboards, key);
    }

    /** The active frame, or a model-facing error explaining how to get one. */
    public Frame frame() throws ToolException {
        Frame f = origins.get(session);
        if (f == null) {
            throw new ToolException("no origin is set. Call set_origin first: with no arguments it anchors to the online player, "
                    + "or pass x, y, z (world coordinates) and facing.");
        }
        return f;
    }
}

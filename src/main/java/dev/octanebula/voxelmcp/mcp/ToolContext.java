package dev.octanebula.voxelmcp.mcp;

import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.OriginStore;
import dev.octanebula.voxelmcp.world.edit.Editor;
import net.minecraft.server.MinecraftServer;

/** What a tool has access to for the lifetime of one running server. */
public record ToolContext(MinecraftServer server, OriginStore origins, Editor editor) {

    /** The active frame, or a model-facing error explaining how to get one. */
    public Frame frame() throws ToolException {
        Frame f = origins.get();
        if (f == null) {
            throw new ToolException("no origin is set. Call set_origin first: with no arguments it anchors to the online player, "
                    + "or pass x, y, z (world coordinates) and facing.");
        }
        return f;
    }
}

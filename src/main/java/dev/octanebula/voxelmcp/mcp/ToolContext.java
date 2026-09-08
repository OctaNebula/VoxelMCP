package dev.octanebula.voxelmcp.mcp;

import net.minecraft.server.MinecraftServer;

/** What a tool has access to for the lifetime of one running server. */
public record ToolContext(MinecraftServer server) {
}

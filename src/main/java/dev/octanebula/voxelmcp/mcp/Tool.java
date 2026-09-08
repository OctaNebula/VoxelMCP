package dev.octanebula.voxelmcp.mcp;

import com.google.gson.JsonObject;

/**
 * One MCP tool. Implementations are called from HTTP worker threads; anything that touches
 * the world must hop to the server thread via {@link dev.octanebula.voxelmcp.world.ServerThread}.
 */
public interface Tool {
    /** Stable snake_case identifier the model calls. */
    String name();

    /**
     * Shown to the model in {@code tools/list}. Lead with what the tool does and when to use it;
     * the JSON schema documents the parameters, so do not repeat them here.
     */
    String description();

    /** JSON Schema for the arguments. Build it with {@link Schema}. */
    JsonObject inputSchema();

    ToolResult call(Args args, ToolContext ctx) throws ToolException;
}

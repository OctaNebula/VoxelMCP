package dev.octanebula.voxelmcp.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.VoxelMcp;

import java.util.Set;

/**
 * Transport-agnostic MCP protocol handler. Takes one JSON-RPC message, returns the response
 * (or {@code null} for notifications). Handles the lifecycle and tools capability.
 */
public final class McpServer {
    /** Newest protocol revision this server implements. */
    public static final String PROTOCOL_VERSION = "2025-06-18";
    private static final Set<String> SUPPORTED_VERSIONS = Set.of("2024-11-05", "2025-03-26", "2025-06-18");

    private final String name;
    private final String version;
    private final ToolRegistry tools;
    private final ToolContext ctx;

    public McpServer(String name, String version, ToolRegistry tools, ToolContext ctx) {
        this.name = name;
        this.version = version;
        this.tools = tools;
        this.ctx = ctx;
    }

    public JsonElement handle(JsonElement message, Session session) {
        if (message.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement m : message.getAsJsonArray()) {
                JsonElement r = handle(m, session);
                if (r != null) out.add(r);
            }
            return out.isEmpty() ? null : out;
        }
        if (!message.isJsonObject()) {
            return JsonRpc.error(null, JsonRpc.INVALID_REQUEST, "expected a JSON-RPC object");
        }
        JsonObject msg = message.getAsJsonObject();
        JsonElement id = msg.get("id");
        String method = msg.has("method") && msg.get("method").isJsonPrimitive() ? msg.get("method").getAsString() : null;
        if (method == null) {
            return JsonRpc.error(id, JsonRpc.INVALID_REQUEST, "missing 'method'");
        }
        JsonObject params = msg.has("params") && msg.get("params").isJsonObject() ? msg.getAsJsonObject("params") : new JsonObject();

        if (JsonRpc.isNotification(msg)) {
            // notifications/initialized, notifications/cancelled, etc. Nothing to do yet.
            return null;
        }

        try {
            return switch (method) {
                case "initialize" -> JsonRpc.result(id, initialize(params, session));
                case "ping" -> JsonRpc.result(id, new JsonObject());
                case "tools/list" -> JsonRpc.result(id, listTools());
                case "tools/call" -> callTool(id, params, session);
                default -> JsonRpc.error(id, JsonRpc.METHOD_NOT_FOUND, "unknown method: " + method);
            };
        } catch (RuntimeException e) {
            VoxelMcp.LOGGER.error("MCP handler failed for {}", method, e);
            return JsonRpc.error(id, JsonRpc.INTERNAL_ERROR, "internal error: " + e);
        }
    }

    private JsonObject initialize(JsonObject params, Session session) {
        String requested = params.has("protocolVersion") ? params.get("protocolVersion").getAsString() : PROTOCOL_VERSION;
        if (params.has("clientInfo") && params.get("clientInfo").isJsonObject()) {
            JsonObject ci = params.getAsJsonObject("clientInfo");
            if (ci.has("name")) session.setClientName(ci.get("name").getAsString());
        }
        JsonObject toolsCap = new JsonObject();
        toolsCap.addProperty("listChanged", false);
        JsonObject capabilities = new JsonObject();
        capabilities.add("tools", toolsCap);

        JsonObject serverInfo = new JsonObject();
        serverInfo.addProperty("name", name);
        serverInfo.addProperty("version", version);

        JsonObject result = new JsonObject();
        result.addProperty("protocolVersion", SUPPORTED_VERSIONS.contains(requested) ? requested : PROTOCOL_VERSION);
        result.add("capabilities", capabilities);
        result.add("serverInfo", serverInfo);
        result.addProperty("instructions", Instructions.TEXT);
        return result;
    }

    private JsonObject listTools() {
        JsonArray arr = new JsonArray();
        for (Tool t : tools.all()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", t.name());
            o.addProperty("description", t.description());
            o.add("inputSchema", t.inputSchema());
            arr.add(o);
        }
        JsonObject result = new JsonObject();
        result.add("tools", arr);
        return result;
    }

    private JsonObject callTool(JsonElement id, JsonObject params, Session session) {
        String toolName = params.has("name") ? params.get("name").getAsString() : null;
        Tool tool = toolName == null ? null : tools.get(toolName);
        if (tool == null) {
            return JsonRpc.error(id, JsonRpc.INVALID_PARAMS, "unknown tool: " + toolName);
        }
        JsonObject arguments = params.has("arguments") && params.get("arguments").isJsonObject()
                ? params.getAsJsonObject("arguments") : new JsonObject();

        ToolResult result;
        long start = System.nanoTime();
        try {
            result = tool.call(new Args(arguments), ctx.forSession(session.key()));
        } catch (ToolException e) {
            result = ToolResult.error(e.getMessage());
        } catch (RuntimeException e) {
            VoxelMcp.LOGGER.error("tool {} threw", toolName, e);
            result = ToolResult.error("internal error in " + toolName + ": " + e);
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        VoxelMcp.LOGGER.debug("tool {} -> {} in {} ms", toolName, result.isError() ? "error" : "ok", ms);
        return JsonRpc.result(id, result.toJson());
    }
}

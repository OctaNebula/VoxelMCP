package dev.octanebula.voxelmcp.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** The outcome of a tool call, in MCP {@code tools/call} result shape. */
public record ToolResult(String text, JsonObject structured, boolean isError) {

    public static ToolResult text(String text) {
        return new ToolResult(text, null, false);
    }

    /** Text for the model plus a machine-readable copy in {@code structuredContent}. */
    public static ToolResult text(String text, JsonObject structured) {
        return new ToolResult(text, structured, false);
    }

    public static ToolResult error(String message) {
        return new ToolResult(message, null, true);
    }

    public JsonObject toJson() {
        JsonObject item = new JsonObject();
        item.addProperty("type", "text");
        item.addProperty("text", text == null ? "" : text);
        JsonArray content = new JsonArray();
        content.add(item);

        JsonObject o = new JsonObject();
        o.add("content", content);
        if (structured != null) o.add("structuredContent", structured);
        o.addProperty("isError", isError);
        return o;
    }
}

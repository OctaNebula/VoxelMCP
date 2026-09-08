package dev.octanebula.voxelmcp.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** Tiny JSON Schema builder so tool schemas read as declarations, not Gson plumbing. */
public final class Schema {
    private Schema() {}

    public record Prop(String name, JsonObject schema, boolean required) {}

    public static Prop req(String name, JsonObject schema) {
        return new Prop(name, schema, true);
    }

    public static Prop opt(String name, JsonObject schema) {
        return new Prop(name, schema, false);
    }

    public static JsonObject object(Prop... props) {
        JsonObject properties = new JsonObject();
        JsonArray required = new JsonArray();
        for (Prop p : props) {
            properties.add(p.name(), p.schema());
            if (p.required()) required.add(p.name());
        }
        JsonObject o = new JsonObject();
        o.addProperty("type", "object");
        o.add("properties", properties);
        if (!required.isEmpty()) o.add("required", required);
        o.addProperty("additionalProperties", false);
        return o;
    }

    public static JsonObject string(String description) {
        return typed("string", description);
    }

    public static JsonObject integer(String description) {
        return typed("integer", description);
    }

    public static JsonObject number(String description) {
        return typed("number", description);
    }

    public static JsonObject bool(String description) {
        return typed("boolean", description);
    }

    public static JsonObject enumOf(String description, String... values) {
        JsonObject o = typed("string", description);
        JsonArray arr = new JsonArray();
        for (String v : values) arr.add(v);
        o.add("enum", arr);
        return o;
    }

    public static JsonObject array(String description, JsonObject items) {
        JsonObject o = typed("array", description);
        o.add("items", items);
        return o;
    }

    /** Marks a schema with a default value; purely documentary for the model. */
    public static JsonObject withDefault(JsonObject schema, Object value) {
        switch (value) {
            case Number n -> schema.addProperty("default", n);
            case Boolean b -> schema.addProperty("default", b);
            default -> schema.addProperty("default", String.valueOf(value));
        }
        return schema;
    }

    private static JsonObject typed(String type, String description) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        if (description != null) o.addProperty("description", description);
        return o;
    }
}

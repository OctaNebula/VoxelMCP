package dev.octanebula.voxelmcp.mcp;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.BlockPos;

/**
 * Typed, validated access to a tool call's arguments. Every failure is a {@link ToolException}
 * whose message names the argument and what was expected, so the model can fix the call.
 */
public final class Args {
    private final JsonObject json;

    public Args(JsonObject json) {
        this.json = json == null ? new JsonObject() : json;
    }

    public JsonObject raw() {
        return json;
    }

    public boolean has(String name) {
        return json.has(name) && !json.get(name).isJsonNull();
    }

    public String string(String name) throws ToolException {
        JsonElement e = require(name);
        if (!(e instanceof JsonPrimitive p) || !p.isString()) {
            throw new ToolException("argument '" + name + "' must be a string, got " + describe(e));
        }
        return p.getAsString();
    }

    public String string(String name, String fallback) throws ToolException {
        return has(name) ? string(name) : fallback;
    }

    public int integer(String name) throws ToolException {
        JsonElement e = require(name);
        if (!(e instanceof JsonPrimitive p) || !p.isNumber()) {
            throw new ToolException("argument '" + name + "' must be an integer, got " + describe(e));
        }
        double d = p.getAsDouble();
        if (d != Math.rint(d) || Math.abs(d) > Integer.MAX_VALUE) {
            throw new ToolException("argument '" + name + "' must be a whole number, got " + p);
        }
        return (int) d;
    }

    public int integer(String name, int fallback) throws ToolException {
        return has(name) ? integer(name) : fallback;
    }

    public double number(String name) throws ToolException {
        JsonElement e = require(name);
        if (!(e instanceof JsonPrimitive p) || !p.isNumber()) {
            throw new ToolException("argument '" + name + "' must be a number, got " + describe(e));
        }
        return p.getAsDouble();
    }

    public double number(String name, double fallback) throws ToolException {
        return has(name) ? number(name) : fallback;
    }

    public boolean bool(String name, boolean fallback) throws ToolException {
        if (!has(name)) return fallback;
        JsonElement e = json.get(name);
        if (!(e instanceof JsonPrimitive p) || !p.isBoolean()) {
            throw new ToolException("argument '" + name + "' must be true or false, got " + describe(e));
        }
        return p.getAsBoolean();
    }

    /** A position given as a three-element integer array {@code [x, y, z]}. */
    public BlockPos pos(String name) throws ToolException {
        JsonElement e = require(name);
        if (!e.isJsonArray() || e.getAsJsonArray().size() != 3) {
            throw new ToolException("argument '" + name + "' must be an array of three integers [x, y, z], got " + describe(e));
        }
        JsonArray arr = e.getAsJsonArray();
        int[] v = new int[3];
        for (int i = 0; i < 3; i++) {
            JsonElement c = arr.get(i);
            if (!(c instanceof JsonPrimitive p) || !p.isNumber() || p.getAsDouble() != Math.rint(p.getAsDouble())) {
                throw new ToolException("argument '" + name + "' must be an array of three integers [x, y, z]; element " + i + " is " + describe(c));
            }
            v[i] = (int) p.getAsDouble();
        }
        return new BlockPos(v[0], v[1], v[2]);
    }

    /** A fixed-length array of numbers. */
    public double[] numbers(String name, int count) throws ToolException {
        JsonElement e = require(name);
        if (!e.isJsonArray() || e.getAsJsonArray().size() != count) {
            throw new ToolException("argument '" + name + "' must be an array of " + count + " numbers, got " + describe(e));
        }
        double[] v = new double[count];
        for (int i = 0; i < count; i++) {
            JsonElement c = e.getAsJsonArray().get(i);
            if (!(c instanceof JsonPrimitive p) || !p.isNumber()) {
                throw new ToolException("argument '" + name + "' element " + i + " must be a number, got " + describe(c));
            }
            v[i] = p.getAsDouble();
        }
        return v;
    }

    public BlockPos pos(String name, BlockPos fallback) throws ToolException {
        return has(name) ? pos(name) : fallback;
    }

    private JsonElement require(String name) throws ToolException {
        if (!has(name)) throw new ToolException("missing required argument '" + name + "'");
        return json.get(name);
    }

    private static String describe(JsonElement e) {
        if (e.isJsonNull()) return "null";
        if (e.isJsonArray()) return "an array";
        if (e.isJsonObject()) return "an object";
        JsonPrimitive p = e.getAsJsonPrimitive();
        if (p.isString()) return "the string \"" + p.getAsString() + "\"";
        return p.toString();
    }
}

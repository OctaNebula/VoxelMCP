package dev.octanebula.voxelmcp.world.clipboard;

import dev.octanebula.voxelmcp.mcp.Session;
import dev.octanebula.voxelmcp.mcp.ToolException;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** One clipboard per client, in memory. Use the schematic tool to keep one. */
public final class ClipboardStore {
    private final Map<String, Clipboard> clipboards = new ConcurrentHashMap<>();

    public Clipboard get(String key) {
        return clipboards.get(Session.sanitize(key));
    }

    public Clipboard require(String key) throws ToolException {
        Clipboard c = get(key);
        if (c == null) throw new ToolException("the clipboard is empty; copy a region or load a schematic first");
        return c;
    }

    public void set(String key, Clipboard clipboard) {
        clipboards.put(Session.sanitize(key), clipboard);
    }
}

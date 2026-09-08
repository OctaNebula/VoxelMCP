package dev.octanebula.voxelmcp.mcp;

import java.util.Locale;

/**
 * One MCP client connection. {@code key} is the stable identity that origin and history are
 * stored under: the client's name from {@code initialize} (so a reconnecting Claude Code session
 * finds its own history), or "anonymous" for callers that never initialise.
 */
public final class Session {
    public static final String ANONYMOUS = "anonymous";

    public final String id;
    private volatile String key = ANONYMOUS;

    public Session(String id) {
        this.id = id;
    }

    public String key() {
        return key;
    }

    public void setClientName(String name) {
        this.key = sanitize(name);
    }

    /** File-system and log safe key. */
    public static String sanitize(String name) {
        if (name == null || name.isBlank()) return ANONYMOUS;
        String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-").replaceAll("^-+|-+$", "");
        if (s.isEmpty()) return ANONYMOUS;
        return s.length() > 40 ? s.substring(0, 40) : s;
    }
}

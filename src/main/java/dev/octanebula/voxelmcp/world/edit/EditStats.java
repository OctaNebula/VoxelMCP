package dev.octanebula.voxelmcp.world.edit;

import com.google.gson.JsonObject;

/** What an operation did, for the model. */
public record EditStats(String description, long visited, int changed, long unchanged, long masked, long outOfBounds, long millis) {

    public String text() {
        StringBuilder sb = new StringBuilder(description).append(": ").append(String.format("%,d", changed)).append(" blocks changed");
        if (unchanged > 0) sb.append(", ").append(String.format("%,d", unchanged)).append(" already as requested");
        if (masked > 0) sb.append(", ").append(String.format("%,d", masked)).append(" skipped by mask");
        if (outOfBounds > 0) sb.append(", ").append(String.format("%,d", outOfBounds)).append(" outside the world");
        sb.append(" (").append(millis).append(" ms)");
        return sb.toString();
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("changed", changed);
        o.addProperty("unchanged", unchanged);
        o.addProperty("masked", masked);
        o.addProperty("outOfBounds", outOfBounds);
        o.addProperty("visited", visited);
        o.addProperty("millis", millis);
        return o;
    }
}

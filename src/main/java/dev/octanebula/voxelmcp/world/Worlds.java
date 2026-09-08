package dev.octanebula.voxelmcp.world;

import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

/** Dimension lookup and bounds checks. */
public final class Worlds {
    private Worlds() {}

    public static String id(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    public static List<String> ids(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) out.add(id(level));
        return out;
    }

    /** {@code null} or blank selects the overworld. Accepts "the_nether" or "minecraft:the_nether". */
    public static ServerLevel level(MinecraftServer server, String dimension) throws ToolException {
        if (dimension == null || dimension.isBlank()) return server.overworld();
        Identifier wanted = Identifier.tryParse(dimension.contains(":") ? dimension : "minecraft:" + dimension);
        if (wanted != null) {
            for (ServerLevel level : server.getAllLevels()) {
                if (level.dimension().identifier().equals(wanted)) return level;
            }
        }
        throw new ToolException("unknown dimension '" + dimension + "'; available: " + String.join(", ", ids(server)));
    }

    public static void checkInBounds(ServerLevel level, BlockPos pos) throws ToolException {
        if (!level.isInWorldBounds(pos)) {
            throw new ToolException("position " + pos.toShortString() + " is outside the world; y must be within ["
                    + level.getMinY() + ", " + level.getMaxY() + "] and |x|,|z| < 30000000");
        }
    }
}

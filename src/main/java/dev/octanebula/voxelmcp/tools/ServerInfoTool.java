package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class ServerInfoTool implements Tool {
    @Override
    public String name() {
        return "server_info";
    }

    @Override
    public String description() {
        return "Describe the running Minecraft server: version, dimensions, online players with their positions, and tick health. Call this first to orient yourself.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object();
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        MinecraftServer server = ctx.server();
        return ServerThread.call(server, 10, () -> {
            JsonObject o = new JsonObject();
            o.addProperty("minecraft", server.getServerVersion());
            o.addProperty("loader", server.getServerModName());
            o.addProperty("voxelmcp", VoxelMcp.version());
            o.addProperty("mspt", Math.round(server.getAverageTickTimeNanos() / 1e5) / 10.0);
            JsonArray dims = new JsonArray();
            Worlds.ids(server).forEach(dims::add);
            o.add("dimensions", dims);
            JsonArray players = new JsonArray();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                BlockPos pos = p.blockPosition();
                JsonObject pj = new JsonObject();
                pj.addProperty("name", p.getName().getString());
                pj.addProperty("dimension", Worlds.id(p.level()));
                pj.addProperty("x", pos.getX());
                pj.addProperty("y", pos.getY());
                pj.addProperty("z", pos.getZ());
                pj.addProperty("yaw", Math.round(p.getYRot()));
                players.add(pj);
            }
            o.add("players", players);

            StringBuilder text = new StringBuilder();
            text.append("Minecraft ").append(server.getServerVersion())
                    .append(" (").append(server.getServerModName()).append("), VoxelMCP ").append(VoxelMcp.version())
                    .append(", ").append(o.get("mspt").getAsDouble()).append(" ms/tick\n");
            text.append("Dimensions: ").append(String.join(", ", Worlds.ids(server))).append('\n');
            if (players.isEmpty()) {
                text.append("Players: none online");
            } else {
                text.append("Players:");
                for (var pe : players) {
                    JsonObject pj = pe.getAsJsonObject();
                    text.append("\n  ").append(pj.get("name").getAsString())
                            .append(" at ").append(pj.get("x")).append(' ').append(pj.get("y")).append(' ').append(pj.get("z"))
                            .append(" in ").append(pj.get("dimension").getAsString())
                            .append(", yaw ").append(pj.get("yaw"));
                }
            }
            return ToolResult.text(text.toString(), o);
        });
    }
}

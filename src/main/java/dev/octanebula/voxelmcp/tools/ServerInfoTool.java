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
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
            Frame frame = ctx.origins().get(ctx.session());
            if (frame != null) o.add("origin", frame.toJson());
            JsonArray players = new JsonArray();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                BlockPos pos = p.blockPosition();
                Direction look = Direction.fromYRot(p.getYRot());
                JsonObject pj = new JsonObject();
                pj.addProperty("name", p.getName().getString());
                pj.addProperty("dimension", Worlds.id(p.level()));
                pj.addProperty("x", pos.getX());
                pj.addProperty("y", pos.getY());
                pj.addProperty("z", pos.getZ());
                pj.addProperty("facing", look.getName());
                if (frame != null && Worlds.id(p.level()).equals(frame.dimension())) {
                    BlockPos local = frame.toLocal(pos);
                    JsonObject lj = new JsonObject();
                    lj.addProperty("x", local.getX());
                    lj.addProperty("y", local.getY());
                    lj.addProperty("z", local.getZ());
                    lj.addProperty("facing", frame.toLocal(look).getName());
                    pj.add("local", lj);
                }
                players.add(pj);
            }
            o.add("players", players);

            StringBuilder text = new StringBuilder();
            text.append("Minecraft ").append(server.getServerVersion())
                    .append(" (").append(server.getServerModName()).append("), VoxelMCP ").append(VoxelMcp.version())
                    .append(", ").append(o.get("mspt").getAsDouble()).append(" ms/tick\n");
            text.append("Dimensions: ").append(String.join(", ", Worlds.ids(server))).append('\n');
            if (frame == null) {
                text.append("Origin: not set. Call set_origin before building.\n");
            } else {
                text.append("Origin: world (").append(frame.origin().getX()).append(", ").append(frame.origin().getY())
                        .append(", ").append(frame.origin().getZ()).append(") in ").append(frame.dimension())
                        .append(", local +z points ").append(frame.facing().getName()).append(". Use get_origin for the full frame.\n");
            }
            if (players.isEmpty()) {
                text.append("Players: none online");
            } else {
                text.append("Players:");
                for (var pe : players) {
                    JsonObject pj = pe.getAsJsonObject();
                    text.append("\n  ").append(pj.get("name").getAsString())
                            .append(" at world (").append(pj.get("x")).append(", ").append(pj.get("y")).append(", ").append(pj.get("z"))
                            .append(") in ").append(pj.get("dimension").getAsString())
                            .append(" facing ").append(pj.get("facing").getAsString());
                    if (pj.has("local")) {
                        JsonObject lj = pj.getAsJsonObject("local");
                        text.append("; local (").append(lj.get("x")).append(", ").append(lj.get("y")).append(", ").append(lj.get("z"))
                                .append(") facing ").append(lj.get("facing").getAsString());
                    }
                }
            }
            return ToolResult.text(text.toString(), o);
        });
    }
}

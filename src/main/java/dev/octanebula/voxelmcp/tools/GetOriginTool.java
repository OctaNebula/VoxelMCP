package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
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
import net.minecraft.server.level.ServerPlayer;

public final class GetOriginTool implements Tool {
    @Override
    public String name() {
        return "get_origin";
    }

    @Override
    public String description() {
        return "Describe the current origin and local frame, and where each online player is in local coordinates and which local direction they face.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object();
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        return ServerThread.call(ctx.server(), 10, () -> {
            JsonObject o = frame.toJson();
            JsonArray players = new JsonArray();
            StringBuilder text = new StringBuilder(frame.describe());
            for (ServerPlayer p : ctx.server().getPlayerList().getPlayers()) {
                boolean sameDimension = Worlds.id(p.level()).equals(frame.dimension());
                JsonObject pj = new JsonObject();
                pj.addProperty("name", p.getName().getString());
                if (sameDimension) {
                    BlockPos local = frame.toLocal(p.blockPosition());
                    Direction look = frame.toLocal(Direction.fromYRot(p.getYRot()));
                    pj.addProperty("x", local.getX());
                    pj.addProperty("y", local.getY());
                    pj.addProperty("z", local.getZ());
                    pj.addProperty("facing", look.getName());
                    text.append("\n").append(p.getName().getString()).append(" is at local (")
                            .append(local.getX()).append(", ").append(local.getY()).append(", ").append(local.getZ())
                            .append(") looking ").append(look.getName());
                } else {
                    pj.addProperty("dimension", Worlds.id(p.level()));
                    text.append("\n").append(p.getName().getString()).append(" is in ").append(Worlds.id(p.level()))
                            .append(", not the origin's dimension");
                }
                players.add(pj);
            }
            o.add("players", players);
            return ToolResult.text(text.toString(), o);
        });
    }
}

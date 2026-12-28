package dev.octanebula.voxelmcp.tools;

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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;

public final class SetOriginTool implements Tool {
    @Override
    public String name() {
        return "set_origin";
    }

    @Override
    public String description() {
        return "Set the origin and facing that all local coordinates are relative to. With no arguments it anchors to the "
                + "online player: origin at the ground block under their feet (even if they are flying), facing the way they look, so they stand at "
                + "local (0, 1, 0) looking toward +z. Pass x, y, z (world) and facing to place it explicitly instead. "
                + "The origin persists with the world.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                opt("player", Schema.string("anchor to this player by name; default: the only online player")),
                opt("x", Schema.integer("explicit origin, world X")),
                opt("y", Schema.integer("explicit origin, world Y (the ground block; local y=0)")),
                opt("z", Schema.integer("explicit origin, world Z")),
                opt("facing", Schema.enumOf("world direction that local +z points at; default south (no rotation)",
                        "north", "east", "south", "west")),
                opt("dimension", Schema.string("overworld (default), the_nether, or the_end; ignored when anchoring to a player"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        boolean explicit = args.has("x") || args.has("y") || args.has("z");
        if (explicit) {
            BlockPos pos = new BlockPos(args.integer("x"), args.integer("y"), args.integer("z"));
            Direction facing = parseFacing(args.string("facing", "south"));
            String dimension = args.string("dimension", null);
            return ServerThread.call(ctx.server(), 10, () -> {
                ServerLevel level = Worlds.level(ctx.server(), dimension);
                Worlds.checkInBounds(level, pos);
                return apply(ctx, new Frame(Worlds.id(level), pos, facing));
            });
        }
        String playerName = args.string("player", null);
        Direction override = args.has("facing") ? parseFacing(args.string("facing")) : null;
        return ServerThread.call(ctx.server(), 10, () -> {
            ServerPlayer player = findPlayer(ctx.server(), playerName);
            ServerLevel level = player.level();
            BlockPos feet = player.blockPosition();
            BlockPos ground = groundBelow(level, feet);
            int drop = feet.getY() - 1 - ground.getY();
            Direction facing = override != null ? override : Direction.fromYRot(player.getYRot());
            String note = drop > 0
                    ? "Note: " + player.getName().getString() + " was " + drop + " block(s) in the air, so the origin was dropped to the ground below them; they are at local (0, " + (drop + 1) + ", 0).\n"
                    : "";
            return apply(ctx, new Frame(Worlds.id(level), ground, facing), note);
        });
    }

    /** The first block at or below {@code feet - 1} that a player could stand on; the block under the feet if there is none within reach. */
    static BlockPos groundBelow(ServerLevel level, BlockPos feet) {
        BlockPos.MutableBlockPos p = feet.below().mutable();
        int floor = Math.max(level.getMinY(), feet.getY() - 1 - 256);
        while (p.getY() >= floor) {
            if (Worlds.blocksMotion(level.getBlockState(p))) return p.immutable();
            p.move(Direction.DOWN);
        }
        return feet.below();
    }

    private static ToolResult apply(ToolContext ctx, Frame frame) {
        return apply(ctx, frame, "");
    }

    private static ToolResult apply(ToolContext ctx, Frame frame, String note) {
        ctx.origins().set(ctx.session(), frame);
        JsonObject o = frame.toJson();
        return ToolResult.text("Origin set.\n" + note + frame.describe(), o);
    }

    static Direction parseFacing(String s) throws ToolException {
        Direction d = Direction.byName(s.toLowerCase());
        if (d == null || d.getAxis().isVertical()) {
            throw new ToolException("facing must be one of north, east, south, west; got '" + s + "'");
        }
        return d;
    }

    static ServerPlayer findPlayer(MinecraftServer server, String name) throws ToolException {
        return findPlayer(server, name, "anchor to; pass x, y, z (world coordinates) and facing instead");
    }

    /** @param purpose completes "nobody is online to ..." */
    static ServerPlayer findPlayer(MinecraftServer server, String name, String purpose) throws ToolException {
        List<ServerPlayer> players = server.getPlayerList().getPlayers();
        if (name != null) {
            for (ServerPlayer p : players) {
                if (p.getName().getString().equalsIgnoreCase(name)) return p;
            }
            throw new ToolException("no player named '" + name + "' is online; online: "
                    + (players.isEmpty() ? "(nobody)" : String.join(", ", players.stream().map(p -> p.getName().getString()).toList())));
        }
        if (players.isEmpty()) {
            throw new ToolException("nobody is online to " + purpose);
        }
        if (players.size() > 1) {
            throw new ToolException("several players are online; pass player: "
                    + String.join(", ", players.stream().map(p -> p.getName().getString()).toList()));
        }
        return players.getFirst();
    }
}

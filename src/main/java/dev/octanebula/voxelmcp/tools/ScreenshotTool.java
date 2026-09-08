package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.net.ScreenshotService;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class ScreenshotTool implements Tool {
    @Override
    public String name() {
        return "screenshot";
    }

    @Override
    public String description() {
        return "A real in-game screenshot with full lighting and textures, taken through a player's client: the player is moved "
                + "into spectator mode at the camera position, their client renders and captures the view, and they are put back. "
                + "Needs a player online whose client has VoxelMCP installed (singleplayer always does). Slower than render "
                + "(a second or two) and it briefly moves the player, so use render for quick checks and this for final looks.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("at", Schema.array("camera position, local [x, y, z] (the eye sits at the centre of that block)", Schema.integer(null))),
                opt("look_at", Schema.array("local [x, y, z] to aim the camera at; default: straight ahead along +z", Schema.integer(null))),
                opt("yaw", Schema.number("instead of look_at: local yaw in degrees, 0 = +z (south), 90 = -x (west)")),
                opt("pitch", Schema.number("instead of look_at: degrees down (positive) or up (negative)")),
                opt("fov", Schema.integer("field of view for the shot, 30-110; default: the player's setting")),
                opt("player", Schema.string("which online player to use; default: the only one")),
                opt("max_width", Schema.withDefault(Schema.integer("scale the image down to this width"), 1280)),
                opt("delay_ticks", Schema.withDefault(Schema.integer("ticks to wait for chunks to render before capturing"), 20))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        BlockPos at = args.pos("at");
        int fov = args.integer("fov", 0);
        if (fov != 0 && (fov < 30 || fov > 110)) throw new ToolException("fov must be between 30 and 110");
        int maxWidth = Math.clamp(args.integer("max_width", 1280), 256, 3840);
        int delay = Math.clamp(args.integer("delay_ticks", 20), 1, 200);
        String playerName = args.string("player", null);

        // camera in world space
        Vec3 eye = new Vec3(frame.toWorld(at).getX() + 0.5, frame.toWorld(at).getY() + 0.5, frame.toWorld(at).getZ() + 0.5);
        float yaw, pitch;
        if (args.has("look_at")) {
            BlockPos lookLocal = args.pos("look_at");
            BlockPos lw = frame.toWorld(lookLocal);
            double dx = lw.getX() + 0.5 - eye.x, dy = lw.getY() + 0.5 - eye.y, dz = lw.getZ() + 0.5 - eye.z;
            yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.hypot(dx, dz)));
        } else {
            double localYaw = args.number("yaw", 0);
            double[] dir = frame.toWorldVector(-Math.sin(Math.toRadians(localYaw)), 0, Math.cos(Math.toRadians(localYaw)));
            yaw = (float) Math.toDegrees(Math.atan2(-dir[0], dir[2]));
            pitch = (float) Math.clamp(args.number("pitch", 0), -90, 90);
        }
        final float fyaw = yaw, fpitch = pitch;

        record Saved(ServerPlayer player, ServerLevel level, Vec3 pos, float yaw, float pitch, GameType mode) {
        }
        Saved saved = ServerThread.call(ctx.server(), 10, () -> {
            ServerPlayer player = SetOriginTool.findPlayer(ctx.server(), playerName, "take a screenshot through; a player with the mod on their client must be in the world, or use render");
            if (!ScreenshotService.clientHasMod(player)) {
                throw new ToolException(player.getName().getString() + "'s client does not have VoxelMCP installed, so it cannot take screenshots. "
                        + "Install the mod on that client (Fabric + Fabric API + the VoxelMCP jar), or use render.");
            }
            ServerLevel target = Worlds.level(ctx.server(), frame.dimension());
            Saved s = new Saved(player, player.level(), player.position(), player.getYRot(), player.getXRot(), player.gameMode.getGameModeForPlayer());
            if (s.mode() != GameType.SPECTATOR) player.setGameMode(GameType.SPECTATOR);
            double feetY = eye.y - player.getEyeHeight();
            player.teleportTo(target, eye.x, feetY, eye.z, Set.of(), fyaw, fpitch, false);
            return s;
        });

        CompletableFuture<byte[]> future = ServerThread.call(ctx.server(), 10, () -> ScreenshotService.request(saved.player(), delay, maxWidth, fov));
        byte[] png;
        String failure = null;
        try {
            png = future.get(30, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            png = null;
            failure = "the client did not answer within 30 s";
        } catch (ExecutionException e) {
            png = null;
            failure = e.getCause() == null ? e.toString() : e.getCause().getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            png = null;
            failure = "interrupted";
        }
        // put the player back regardless
        ServerThread.call(ctx.server(), 10, () -> {
            ServerPlayer player = saved.player();
            if (!player.isRemoved()) {
                player.teleportTo(saved.level(), saved.pos().x, saved.pos().y, saved.pos().z, Set.of(), saved.yaw(), saved.pitch(), false);
                if (player.gameMode.getGameModeForPlayer() != saved.mode()) player.setGameMode(saved.mode());
            }
            return null;
        });
        if (png == null) throw new ToolException("screenshot failed: " + failure);

        JsonObject o = new JsonObject();
        o.addProperty("bytes", png.length);
        o.addProperty("player", saved.player().getName().getString());
        String text = "Screenshot through " + saved.player().getName().getString() + "'s client from local (" + at.toShortString() + ")"
                + (args.has("look_at") ? " looking at (" + args.pos("look_at").toShortString() + ")" : String.format(" yaw %.0f pitch %.0f", args.number("yaw", 0), args.number("pitch", 0)))
                + (fov != 0 ? ", fov " + fov : "") + ". The player has been returned to where they were.";
        return ToolResult.image(text, png, o);
    }
}

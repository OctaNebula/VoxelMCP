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
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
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
        return "A real in-game screenshot with full lighting, textures and sky, rendered by a player's game client. The tool "
                + "borrows that player's view for about a second: their screen shows the camera position, the frame is captured "
                + "with no HUD or hand, and their view returns; the player entity itself does not move. Needs a player online whose "
                + "client runs VoxelMCP (it must be able to reach this endpoint), and the camera must be within their view distance. "
                + "Use render for quick checks and this for final looks.";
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
                opt("delay_ticks", Schema.withDefault(Schema.integer("ticks to wait for chunks to render before capturing"), 20)),
                opt("save", Schema.string("also write the image to config/voxelmcp/images/<save>.png and report the path"))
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

        // which client: an online player whose game client is polling this endpoint
        String target = ServerThread.call(ctx.server(), 10, () -> {
            java.util.List<String> connected = ScreenshotService.connectedClients();
            ServerPlayer p = null;
            if (playerName != null) {
                p = SetOriginTool.findPlayer(ctx.server(), playerName, "take a screenshot through");
            } else {
                for (ServerPlayer sp : ctx.server().getPlayerList().getPlayers()) {
                    if (ScreenshotService.clientConnected(sp.getName().getString())) {
                        p = sp;
                        break;
                    }
                }
                if (p == null && !connected.isEmpty() && ctx.server().getPlayerList().getPlayers().isEmpty()) {
                    return connected.getFirst(); // a client polling without a matching online player (test harness); no world checks possible
                }
                if (p == null) p = SetOriginTool.findPlayer(ctx.server(), null, "take a screenshot through; a player whose client runs VoxelMCP must be in the world, or use render");
            }
            if (!ScreenshotService.clientConnected(p.getName().getString())) {
                throw new ToolException(p.getName().getString() + "'s game client is not running VoxelMCP (nothing is polling this endpoint for them). "
                        + "Install the mod on that client (Fabric loader + the VoxelMCP jar; it looks for the endpoint at http://127.0.0.1:8642 by "
                        + "default, configurable in config/voxelmcp-client.json), or use render.");
            }
            if (!Worlds.id(p.level()).equals(frame.dimension())) {
                throw new ToolException(p.getName().getString() + " is in " + Worlds.id(p.level()) + ", not the origin's dimension " + frame.dimension());
            }
            int viewChunks = ctx.server().getPlayerList().getViewDistance();
            double reach = Math.max(1, viewChunks - 1) * 16.0;
            double dist = Math.hypot(eye.x - p.getX(), eye.z - p.getZ());
            if (dist > reach) {
                throw new ToolException(String.format(java.util.Locale.ROOT, "the camera is %.0f blocks from %s but their client only has chunks within about %.0f blocks; "
                        + "move the camera closer, ask the player to come nearer, or use render", dist, p.getName().getString(), reach));
            }
            return p.getName().getString();
        });

        CompletableFuture<byte[]> future = ScreenshotService.request(target, eye.x, eye.y, eye.z, fyaw, fpitch, delay, maxWidth, fov);
        byte[] png;
        try {
            png = ScreenshotService.await(future, 30);
        } catch (TimeoutException e) {
            throw new ToolException("screenshot failed: " + target + "'s client did not answer within 30 s");
        } catch (ExecutionException e) {
            throw new ToolException("screenshot failed: " + (e.getCause() == null ? e.toString() : e.getCause().getMessage()));
        } catch (Exception e) {
            throw new ToolException("screenshot failed: " + e);
        }

        JsonObject o = new JsonObject();
        o.addProperty("bytes", png.length);
        o.addProperty("player", target);
        String savedNote = "";
        if (args.has("save")) {
            java.nio.file.Path saved = ImageStore.save(args.string("save"), png);
            o.addProperty("file", saved.toString());
            savedNote = " Saved to " + saved + ".";
        }
        int[] dims = ImageStore.pngSize(png);
        o.addProperty("width", dims[0]);
        o.addProperty("height", dims[1]);
        String text = "Screenshot rendered by " + target + "'s client from local (" + at.toShortString() + ")"
                + (args.has("look_at") ? " looking at (" + args.pos("look_at").toShortString() + ")" : String.format(" yaw %.0f pitch %.0f", args.number("yaw", 0), args.number("pitch", 0)))
                + (fov != 0 ? ", fov " + fov : "") + " (" + dims[0] + "x" + dims[1] + ")." + savedNote;
        return ToolResult.image(text, png, o);
    }
}

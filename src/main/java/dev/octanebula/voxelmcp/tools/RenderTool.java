package dev.octanebula.voxelmcp.tools;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.mcp.Args;
import dev.octanebula.voxelmcp.mcp.Schema;
import dev.octanebula.voxelmcp.mcp.Tool;
import dev.octanebula.voxelmcp.mcp.ToolContext;
import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.mcp.ToolResult;
import dev.octanebula.voxelmcp.render.Raycaster;
import dev.octanebula.voxelmcp.render.Snapshot;
import dev.octanebula.voxelmcp.world.Frame;
import dev.octanebula.voxelmcp.world.Region;
import dev.octanebula.voxelmcp.world.ServerThread;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Locale;

import static dev.octanebula.voxelmcp.mcp.Schema.opt;
import static dev.octanebula.voxelmcp.mcp.Schema.req;

public final class RenderTool implements Tool {
    @Override
    public String name() {
        return "render";
    }

    @Override
    public String description() {
        return "Look at a box of the world: returns an image rendered from a chosen side, orthographic, with real block textures and "
                + "shapes. Use it after building to check proportions, orientation and gaps, then fix and render again. 'view' is "
                + "where the camera stands relative to the box (the player who set the origin stands at the north); 'pitch' is "
                + "degrees looking down. Blocks outside the box are not drawn, so include the ground for context and enlarge the box "
                + "to zoom out. To look closely at a detail, raise 'zoom' and set 'focus' to the block you care about; the box still "
                + "decides what is drawn.";
    }

    @Override
    public JsonObject inputSchema() {
        return Schema.object(
                req("from", Schema.array("one corner of the box to render, local [x, y, z]", Schema.integer(null))),
                opt("to", Schema.array("opposite corner, inclusive, local [x, y, z]", Schema.integer(null))),
                opt("size", Schema.array("extent from 'from' as [width, height, depth]; use instead of 'to'", Schema.integer(null))),
                opt("view", Schema.withDefault(Schema.enumOf("camera position relative to the box",
                        "north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west", "top"), "north-east")),
                opt("yaw", Schema.number("camera heading in degrees instead of 'view', Minecraft convention: 0 looks south, 90 west, 180 north, 270 east; 45 is the north-east view, 26.6 the 2:1 pixel-art isometric")),
                opt("pitch", Schema.withDefault(Schema.number("degrees the camera looks down, 0..90"), 30)),
                opt("width", Schema.withDefault(Schema.integer("image width in pixels, 64..1600"), 800)),
                opt("height", Schema.withDefault(Schema.integer("image height in pixels, 64..1600"), 600)),
                opt("zoom", Schema.withDefault(Schema.number("magnification: 1 fits the whole box, 2 shows half of it at twice the size, 0.5 adds margin"), 1)),
                opt("supersample", Schema.withDefault(Schema.integer("render at this multiple of the size and average down, 1..4: smooth edges for small images"), 1)),
                opt("focus", Schema.array("local [x, y, z] to centre the image on; default: the box centre. Combine with zoom to inspect a detail", Schema.integer(null))),
                opt("background", Schema.withDefault(Schema.string("'sky', 'transparent', or a hex colour like #101418"), "sky")),
                opt("save", Schema.string("also write the image to config/voxelmcp/images/<save>.png and report the path"))
        );
    }

    @Override
    public ToolResult call(Args args, ToolContext ctx) throws ToolException {
        Frame frame = ctx.frame();
        Region region = Region.fromArgs(args);
        String view = args.string("view", "north-east").toLowerCase(Locale.ROOT);
        double pitch = Math.clamp(args.number("pitch", 30), 0, 90);
        int width = Math.clamp(args.integer("width", 800), 64, 1600);
        int height = Math.clamp(args.integer("height", 600), 64, 1600);
        double zoom = Math.clamp(args.number("zoom", 1), 0.25, 16);
        int supersample = Math.clamp(args.integer("supersample", 1), 1, 4);
        Double yaw = args.has("yaw") ? ((args.number("yaw") % 360) + 360) % 360 : null;
        BlockPos focusLocal = args.has("focus") ? args.pos("focus") : null;
        if (region.volume() > VoxelMcp.config().maxRenderBlocks) {
            throw new ToolException("box " + region.describe() + " is " + String.format("%,d", region.volume())
                    + " blocks; render at most " + String.format("%,d", VoxelMcp.config().maxRenderBlocks) + " (maxRenderBlocks in config)");
        }

        // camera in local space: azimuth of the camera position, looking at the centre
        double[] camDir = switch (view) {
            case "north" -> new double[]{0, 0, -1};
            case "north-east" -> new double[]{1, 0, -1};
            case "east" -> new double[]{1, 0, 0};
            case "south-east" -> new double[]{1, 0, 1};
            case "south" -> new double[]{0, 0, 1};
            case "south-west" -> new double[]{-1, 0, 1};
            case "west" -> new double[]{-1, 0, 0};
            case "north-west" -> new double[]{-1, 0, -1};
            case "top" -> new double[]{0, 0, -1};
            default -> throw new ToolException("view must be one of north, north-east, east, south-east, south, south-west, west, north-west, top");
        };
        if (view.equals("top")) pitch = 89.9;
        else if (yaw != null) {
            camDir = new double[]{Math.sin(Math.toRadians(yaw)), 0, -Math.cos(Math.toRadians(yaw))};
            view = String.format(Locale.ROOT, "heading %.1f°", yaw);
        }
        double az = Math.hypot(camDir[0], camDir[2]);
        double cosP = Math.cos(Math.toRadians(pitch)), sinP = Math.sin(Math.toRadians(pitch));
        double[] forwardLocal = {-camDir[0] / az * cosP, -sinP, -camDir[2] / az * cosP};
        double[] forward = normalize(frame.toWorldVector(forwardLocal[0], forwardLocal[1], forwardLocal[2]));
        double[] worldUp = {0, 1, 0};
        double[] right = normalize(cross(forward, worldUp));
        double[] up = normalize(cross(right, forward));

        // world-aligned box of the region
        BlockPos a = frame.toWorld(region.minX(), region.minY(), region.minZ());
        BlockPos b = frame.toWorld(region.maxX(), region.maxY(), region.maxZ());
        int wx0 = Math.min(a.getX(), b.getX()), wy0 = Math.min(a.getY(), b.getY()), wz0 = Math.min(a.getZ(), b.getZ());
        int wx1 = Math.max(a.getX(), b.getX()), wy1 = Math.max(a.getY(), b.getY()), wz1 = Math.max(a.getZ(), b.getZ());
        double[] boxCenter = {(wx0 + wx1 + 1) / 2.0, (wy0 + wy1 + 1) / 2.0, (wz0 + wz1 + 1) / 2.0};
        double[] center = boxCenter;
        if (focusLocal != null) {
            BlockPos fw = frame.toWorld(focusLocal);
            center = new double[]{fw.getX() + 0.5, fw.getY() + 0.5, fw.getZ() + 0.5};
        }

        // fit: project the box corners onto the screen axes
        double minR = Double.MAX_VALUE, maxR = -Double.MAX_VALUE, minU = Double.MAX_VALUE, maxU = -Double.MAX_VALUE;
        for (int cx = 0; cx < 2; cx++) for (int cy = 0; cy < 2; cy++) for (int cz = 0; cz < 2; cz++) {
            double px = (cx == 0 ? wx0 : wx1 + 1) - boxCenter[0], py = (cy == 0 ? wy0 : wy1 + 1) - boxCenter[1], pz = (cz == 0 ? wz0 : wz1 + 1) - boxCenter[2];
            double pr = px * right[0] + py * right[1] + pz * right[2], pu = px * up[0] + py * up[1] + pz * up[2];
            minR = Math.min(minR, pr); maxR = Math.max(maxR, pr); minU = Math.min(minU, pu); maxU = Math.max(maxU, pu);
        }
        double scale = Math.max((maxR - minR) / (width * 0.94), (maxU - minU) / (height * 0.94)) / zoom;
        if (scale <= 0) scale = 0.05;

        ServerLevel level = Worlds.level(ctx.server(), frame.dimension());
        long t0 = System.nanoTime();
        Snapshot snap = ServerThread.call(ctx.server(), 60, () -> Snapshot.take(level, wx0, wy0, wz0, wx1, wy1, wz1));
        long t1 = System.nanoTime();
        Raycaster.Camera cam = new Raycaster.Camera(forward, right, up, center, scale, width, height);
        Raycaster caster = new Raycaster(snap, cam).withSupersample(supersample);
        String bg = args.string("background", "sky").trim().toLowerCase(Locale.ROOT);
        if (bg.equals("transparent")) caster.withBackground(-1);
        else if (bg.startsWith("#") && bg.length() == 7) {
            try {
                caster.withBackground(Integer.parseInt(bg.substring(1), 16));
            } catch (NumberFormatException e) {
                throw new ToolException("background must be 'sky', 'transparent', or #rrggbb");
            }
        } else if (!bg.equals("sky")) throw new ToolException("background must be 'sky', 'transparent', or #rrggbb");
        BufferedImage img = caster.render();
        double coverage = caster.coverage();
        boolean textured = caster.textured();
        long t2 = System.nanoTime();
        byte[] png;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            png = out.toByteArray();
        } catch (IOException e) {
            throw new ToolException("could not encode PNG: " + e.getMessage());
        }

        String text = "Rendered " + region.describe() + " from " + (yaw != null ? view : "the " + view) + (view.equals("top") ? "" : ", " + Math.round(pitch) + "° down")
                + (focusLocal != null ? ", centred on (" + focusLocal.toShortString() + ")" : "")
                + (zoom != 1 ? String.format(Locale.ROOT, ", zoom %.2g", zoom) : "")
                + "; 1 block ≈ " + String.format(Locale.ROOT, "%.1f", 1 / scale) + " px. "
                + "In the image, local +x (east) points " + screenDirection(frame, right, up, 1, 0, 0)
                + ", +z (south, away from the player) points " + screenDirection(frame, right, up, 0, 0, 1)
                + ", +y points " + screenDirection(frame, right, up, 0, 1, 0) + ". "
                + (coverage == 0 ? "Nothing but sky: the box holds no blocks. "
                    : String.format(Locale.ROOT, "Blocks cover %.0f%% of the image. ", coverage * 100))
                + (textured || coverage == 0 ? "" : "Flat colours: block textures are unavailable"
                    + (dev.octanebula.voxelmcp.render.Textures.unavailableReason() != null ? " (" + dev.octanebula.voxelmcp.render.Textures.unavailableReason() + ")" : "") + ". ")
                + String.format(Locale.ROOT, "(snapshot %d ms, render %d ms, %d KB)", (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000, png.length / 1024);
        JsonObject o = new JsonObject();
        if (args.has("save")) {
            java.nio.file.Path saved = ImageStore.save(args.string("save"), png);
            o.addProperty("file", saved.toString());
            text += " Saved to " + saved + ".";
        }
        o.addProperty("view", view);
        if (yaw != null) o.addProperty("yaw", yaw);
        o.addProperty("pitch", pitch);
        o.addProperty("supersample", supersample);
        o.addProperty("pixelsPerBlock", 1 / scale);
        o.addProperty("zoom", zoom);
        o.addProperty("coverage", coverage);
        o.addProperty("textured", textured);
        o.addProperty("width", width);
        o.addProperty("height", height);
        return ToolResult.image(text, png, o);
    }

    private static String screenDirection(Frame frame, double[] right, double[] up, double lx, double ly, double lz) {
        double[] v = frame.toWorldVector(lx, ly, lz);
        double sx = v[0] * right[0] + v[1] * right[1] + v[2] * right[2];
        double sy = v[0] * up[0] + v[1] * up[1] + v[2] * up[2];
        if (Math.hypot(sx, sy) < 0.05) return "toward the camera";
        double ang = Math.toDegrees(Math.atan2(sy, sx)); // 0 = right, 90 = up
        String[] names = {"right", "upper-right", "up", "upper-left", "left", "lower-left", "down", "lower-right"};
        int idx = (int) Math.floor(((ang + 360 + 22.5) % 360) / 45);
        return names[idx];
    }

    private static double[] normalize(double[] v) {
        double l = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        return new double[]{v[0] / l, v[1] / l, v[2] / l};
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }
}

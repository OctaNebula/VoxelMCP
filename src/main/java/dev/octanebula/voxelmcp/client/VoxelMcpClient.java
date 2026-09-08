package dev.octanebula.voxelmcp.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.octanebula.voxelmcp.VoxelMcp;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * Client side of the screenshot tool. A background thread long-polls the VoxelMCP endpoint for
 * capture requests addressed to this player. For each one the client borrows its own view: an
 * invisible client-side marker entity becomes the camera entity at the requested pose, the HUD
 * and the first-person hand are left out (see the client mixins), the frame is captured after
 * the requested ticks, and the view goes back to the player. The player entity never moves.
 * Talks HTTP only, so no Fabric API and no packet codecs. Only ever loaded on a client.
 */
@Environment(EnvType.CLIENT)
public final class VoxelMcpClient implements ClientModInitializer {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MARKER_ID_BASE = Integer.MIN_VALUE + 0x5A5A00;

    /** {@code config/voxelmcp-client.json}. */
    public static final class ClientConfig {
        public String endpoint = "http://127.0.0.1:8642";
        public String token = "";
    }

    private static volatile boolean capturing;
    /** Set on the client thread once the settle delay has passed; consumed by the render mixin at the end of the next full frame. */
    private static volatile Runnable armed;
    private ClientConfig config;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public static boolean isCapturing() {
        return capturing;
    }

    /** Called by the GameRenderer mixin at the tail of every frame that rendered the level. */
    public static void onFrameRendered() {
        Runnable r = armed;
        if (r != null) {
            armed = null;
            r.run();
        }
    }

    @Override
    public void onInitializeClient() {
        config = loadConfig();
        Thread t = new Thread(this::pollLoop, "voxelmcp-client-poll");
        t.setDaemon(true);
        t.start();
        VoxelMcp.LOGGER.info("VoxelMCP client ready; polling {} for screenshot requests", config.endpoint);
    }

    private static ClientConfig loadConfig() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("voxelmcp-client.json");
        ClientConfig cfg = new ClientConfig();
        try {
            if (Files.exists(path)) {
                ClientConfig read = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), ClientConfig.class);
                if (read != null) cfg = read;
            } else {
                Files.createDirectories(path.getParent());
                Files.writeString(path, GSON.toJson(cfg), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            VoxelMcp.LOGGER.warn("could not read {}, using defaults", path, e);
        }
        return cfg;
    }

    private HttpRequest.Builder request(String path) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(config.endpoint + path));
        if (config.token != null && !config.token.isBlank()) b.header("Authorization", "Bearer " + config.token.trim());
        return b;
    }

    private void pollLoop() {
        String registered = null;
        while (true) {
            try {
                Minecraft mc = Minecraft.getInstance();
                if (mc.player == null || mc.level == null) {
                    if (registered != null) {
                        unregister(registered);
                        registered = null;
                    }
                    Thread.sleep(2000);
                    continue;
                }
                String name = mc.player.getName().getString();
                registered = name;
                HttpResponse<String> res = http.send(request("/client/poll?player=" + URLEncoder.encode(name, StandardCharsets.UTF_8))
                        .timeout(Duration.ofSeconds(40)).GET().build(), HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 200) {
                    handle(mc, JsonParser.parseString(res.body()).getAsJsonObject());
                } else if (res.statusCode() == 401) {
                    VoxelMcp.LOGGER.warn("VoxelMCP endpoint rejected the client token; set token in config/voxelmcp-client.json");
                    Thread.sleep(30_000);
                } else if (res.statusCode() != 204) {
                    Thread.sleep(5000);
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                // endpoint down or unreachable: retry quietly
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException ie) {
                    return;
                }
            }
        }
    }

    private void handle(Minecraft mc, JsonObject r) throws Exception {
        int id = r.get("id").getAsInt();
        double x = r.get("x").getAsDouble(), y = r.get("y").getAsDouble(), z = r.get("z").getAsDouble();
        float yaw = r.get("yaw").getAsFloat(), pitch = r.get("pitch").getAsFloat();
        int delayTicks = Math.max(1, r.get("delayTicks").getAsInt()), maxWidth = r.get("maxWidth").getAsInt(), fov = r.get("fov").getAsInt();

        final Object[] state = new Object[3]; // camera entity, previous fov, previous pauseOnLostFocus
        CompletableFuture<String> setup = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                if (mc.level == null || mc.player == null) throw new IllegalStateException("no world is loaded on the client");
                state[1] = fov > 0 ? mc.options.fov().get() : null;
                if (fov > 0) mc.options.fov().set(fov);
                state[2] = mc.options.pauseOnLostFocus;
                mc.options.pauseOnLostFocus = false;
                closeScreen(mc);
                mc.gameRenderer.setRenderBlockOutline(false);
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("marker"));
                Marker marker = new Marker(type, mc.level);
                marker.setId(MARKER_ID_BASE + (id & 0xFFFF));
                marker.setPos(x, y, z);
                marker.absSnapRotationTo(yaw, pitch);
                marker.setNoGravity(true);
                mc.level.addEntity(marker);
                mc.setCameraEntity(marker);
                state[0] = marker;
                capturing = true;
                setup.complete(null);
            } catch (Exception e) {
                setup.complete(e.toString());
            }
        });
        String setupError = setup.get();
        if (setupError != null) {
            mc.execute(() -> restore(mc, state));
            postError(id, "could not set up the camera: " + setupError);
            return;
        }
        Thread.sleep(delayTicks * 50L);

        // Arm the capture; the GameRenderer mixin fires it at the end of the next full frame, so the
        // render target holds a complete picture. Nothing else touches the screen or the buffer here.
        CompletableFuture<byte[]> shot = new CompletableFuture<>();
        armed = () -> {
            try {
                Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                    try {
                        shot.complete(encode(image, maxWidth));
                    } catch (Exception e) {
                        shot.completeExceptionally(e);
                    } finally {
                        image.close();
                        restore(mc, state);
                    }
                });
            } catch (Exception e) {
                restore(mc, state);
                shot.completeExceptionally(e);
            }
        };
        byte[] png;
        try {
            png = shot.get(15, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            armed = null;
            mc.execute(() -> restore(mc, state));
            postError(id, "could not capture: " + (e.getCause() == null ? e : e.getCause()));
            return;
        }
        HttpResponse<String> res = http.send(request("/client/result/" + id).header("Content-Type", "image/png")
                .POST(HttpRequest.BodyPublishers.ofByteArray(png)).build(), HttpResponse.BodyHandlers.ofString());
        VoxelMcp.LOGGER.debug("screenshot {}: {} bytes posted, server said {}", id, png.length, res.statusCode());
    }

    private void unregister(String name) {
        try {
            http.send(request("/client/poll?player=" + URLEncoder.encode(name, StandardCharsets.UTF_8)).DELETE().build(), HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {
        }
    }

    private void postError(int id, String reason) {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("error", reason);
            http.send(request("/client/result/" + id).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(o.toString())).build(), HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {
        }
    }

    /** Closes any open screen (pause menu, chat) without rendering a transitional frame. */
    private static void closeScreen(Minecraft mc) {
        try {
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
        } catch (Exception ignored) {
        }
    }

    private static void restore(Minecraft mc, Object[] state) {
        capturing = false;
        if (state[2] instanceof Boolean b) mc.options.pauseOnLostFocus = b;
        mc.gameRenderer.setRenderBlockOutline(true);
        if (mc.player != null && mc.getCameraEntity() != mc.player) mc.setCameraEntity(mc.player);
        if (state[0] instanceof Entity camera && mc.level != null) {
            mc.level.removeEntity(camera.getId(), Entity.RemovalReason.DISCARDED);
            state[0] = null;
        }
        if (state[1] instanceof Integer fov) mc.options.fov().set(fov);
    }

    private static byte[] encode(NativeImage image, int maxWidth) throws Exception {
        NativeImage out = image;
        boolean scaled = false;
        if (maxWidth > 0 && image.getWidth() > maxWidth) {
            int w = maxWidth, h = Math.max(1, image.getHeight() * maxWidth / image.getWidth());
            out = new NativeImage(w, h, false);
            image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), out);
            scaled = true;
        }
        Path tmp = Files.createTempFile("voxelmcp-shot", ".png");
        try {
            out.writeToFile(tmp);
            return Files.readAllBytes(tmp);
        } finally {
            Files.deleteIfExists(tmp);
            if (scaled) out.close();
        }
    }
}

package dev.octanebula.voxelmcp.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.net.ScreenshotPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Client side of the screenshot tool. A request spawns an invisible client-only marker entity
 * at the camera pose and makes it the camera entity, so the world renders from there without
 * moving the player. After the requested ticks the main render target is captured, scaled,
 * encoded and streamed back; then the camera returns to the player and the marker is removed.
 * Only ever loaded on a client.
 */
@Environment(EnvType.CLIENT)
public final class VoxelMcpClient implements ClientModInitializer {
    private static final int MARKER_ID_BASE = Integer.MIN_VALUE + 0x5A5A00;

    private static final class Capture {
        final ScreenshotPayloads.Request request;
        final Integer previousFov;
        final boolean previousPauseOnLostFocus;
        Entity camera;
        int ticksLeft;

        Capture(ScreenshotPayloads.Request request, Integer previousFov, boolean previousPauseOnLostFocus) {
            this.request = request;
            this.previousFov = previousFov;
            this.previousPauseOnLostFocus = previousPauseOnLostFocus;
            this.ticksLeft = Math.max(1, request.delayTicks());
        }
    }

    /** True while a capture is pending or in progress; the HUD and the first-person hand are skipped meanwhile. */
    public static boolean isCapturing() {
        return capturing;
    }

    private Capture active;
    private final java.util.ArrayDeque<ScreenshotPayloads.Request> queue = new java.util.ArrayDeque<>();
    /** While true, every vanilla HUD element is skipped so captures show only the world. */
    private static volatile boolean capturing;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ScreenshotPayloads.Request.TYPE, (request, context) -> queue.add(request));
        for (Identifier id : new Identifier[]{VanillaHudElements.MISC_OVERLAYS, VanillaHudElements.CROSSHAIR, VanillaHudElements.SPECTATOR_MENU,
                VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
                VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL,
                VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.SPECTATOR_TOOLTIP, VanillaHudElements.MOB_EFFECTS, VanillaHudElements.BOSS_BAR,
                VanillaHudElements.SCOREBOARD, VanillaHudElements.OVERLAY_MESSAGE, VanillaHudElements.TITLE_AND_SUBTITLE, VanillaHudElements.CHAT,
                VanillaHudElements.PLAYER_LIST, VanillaHudElements.SUBTITLES}) {
            HudElementRegistry.replaceElement(id, original -> (extractor, delta) -> {
                if (!capturing) original.extractRenderState(extractor, delta);
            });
        }
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (active == null) {
                ScreenshotPayloads.Request next = queue.poll();
                if (next != null) begin(mc, next);
                return;
            }
            if (--active.ticksLeft > 0) return;
            Capture c = active;
            active = null;
            capture(mc, c);
        });
    }

    private void begin(Minecraft mc, ScreenshotPayloads.Request request) {
        if (mc.level == null || mc.player == null) {
            fail(request.id(), "no world is loaded on the client");
            return;
        }
        Integer previousFov = null;
        if (request.fov() > 0) {
            previousFov = mc.options.fov().get();
            mc.options.fov().set(request.fov());
        }
        Capture c = new Capture(request, previousFov, mc.options.pauseOnLostFocus);
        // an unfocused window opens the pause menu; keep it closed for the duration and hide the block outline
        mc.options.pauseOnLostFocus = false;
        closeScreen(mc);
        mc.gameRenderer.setRenderBlockOutline(false);
        try {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("marker"));
            Marker marker = new Marker(type, mc.level);
            marker.setId(MARKER_ID_BASE + (request.id() & 0xFFFF));
            marker.setPos(request.x(), request.y(), request.z());
            marker.absSnapRotationTo(request.yaw(), request.pitch());
            marker.setNoGravity(true);
            mc.level.addEntity(marker);
            mc.setCameraEntity(marker);
            c.camera = marker;
            capturing = true;
            active = c;
        } catch (Exception e) {
            restore(mc, c);
            fail(request.id(), "could not set up the camera: " + e);
        }
    }

    private void capture(Minecraft mc, Capture c) {
        closeScreen(mc);
        try {
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                try {
                    send(c.request.id(), encode(image, c.request.maxWidth()));
                } catch (Exception e) {
                    fail(c.request.id(), "could not encode screenshot: " + e);
                } finally {
                    image.close();
                    restore(mc, c);
                }
            });
        } catch (Exception e) {
            restore(mc, c);
            fail(c.request.id(), "could not capture: " + e);
        }
    }

    private static void closeScreen(Minecraft mc) {
        try {
            mc.setScreenAndShow(null);
        } catch (Exception ignored) {
        }
    }

    private static void restore(Minecraft mc, Capture c) {
        capturing = false;
        mc.options.pauseOnLostFocus = c.previousPauseOnLostFocus;
        mc.gameRenderer.setRenderBlockOutline(true);
        if (mc.player != null && mc.getCameraEntity() != mc.player) mc.setCameraEntity(mc.player);
        if (c.camera != null && mc.level != null) {
            mc.level.removeEntity(c.camera.getId(), Entity.RemovalReason.DISCARDED);
            c.camera = null;
        }
        if (c.previousFov != null) mc.options.fov().set(c.previousFov);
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

    private static void send(int id, byte[] png) {
        int total = (png.length + ScreenshotPayloads.CHUNK_BYTES - 1) / ScreenshotPayloads.CHUNK_BYTES;
        for (int i = 0; i < total; i++) {
            int from = i * ScreenshotPayloads.CHUNK_BYTES, to = Math.min(png.length, from + ScreenshotPayloads.CHUNK_BYTES);
            ClientPlayNetworking.send(new ScreenshotPayloads.Chunk(id, i, total, java.util.Arrays.copyOfRange(png, from, to)));
        }
        VoxelMcp.LOGGER.debug("screenshot {} sent: {} bytes in {} chunks", id, png.length, total);
    }

    private static void fail(int id, String reason) {
        ClientPlayNetworking.send(new ScreenshotPayloads.Chunk(id, 0, 0, reason.getBytes(StandardCharsets.UTF_8)));
    }
}

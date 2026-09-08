package dev.octanebula.voxelmcp.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.net.ScreenshotPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Client side of the screenshot tool: on request, waits a few ticks for the world to render
 * at the new camera position, grabs the main render target, scales it down, and streams the
 * PNG back in chunks. Only ever loaded on a client.
 */
@Environment(EnvType.CLIENT)
public final class VoxelMcpClient implements ClientModInitializer {
    private record Pending(int id, int ticksLeft, int maxWidth, int fov, Integer previousFov) {
    }

    private final Deque<Pending> queue = new ArrayDeque<>();

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ScreenshotPayloads.Request.TYPE, (request, context) -> {
            Minecraft mc = context.client();
            Integer previousFov = null;
            if (request.fov() > 0) {
                previousFov = mc.options.fov().get();
                mc.options.fov().set(request.fov());
            }
            queue.add(new Pending(request.id(), Math.max(1, request.delayTicks()), request.maxWidth(), request.fov(), previousFov));
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Pending p = queue.peek();
            if (p == null) return;
            if (p.ticksLeft() > 1) {
                queue.poll();
                queue.addFirst(new Pending(p.id(), p.ticksLeft() - 1, p.maxWidth(), p.fov(), p.previousFov()));
                return;
            }
            queue.poll();
            capture(mc, p);
        });
    }

    private void capture(Minecraft mc, Pending p) {
        try {
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                try {
                    byte[] png = encode(image, p.maxWidth());
                    send(p.id(), png);
                } catch (Exception e) {
                    fail(p.id(), "could not encode screenshot: " + e);
                } finally {
                    image.close();
                    if (p.previousFov() != null) mc.options.fov().set(p.previousFov());
                }
            });
        } catch (Exception e) {
            if (p.previousFov() != null) mc.options.fov().set(p.previousFov());
            fail(p.id(), "could not capture: " + e);
        }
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
            byte[] part = java.util.Arrays.copyOfRange(png, from, to);
            ClientPlayNetworking.send(new ScreenshotPayloads.Chunk(id, i, total, part));
        }
        VoxelMcp.LOGGER.debug("screenshot {} sent: {} bytes in {} chunks", id, png.length, total);
    }

    private static void fail(int id, String reason) {
        ClientPlayNetworking.send(new ScreenshotPayloads.Chunk(id, 0, 0, reason.getBytes(StandardCharsets.UTF_8)));
    }
}

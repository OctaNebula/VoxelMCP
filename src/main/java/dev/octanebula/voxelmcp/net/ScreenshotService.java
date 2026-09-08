package dev.octanebula.voxelmcp.net;

import dev.octanebula.voxelmcp.VoxelMcp;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Server side: sends capture requests and reassembles the chunked replies. */
public final class ScreenshotService {
    private static final AtomicInteger IDS = new AtomicInteger(1);
    private static final Map<Integer, Pending> PENDING = new ConcurrentHashMap<>();

    private ScreenshotService() {}

    private static final class Pending {
        final CompletableFuture<byte[]> future = new CompletableFuture<>();
        final java.util.TreeMap<Integer, byte[]> parts = new java.util.TreeMap<>();
        int total = -1;
    }

    /** Registers the reply handler; call once from the common initializer. */
    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(ScreenshotPayloads.Chunk.TYPE, (chunk, context) -> {
            Pending p = PENDING.get(chunk.id());
            if (p == null) return;
            if (chunk.total() == 0) {
                PENDING.remove(chunk.id());
                p.future.completeExceptionally(new IllegalStateException(new String(chunk.data(), StandardCharsets.UTF_8)));
                return;
            }
            synchronized (p) {
                p.total = chunk.total();
                p.parts.put(chunk.index(), chunk.data());
                if (p.parts.size() == p.total) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    p.parts.values().forEach(b -> out.writeBytes(b));
                    PENDING.remove(chunk.id());
                    p.future.complete(out.toByteArray());
                }
            }
        });
    }

    public static boolean clientHasMod(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, ScreenshotPayloads.Request.TYPE);
    }

    /** Asks the player's client to render from a virtual camera; the future completes with PNG bytes. */
    public static CompletableFuture<byte[]> request(ServerPlayer player, double x, double y, double z, float yaw, float pitch,
                                                    int delayTicks, int maxWidth, int fov) {
        int id = IDS.getAndIncrement();
        Pending p = new Pending();
        PENDING.put(id, p);
        ServerPlayNetworking.send(player, new ScreenshotPayloads.Request(id, x, y, z, yaw, pitch, delayTicks, maxWidth, fov));
        VoxelMcp.LOGGER.debug("screenshot {} requested from {}", id, player.getName().getString());
        return p.future;
    }

    public static void cancel(int id) {
        PENDING.remove(id);
    }
}

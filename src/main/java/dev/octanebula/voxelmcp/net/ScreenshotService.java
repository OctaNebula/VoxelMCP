package dev.octanebula.voxelmcp.net;

import com.google.gson.JsonObject;
import dev.octanebula.voxelmcp.VoxelMcp;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Server side of the screenshot channel. Clients running the mod long-poll
 * {@code GET /client/poll?player=NAME} on the MCP endpoint for capture requests and answer with
 * {@code POST /client/result/ID} carrying the PNG. No Minecraft networking involved, so no
 * Fabric API and no packet codecs; the same channel works for singleplayer and remote servers
 * as long as the client can reach the endpoint.
 */
public final class ScreenshotService {
    /** A client is considered connected if it polled within this window (one long-poll cycle plus margin). */
    private static final long CONNECTED_MS = 30_000;

    public record Request(int id, double x, double y, double z, float yaw, float pitch, int delayTicks, int maxWidth, int fov) {
        public JsonObject toJson() {
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            o.addProperty("x", x);
            o.addProperty("y", y);
            o.addProperty("z", z);
            o.addProperty("yaw", yaw);
            o.addProperty("pitch", pitch);
            o.addProperty("delayTicks", delayTicks);
            o.addProperty("maxWidth", maxWidth);
            o.addProperty("fov", fov);
            return o;
        }
    }

    private static final AtomicInteger IDS = new AtomicInteger(1);
    private static final Map<String, Deque<Request>> QUEUES = new ConcurrentHashMap<>();
    private static final Map<Integer, CompletableFuture<byte[]>> PENDING = new ConcurrentHashMap<>();
    private record Seen(String name, long at) {}
    private static final Map<String, Seen> LAST_SEEN = new ConcurrentHashMap<>();

    private ScreenshotService() {}

    private static String key(String player) {
        return player.toLowerCase(java.util.Locale.ROOT);
    }

    public static boolean clientConnected(String player) {
        Seen s = LAST_SEEN.get(key(player));
        return s != null && System.currentTimeMillis() - s.at() < CONNECTED_MS;
    }

    /** Original-case names of clients that polled recently. */
    public static java.util.List<String> connectedClients() {
        long now = System.currentTimeMillis();
        java.util.List<String> out = new java.util.ArrayList<>();
        LAST_SEEN.forEach((k, s) -> {
            if (now - s.at() < CONNECTED_MS) out.add(s.name());
        });
        return out;
    }

    private static final java.util.Set<String> DISCONNECTED = ConcurrentHashMap.newKeySet();

    /** A client leaving the world or shutting down: it stops counting as connected at once and any in-flight poll returns. */
    public static void disconnect(String player) {
        String k = key(player);
        LAST_SEEN.remove(k);
        Deque<Request> q = QUEUES.get(k);
        if (q != null) {
            synchronized (q) {
                DISCONNECTED.add(k);
                q.notifyAll();
            }
        }
    }

    /** Queues a capture for the named client; the future completes with PNG bytes or fails with the client's reason. */
    public static CompletableFuture<byte[]> request(String player, double x, double y, double z, float yaw, float pitch,
                                                    int delayTicks, int maxWidth, int fov) {
        int id = IDS.getAndIncrement();
        CompletableFuture<byte[]> future = new CompletableFuture<>();
        PENDING.put(id, future);
        Request r = new Request(id, x, y, z, yaw, pitch, delayTicks, maxWidth, fov);
        Deque<Request> q = QUEUES.computeIfAbsent(key(player), k -> new ArrayDeque<>());
        synchronized (q) {
            q.add(r);
            q.notifyAll();
        }
        VoxelMcp.LOGGER.debug("screenshot {} queued for {}", id, player);
        return future;
    }

    /** Called by the HTTP poll handler: blocks up to {@code timeoutMs} for the next request for this client. */
    public static Request poll(String player, long timeoutMs) throws InterruptedException {
        String k = key(player);
        DISCONNECTED.remove(k);
        LAST_SEEN.put(k, new Seen(player, System.currentTimeMillis()));
        Deque<Request> q = QUEUES.computeIfAbsent(k, x -> new ArrayDeque<>());
        long deadline = System.currentTimeMillis() + timeoutMs;
        synchronized (q) {
            while (q.isEmpty()) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) return null;
                q.wait(Math.min(left, 1000));
                if (DISCONNECTED.remove(k)) return null; // unregistered while waiting: leave without re-registering
            }
            return q.poll();
        }
    }

    /** Called by the HTTP result handler. */
    public static boolean complete(int id, byte[] png, String error) {
        CompletableFuture<byte[]> f = PENDING.remove(id);
        if (f == null) return false;
        if (error != null) f.completeExceptionally(new IllegalStateException(error));
        else f.complete(png);
        return true;
    }

    public static byte[] await(CompletableFuture<byte[]> future, int seconds) throws Exception {
        try {
            return future.get(seconds, TimeUnit.SECONDS);
        } finally {
            PENDING.values().remove(future);
        }
    }
}

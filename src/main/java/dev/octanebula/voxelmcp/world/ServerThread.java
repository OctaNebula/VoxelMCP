package dev.octanebula.voxelmcp.world;

import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.server.MinecraftServer;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs work on the Minecraft server thread and waits for it. All reads and writes of world
 * state must go through here; the HTTP worker threads may never touch a level directly.
 */
public final class ServerThread {
    private ServerThread() {}

    @FunctionalInterface
    public interface Task<T> {
        T run() throws ToolException;
    }

    public static <T> T call(MinecraftServer server, int timeoutSeconds, Task<T> task) throws ToolException {
        if (server.isSameThread()) {
            return task.run();
        }
        CompletableFuture<T> future = server.submit(() -> {
            try {
                return task.run();
            } catch (ToolException e) {
                throw new Wrapped(e);
            }
        });
        try {
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Wrapped w) throw w.inner;
            throw new ToolException("world operation failed: " + cause, cause);
        } catch (TimeoutException e) {
            future.cancel(false);
            throw new ToolException("the server thread did not respond within " + timeoutSeconds + " s; the game may be frozen or saving");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ToolException("interrupted while waiting for the server thread");
        }
    }

    private static final class Wrapped extends RuntimeException {
        final ToolException inner;

        Wrapped(ToolException inner) {
            super(inner);
            this.inner = inner;
        }
    }
}

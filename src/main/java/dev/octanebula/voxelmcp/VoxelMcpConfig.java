package dev.octanebula.voxelmcp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persistent settings, stored at {@code config/voxelmcp.json}. */
public final class VoxelMcpConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Interface to bind. Keep this on loopback unless you know what you are doing. */
    public String bind = "127.0.0.1";
    public int port = 8642;
    /** Optional shared secret. When non-empty, clients must send {@code Authorization: Bearer <token>}. */
    public String token = "";
    /** Seconds a tool call may wait for the server thread before giving up. */
    public int serverThreadTimeoutSeconds = 30;
    /** Largest bounding box one operation may cover. Memory for undo is roughly 20 bytes per changed block. */
    public long maxBlocksPerOperation = 10_000_000;
    /** Milliseconds of each server tick a running edit may use. 25 keeps the game at 20 TPS with headroom. */
    public int tickBudgetMs = 25;
    /** Seconds a tool call waits for a large edit before reporting a timeout (the edit itself continues). */
    public int operationTimeoutSeconds = 600;
    /**
     * Let the render tool fetch the matching Minecraft client jar from Mojang (once, into
     * config/voxelmcp/assets/) when block textures are not on the classpath, i.e. on a dedicated server.
     */
    public boolean downloadClientAssets = true;
    /** Wall-clock limit for one run_script call. */
    public int scriptTimeoutSeconds = 60;
    /** Largest box the render tool will snapshot. */
    public long maxRenderBlocks = 4_000_000;
    /** Undo history caps. */
    public int historyMaxOperations = 100;
    public long historyMaxBlocks = 10_000_000;

    public static VoxelMcpConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("voxelmcp.json");
        VoxelMcpConfig cfg = new VoxelMcpConfig();
        try {
            if (Files.exists(path)) {
                VoxelMcpConfig read = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), VoxelMcpConfig.class);
                if (read != null) cfg = read;
            } else {
                Files.createDirectories(path.getParent());
                Files.writeString(path, GSON.toJson(cfg), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            VoxelMcp.LOGGER.warn("Could not read {}, using defaults", path, e);
        }
        return cfg;
    }
}

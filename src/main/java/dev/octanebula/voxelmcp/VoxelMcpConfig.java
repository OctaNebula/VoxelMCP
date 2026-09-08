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

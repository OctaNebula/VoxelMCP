package dev.octanebula.voxelmcp.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.mcp.Session;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Each client's {@link Frame}, persisted in the world save under
 * {@code voxelmcp/origins/<client>.json} so it survives restarts and reconnects.
 */
public final class OriginStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path dir;
    private final Map<String, Frame> frames = new ConcurrentHashMap<>();

    public OriginStore(MinecraftServer server) {
        Path root = server.getWorldPath(LevelResource.ROOT).resolve("voxelmcp");
        this.dir = root.resolve("origins");
        migrateLegacy(root.resolve("origin.json"));
    }

    /** The client's own frame, or the anonymous one if the client has never set an origin. */
    public Frame get(String key) {
        String k = Session.sanitize(key);
        Frame own = frames.computeIfAbsent(k, this::load);
        if (own != null || k.equals(Session.ANONYMOUS)) return own;
        return frames.computeIfAbsent(Session.ANONYMOUS, this::load);
    }

    public void set(String key, Frame frame) {
        String k = Session.sanitize(key);
        frames.put(k, frame);
        try {
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(k + ".json"), GSON.toJson(frame.toJson()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            VoxelMcp.LOGGER.warn("could not persist origin for {}", k, e);
        }
    }

    private Frame load(String key) {
        Path file = dir.resolve(key + ".json");
        if (!Files.exists(file)) return null;
        try {
            Frame f = Frame.fromJson(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject());
            VoxelMcp.LOGGER.info("restored origin for {}: {} facing {} in {}", key, f.origin().toShortString(), f.facing().getName(), f.dimension());
            return f;
        } catch (IOException | RuntimeException e) {
            VoxelMcp.LOGGER.warn("could not read origin {}", file, e);
            return null;
        }
    }

    /** Pre-session builds stored a single origin.json; it becomes the anonymous client's origin. */
    private void migrateLegacy(Path legacy) {
        if (!Files.exists(legacy)) return;
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(Session.ANONYMOUS + ".json");
            if (!Files.exists(target)) Files.move(legacy, target);
            else Files.delete(legacy);
        } catch (IOException e) {
            VoxelMcp.LOGGER.warn("could not migrate {}", legacy, e);
        }
    }
}

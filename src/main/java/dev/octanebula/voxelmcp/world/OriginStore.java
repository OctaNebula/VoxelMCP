package dev.octanebula.voxelmcp.world;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import dev.octanebula.voxelmcp.VoxelMcp;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** The current {@link Frame}, persisted in the world save so it survives restarts. */
public final class OriginStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    private volatile Frame frame;

    public OriginStore(MinecraftServer server) {
        this.file = server.getWorldPath(LevelResource.ROOT).resolve("voxelmcp").resolve("origin.json");
        this.frame = load();
    }

    public Frame get() {
        return frame;
    }

    public void set(Frame frame) {
        this.frame = frame;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(frame.toJson()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            VoxelMcp.LOGGER.warn("could not persist origin to {}", file, e);
        }
    }

    private Frame load() {
        if (!Files.exists(file)) return null;
        try {
            Frame f = Frame.fromJson(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject());
            VoxelMcp.LOGGER.info("restored origin {} facing {} in {}", f.origin().toShortString(), f.facing().getName(), f.dimension());
            return f;
        } catch (IOException | RuntimeException e) {
            VoxelMcp.LOGGER.warn("could not read origin from {}", file, e);
            return null;
        }
    }
}

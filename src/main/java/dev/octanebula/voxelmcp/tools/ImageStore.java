package dev.octanebula.voxelmcp.tools;

import dev.octanebula.voxelmcp.mcp.ToolException;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Saves tool images under {@code config/voxelmcp/images/} so a run can keep its own record. */
final class ImageStore {
    private ImageStore() {}

    static Path save(String name, byte[] png) throws ToolException {
        String n = name.trim();
        if (n.endsWith(".png")) n = n.substring(0, n.length() - 4);
        if (!n.matches("[A-Za-z0-9_./-]{1,120}") || n.contains("..")) {
            throw new ToolException("save name must be letters, digits, '-', '_', '.' or '/' (subfolders allowed), got '" + name + "'");
        }
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("voxelmcp").resolve("images").toAbsolutePath().normalize();
        Path file = dir.resolve(n + ".png").normalize();
        if (!file.startsWith(dir)) throw new ToolException("save name escapes the images folder");
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, png);
        } catch (IOException e) {
            throw new ToolException("could not write " + file + ": " + e.getMessage());
        }
        return file;
    }

    /** Width and height from the PNG header. */
    static int[] pngSize(byte[] png) {
        if (png.length < 24) return new int[]{0, 0};
        int w = ((png[16] & 0xFF) << 24) | ((png[17] & 0xFF) << 16) | ((png[18] & 0xFF) << 8) | (png[19] & 0xFF);
        int h = ((png[20] & 0xFF) << 24) | ((png[21] & 0xFF) << 16) | ((png[22] & 0xFF) << 8) | (png[23] & 0xFF);
        return new int[]{w, h};
    }
}

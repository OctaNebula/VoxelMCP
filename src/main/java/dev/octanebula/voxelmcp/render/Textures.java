package dev.octanebula.voxelmcp.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.octanebula.voxelmcp.VoxelMcp;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Block textures for the renderer, read from Minecraft's own assets rather than bundled:
 * first the classpath (singleplayer and the dev environment carry the client assets), then a
 * client jar cached under {@code config/voxelmcp/assets/}, downloaded from Mojang on first
 * use if allowed. Nothing Mojang-owned ships inside VoxelMCP.
 */
public final class Textures {
    /** ARGB texels of the first animation frame; {@code size} is the frame edge in pixels. */
    public record Texture(int size, int[] argb) {
        public int sample(double u, double v) {
            int x = (int) (u * size), y = (int) (v * size);
            if (x < 0) x = 0; else if (x >= size) x = size - 1;
            if (y < 0) y = 0; else if (y >= size) y = size - 1;
            return argb[y * size + x];
        }
    }

    private static final Map<String, Texture> CACHE = new ConcurrentHashMap<>();
    private static final Texture MISSING = new Texture(1, new int[]{0});
    private static volatile ZipFile clientJar;
    private static volatile boolean clientJarTried;
    private static volatile String unavailableReason;

    private Textures() {}

    /** @return the texture, or null when it cannot be found anywhere */
    public static Texture get(String name) {
        Texture t = CACHE.computeIfAbsent(name, Textures::load);
        return t == MISSING ? null : t;
    }

    /** Why textures are unavailable, or null when they are. */
    public static String unavailableReason() {
        return unavailableReason;
    }

    private static Texture load(String name) {
        String path = "assets/minecraft/textures/" + name + ".png";
        try (InputStream in = Textures.class.getClassLoader().getResourceAsStream(path)) {
            if (in != null) return decode(in);
        } catch (IOException ignored) {
        }
        ZipFile jar = clientJar();
        if (jar != null) {
            ZipEntry e = jar.getEntry(path);
            if (e != null) {
                try (InputStream in = jar.getInputStream(e)) {
                    return decode(in);
                } catch (IOException ignored) {
                }
            }
        }
        return MISSING;
    }

    private static Texture decode(InputStream in) throws IOException {
        BufferedImage img = ImageIO.read(in);
        if (img == null) return MISSING;
        int size = Math.min(img.getWidth(), img.getHeight()); // animated strips: first frame
        int[] px = new int[size * size];
        img.getRGB(0, 0, size, size, px, 0, size);
        return new Texture(size, px);
    }

    private static ZipFile clientJar() {
        if (clientJar != null || clientJarTried) return clientJar;
        synchronized (Textures.class) {
            if (clientJar != null || clientJarTried) return clientJar;
            clientJarTried = true;
            try {
                Path jar = ensureClientJar();
                if (jar != null) clientJar = new ZipFile(jar.toFile());
            } catch (Exception e) {
                unavailableReason = e.getMessage();
                VoxelMcp.LOGGER.warn("client assets unavailable; renders use flat colours: {}", e.toString());
            }
            return clientJar;
        }
    }

    private static Path ensureClientJar() throws Exception {
        String version = SharedConstants.getCurrentVersion().id();
        Path dir = FabricLoader.getInstance().getConfigDir().resolve("voxelmcp").resolve("assets");
        Path jar = dir.resolve("client-" + version + ".jar");
        if (Files.exists(jar)) return jar;
        if (!VoxelMcp.config().downloadClientAssets) {
            throw new IllegalStateException("client assets not on the classpath and downloadClientAssets is false; place the Minecraft "
                    + version + " client jar at " + jar);
        }
        VoxelMcp.LOGGER.info("downloading Minecraft {} client jar from Mojang for block textures (once, into {})", version, dir);
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
        JsonObject manifest = fetchJson(http, "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json");
        String versionUrl = null;
        for (JsonElement e : manifest.getAsJsonArray("versions")) {
            JsonObject v = e.getAsJsonObject();
            if (version.equals(v.get("id").getAsString())) {
                versionUrl = v.get("url").getAsString();
                break;
            }
        }
        if (versionUrl == null) throw new IllegalStateException("version " + version + " not in Mojang's manifest");
        JsonObject client = fetchJson(http, versionUrl).getAsJsonObject("downloads").getAsJsonObject("client");
        String url = client.get("url").getAsString(), sha1 = client.get("sha1").getAsString();
        Files.createDirectories(dir);
        Path tmp = dir.resolve("client-" + version + ".jar.part");
        HttpResponse<Path> res = http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofFile(tmp));
        if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode() + " downloading " + url);
        String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(tmp)));
        if (!actual.equalsIgnoreCase(sha1)) {
            Files.deleteIfExists(tmp);
            throw new IOException("checksum mismatch for " + url);
        }
        Files.move(tmp, jar, StandardCopyOption.REPLACE_EXISTING);
        VoxelMcp.LOGGER.info("client jar ready: {} ({} MB)", jar, Files.size(jar) / 1_000_000);
        return jar;
    }

    private static JsonObject fetchJson(HttpClient http, String url) throws Exception {
        HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode() + " for " + url);
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }

    static JsonArray arr(JsonObject o, String k) {
        return o.getAsJsonArray(k);
    }
}

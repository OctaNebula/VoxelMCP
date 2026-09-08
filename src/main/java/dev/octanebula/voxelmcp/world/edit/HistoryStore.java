package dev.octanebula.voxelmcp.world.edit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.world.BlockParser;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Persists undo histories under {@code <world>/voxelmcp/history/<client>/}: one gzip file per
 * change set (palette of block states, then position and before/after indices per block) and
 * an {@code index.json} naming the undo and redo stacks. Writes happen on a background thread;
 * reads happen when an entry is actually undone.
 */
public final class HistoryStore {
    private static final Gson GSON = new GsonBuilder().create();

    private final MinecraftServer server;
    private final Path root;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "voxelmcp-history-writer");
        t.setDaemon(true);
        return t;
    });
    private final Set<Path> written = ConcurrentHashMap.newKeySet();

    public HistoryStore(MinecraftServer server) {
        this.server = server;
        this.root = server.getWorldPath(LevelResource.ROOT).resolve("voxelmcp").resolve("history");
    }

    Path dir(String key) {
        return root.resolve(key);
    }

    public List<String> knownKeys() {
        List<String> out = new ArrayList<>();
        if (!Files.isDirectory(root)) return out;
        try (Stream<Path> s = Files.list(root)) {
            s.filter(Files::isDirectory).forEach(p -> out.add(p.getFileName().toString()));
        } catch (IOException ignored) {
        }
        return out;
    }

    /** Loads the index for a client: undo (newest first) and redo (next first). Missing files are skipped. */
    record Loaded(List<HistoryEntry> undo, List<HistoryEntry> redo, long nextSeq) {
    }

    Loaded load(String key) {
        Path index = dir(key).resolve("index.json");
        List<HistoryEntry> undo = new ArrayList<>(), redo = new ArrayList<>();
        long nextSeq = 1;
        if (!Files.exists(index)) return new Loaded(undo, redo, nextSeq);
        try {
            JsonObject o = JsonParser.parseString(Files.readString(index, StandardCharsets.UTF_8)).getAsJsonObject();
            nextSeq = o.has("nextSeq") ? o.get("nextSeq").getAsLong() : 1;
            for (String stack : new String[]{"undo", "redo"}) {
                if (!o.has(stack)) continue;
                for (JsonElement e : o.getAsJsonArray(stack)) {
                    JsonObject je = e.getAsJsonObject();
                    Path file = dir(key).resolve(je.get("file").getAsString());
                    if (!Files.exists(file)) continue;
                    HistoryEntry entry = new HistoryEntry(je.get("seq").getAsLong(), je.get("description").getAsString(),
                            je.get("dimension").getAsString(), je.get("size").getAsInt(), file, this, null);
                    written.add(file);
                    (stack.equals("undo") ? undo : redo).add(entry);
                }
            }
        } catch (IOException | RuntimeException e) {
            VoxelMcp.LOGGER.warn("could not read history index {}", index, e);
        }
        return new Loaded(undo, redo, nextSeq);
    }

    /** Queues the change set for writing and returns its entry immediately. */
    HistoryEntry create(String key, long seq, ChangeSet set) {
        Path file = dir(key).resolve(seq + ".chg");
        HistoryEntry entry = new HistoryEntry(seq, set.description(), set.dimension(), set.size(), file, this, set);
        writer.execute(() -> {
            try {
                Files.createDirectories(file.getParent());
                Path tmp = file.resolveSibling(file.getFileName() + ".part");
                write(set, tmp);
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                written.add(file);
            } catch (IOException e) {
                VoxelMcp.LOGGER.warn("could not persist history entry {}", file, e);
            }
        });
        return entry;
    }

    boolean isWritten(HistoryEntry entry) {
        return written.contains(entry.file);
    }

    void saveIndex(String key, List<HistoryEntry> undo, List<HistoryEntry> redo, long nextSeq) {
        JsonObject o = new JsonObject();
        o.addProperty("nextSeq", nextSeq);
        o.add("undo", entries(undo));
        o.add("redo", entries(redo));
        String json = GSON.toJson(o);
        writer.execute(() -> {
            try {
                Path dir = dir(key);
                Files.createDirectories(dir);
                Path tmp = dir.resolve("index.json.part");
                Files.writeString(tmp, json, StandardCharsets.UTF_8);
                Files.move(tmp, dir.resolve("index.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                VoxelMcp.LOGGER.warn("could not write history index for {}", key, e);
            }
        });
    }

    void delete(HistoryEntry entry) {
        writer.execute(() -> {
            try {
                Files.deleteIfExists(entry.file);
                written.remove(entry.file);
            } catch (IOException ignored) {
            }
        });
    }

    private static JsonArray entries(List<HistoryEntry> list) {
        JsonArray arr = new JsonArray();
        for (HistoryEntry e : list) {
            JsonObject o = new JsonObject();
            o.addProperty("seq", e.seq);
            o.addProperty("file", e.file.getFileName().toString());
            o.addProperty("description", e.description);
            o.addProperty("dimension", e.dimension);
            o.addProperty("size", e.size);
            arr.add(o);
        }
        return arr;
    }

    private static void write(ChangeSet set, Path file) throws IOException {
        Map<BlockState, Integer> palette = new HashMap<>();
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < set.size(); i++) {
            for (BlockState s : new BlockState[]{set.before(i), set.after(i)}) {
                if (!palette.containsKey(s)) {
                    palette.put(s, states.size());
                    states.add(s);
                }
            }
        }
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(file), 1 << 16))) {
            out.writeUTF(set.description());
            out.writeUTF(set.dimension());
            out.writeInt(set.size());
            out.writeInt(states.size());
            for (BlockState s : states) out.writeUTF(BlockStateParser.serialize(s));
            for (int i = 0; i < set.size(); i++) {
                out.writeLong(set.position(i));
                out.writeInt(palette.get(set.before(i)));
                out.writeInt(palette.get(set.after(i)));
            }
        }
    }

    ChangeSet read(HistoryEntry entry) {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(entry.file), 1 << 16))) {
            String description = in.readUTF();
            String dimension = in.readUTF();
            int size = in.readInt();
            int paletteSize = in.readInt();
            BlockState[] palette = new BlockState[paletteSize];
            var lookup = BlockParser.lookup(server);
            for (int i = 0; i < paletteSize; i++) {
                String s = in.readUTF();
                try {
                    palette[i] = BlockStateParser.parseForBlock(lookup, s, false).blockState();
                } catch (Exception e) {
                    VoxelMcp.LOGGER.warn("history {}: unknown block state '{}', using air", entry.file, s);
                    palette[i] = Blocks.AIR.defaultBlockState();
                }
            }
            ChangeSet set = new ChangeSet(description, dimension);
            for (int i = 0; i < size; i++) {
                long pos = in.readLong();
                int b = in.readInt(), a = in.readInt();
                set.add(pos, palette[b], palette[a]);
            }
            return set;
        } catch (IOException e) {
            VoxelMcp.LOGGER.warn("could not read history entry {}", entry.file, e);
            return new ChangeSet(entry.description, entry.dimension);
        }
    }
}

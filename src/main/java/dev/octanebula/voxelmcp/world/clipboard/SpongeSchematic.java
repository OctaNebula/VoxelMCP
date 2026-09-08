package dev.octanebula.voxelmcp.world.clipboard;

import dev.octanebula.voxelmcp.VoxelMcp;
import dev.octanebula.voxelmcp.world.BlockParser;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Sponge Schematic format, the {@code .schem} files WorldEdit and most tools exchange.
 * Writes version 3; reads versions 2 and 3. Block entities and entities are not carried yet.
 */
public final class SpongeSchematic {
    private SpongeSchematic() {}

    public record ReadResult(Clipboard clipboard, int unknownStates, int dataVersion) {
    }

    public static void write(Clipboard clip, Path file, String name) throws IOException {
        Map<BlockState, Integer> palette = new HashMap<>();
        CompoundTag paletteTag = new CompoundTag();
        ByteArrayOutputStream data = new ByteArrayOutputStream((int) Math.min(Integer.MAX_VALUE, clip.volume()));
        for (int y = 0; y < clip.sizeY; y++) {
            for (int z = 0; z < clip.sizeZ; z++) {
                for (int x = 0; x < clip.sizeX; x++) {
                    BlockState s = clip.get(x, y, z);
                    Integer id = palette.get(s);
                    if (id == null) {
                        id = palette.size();
                        palette.put(s, id);
                        paletteTag.putInt(BlockStateParser.serialize(s), id);
                    }
                    int v = id;
                    while ((v & ~0x7F) != 0) {
                        data.write((v & 0x7F) | 0x80);
                        v >>>= 7;
                    }
                    data.write(v);
                }
            }
        }
        CompoundTag blocks = new CompoundTag();
        blocks.put("Palette", paletteTag);
        blocks.putByteArray("Data", data.toByteArray());
        CompoundTag schem = new CompoundTag();
        schem.putInt("Version", 3);
        schem.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        schem.putShort("Width", (short) clip.sizeX);
        schem.putShort("Height", (short) clip.sizeY);
        schem.putShort("Length", (short) clip.sizeZ);
        schem.putIntArray("Offset", new int[]{-clip.anchorX, -clip.anchorY, -clip.anchorZ});
        schem.put("Blocks", blocks);
        CompoundTag meta = new CompoundTag();
        meta.putString("Name", name);
        meta.putString("Author", "VoxelMCP " + VoxelMcp.version());
        meta.putLong("Date", System.currentTimeMillis());
        schem.put("Metadata", meta);
        CompoundTag root = new CompoundTag();
        root.put("Schematic", schem);
        NbtIo.writeCompressed(root, file);
    }

    public static ReadResult read(MinecraftServer server, Path file, String source) throws IOException {
        CompoundTag root = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        CompoundTag schem = root.getCompound("Schematic").orElse(root);
        int version = schem.getIntOr("Version", 0);
        if (version < 2 || version > 3) throw new IOException("unsupported schematic version " + version + " (2 and 3 are supported)");
        int width = schem.getShortOr("Width", (short) 0) & 0xFFFF;
        int height = schem.getShortOr("Height", (short) 0) & 0xFFFF;
        int length = schem.getShortOr("Length", (short) 0) & 0xFFFF;
        if (width == 0 || height == 0 || length == 0) throw new IOException("schematic has zero size");
        int[] offset = schem.getIntArray("Offset").orElse(new int[]{0, 0, 0});
        CompoundTag paletteTag;
        byte[] data;
        if (version == 3) {
            CompoundTag blocks = schem.getCompound("Blocks").orElseThrow(() -> new IOException("no Blocks compound"));
            paletteTag = blocks.getCompound("Palette").orElseThrow(() -> new IOException("no Palette"));
            data = blocks.getByteArray("Data").orElseThrow(() -> new IOException("no Data"));
        } else {
            paletteTag = schem.getCompound("Palette").orElseThrow(() -> new IOException("no Palette"));
            data = schem.getByteArray("BlockData").orElseThrow(() -> new IOException("no BlockData"));
        }
        HolderLookup<Block> lookup = BlockParser.lookup(server);
        Map<Integer, BlockState> palette = new HashMap<>();
        int unknown = 0;
        for (String key : paletteTag.keySet()) {
            Tag t = paletteTag.get(key);
            int id = t instanceof IntTag it ? it.intValue() : paletteTag.getIntOr(key, -1);
            BlockState state;
            try {
                state = BlockStateParser.parseForBlock(lookup, key, false).blockState();
            } catch (Exception e) {
                state = Blocks.AIR.defaultBlockState();
                unknown++;
            }
            palette.put(id, state);
        }
        BlockState[] states = new BlockState[width * height * length];
        int pos = 0;
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    int value = 0, shift = 0;
                    while (true) {
                        if (pos >= data.length) throw new IOException("block data ends early");
                        int b = data[pos++] & 0xFF;
                        value |= (b & 0x7F) << shift;
                        if ((b & 0x80) == 0) break;
                        shift += 7;
                    }
                    BlockState s = palette.get(value);
                    states[Clipboard.index(width, height, x, y, z)] = s == null ? Blocks.AIR.defaultBlockState() : s;
                }
            }
        }
        Clipboard clip = new Clipboard(width, height, length, -offset[0], -offset[1], -offset[2], states, source);
        return new ReadResult(clip, unknown, schem.getIntOr("DataVersion", 0));
    }
}

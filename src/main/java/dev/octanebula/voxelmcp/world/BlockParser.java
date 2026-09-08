package dev.octanebula.voxelmcp.world;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Parses block strings in command syntax ({@code oak_stairs[facing=north]}) and, on failure,
 * tells the model what it probably meant.
 */
public final class BlockParser {
    private BlockParser() {}

    public static HolderLookup<Block> lookup(MinecraftServer server) {
        return server.registryAccess().lookupOrThrow(Registries.BLOCK);
    }

    public static BlockState parse(MinecraftServer server, String input) throws ToolException {
        return parseResult(server, input).blockState();
    }

    /** Parses a block string, keeping which properties were spelled out explicitly. */
    public static BlockStateParser.BlockResult parseResult(MinecraftServer server, String input) throws ToolException {
        if (input == null || input.isBlank()) throw new ToolException("block string is empty");
        try {
            return BlockStateParser.parseForBlock(lookup(server), input.trim(), false);
        } catch (CommandSyntaxException e) {
            throw new ToolException(explainFailure(input, e));
        }
    }

    /** Builds the model-facing message for a block string the vanilla parser rejected. */
    public static String explainFailure(String input, CommandSyntaxException e) {
        {
            String base = input.trim();
            int bracket = base.indexOf('[');
            if (bracket >= 0) base = base.substring(0, bracket);
            Identifier id = Identifier.tryParse(base.contains(":") ? base : "minecraft:" + base);
            boolean unknownBlock = id == null || !BuiltInRegistries.BLOCK.containsKey(id);
            StringBuilder msg = new StringBuilder("cannot parse block '").append(input).append("': ").append(e.getMessage());
            if (unknownBlock) {
                List<String> near = closest(base, 3);
                if (!near.isEmpty()) msg.append(". Did you mean: ").append(String.join(", ", near)).append('?');
            } else {
                msg.append(". Valid properties for ").append(base).append(": ").append(describeProperties(id));
            }
            return msg.toString();
        }
    }

    public static String toString(BlockState state) {
        String s = BlockStateParser.serialize(state);
        return s.startsWith("minecraft:") ? s.substring("minecraft:".length()) : s;
    }

    private static String describeProperties(Identifier id) {
        Block block = BuiltInRegistries.BLOCK.getValue(id);
        List<String> parts = new ArrayList<>();
        for (Property<?> p : block.getStateDefinition().getProperties()) {
            parts.add(p.getName() + "=" + valuesOf(p));
        }
        return parts.isEmpty() ? "(none)" : String.join(", ", parts);
    }

    private static <T extends Comparable<T>> String valuesOf(Property<T> p) {
        List<String> values = new ArrayList<>();
        for (T v : p.getPossibleValues()) values.add(p.getName(v));
        return String.join("|", values);
    }

    /**
     * Closest registered block paths, for "did you mean" hints. Ranks by shared underscore
     * tokens first (so {@code oak_wood_planks} finds {@code oak_planks}), then by edit distance.
     */
    public static List<String> closest(String wanted, int limit) {
        String w = wanted.contains(":") ? wanted.substring(wanted.indexOf(':') + 1) : wanted;
        Set<String> wantedTokens = Set.of(w.split("_"));
        record Scored(String path, double overlap, int distance) {}
        List<Scored> scored = new ArrayList<>();
        for (Identifier id : BuiltInRegistries.BLOCK.keySet()) {
            String path = id.getPath();
            Set<String> tokens = Set.of(path.split("_"));
            long shared = tokens.stream().filter(wantedTokens::contains).count();
            double overlap = shared / (double) (tokens.size() + wantedTokens.size() - shared);
            int distance = levenshtein(w, path);
            if (overlap > 0 || distance <= 2) scored.add(new Scored(path, overlap, distance));
        }
        scored.sort(Comparator.comparingDouble(Scored::overlap).reversed()
                .thenComparingInt(Scored::distance)
                .thenComparing(Scored::path));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, scored.size()); i++) out.add(scored.get(i).path());
        return out;
    }

    private static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }
}

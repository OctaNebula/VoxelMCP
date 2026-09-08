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
import java.util.List;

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

    /** Closest registered block paths, for "did you mean" hints. */
    public static List<String> closest(String wanted, int limit) {
        return Suggest.closest(BuiltInRegistries.BLOCK.keySet(), wanted, limit);
    }

}

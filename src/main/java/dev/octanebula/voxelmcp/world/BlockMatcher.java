package dev.octanebula.voxelmcp.world;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Either;
import dev.octanebula.voxelmcp.mcp.ToolException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.HolderSet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Fuzzy block test in command syntax: {@code oak_stairs} matches every oak stair,
 * {@code oak_stairs[facing=north]} only north-facing ones, {@code #minecraft:logs} or the
 * WorldEdit spelling {@code ##logs} any block in the tag.
 */
public final class BlockMatcher implements Predicate<BlockState> {
    private final Predicate<BlockState> test;
    private final String source;

    private BlockMatcher(String source, Predicate<BlockState> test) {
        this.source = source;
        this.test = test;
    }

    public static BlockMatcher parse(MinecraftServer server, String input) throws ToolException {
        String s = input.trim();
        if (s.isEmpty()) throw new ToolException("block matcher is empty");
        if (s.startsWith("##")) s = s.substring(1);            // WorldEdit tag spelling
        Either<BlockStateParser.BlockResult, BlockStateParser.TagResult> parsed;
        try {
            parsed = BlockStateParser.parseForTesting(BlockParser.lookup(server), s, false);
        } catch (CommandSyntaxException e) {
            throw new ToolException(BlockParser.explainFailure(input, e));
        }
        Predicate<BlockState> test = parsed.map(BlockMatcher::forBlock, BlockMatcher::forTag);
        return new BlockMatcher(input.trim(), test);
    }

    private static Predicate<BlockState> forBlock(BlockStateParser.BlockResult r) {
        Block block = r.blockState().getBlock();
        Map<Property<?>, Comparable<?>> props = r.properties();
        if (props.isEmpty()) return state -> state.getBlock() == block;
        return state -> {
            if (state.getBlock() != block) return false;
            for (Map.Entry<Property<?>, Comparable<?>> e : props.entrySet()) {
                if (!valueOf(state, e.getKey()).equals(e.getValue())) return false;
            }
            return true;
        };
    }

    private static Predicate<BlockState> forTag(BlockStateParser.TagResult r) {
        HolderSet<Block> set = r.tag();
        Map<String, String> vague = r.vagueProperties();
        return state -> {
            if (!set.contains(state.getBlock().builtInRegistryHolder())) return false;
            for (Map.Entry<String, String> e : vague.entrySet()) {
                Property<?> p = state.getBlock().getStateDefinition().getProperty(e.getKey());
                if (p == null) return false;
                Optional<?> wanted = p.getValue(e.getValue());
                if (wanted.isEmpty() || !valueOf(state, p).equals(wanted.get())) return false;
            }
            return true;
        };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Comparable<?> valueOf(BlockState state, Property<?> p) {
        return state.getValue((Property) p);
    }

    @Override
    public boolean test(BlockState state) {
        return test.test(state);
    }

    @Override
    public String toString() {
        return source;
    }
}

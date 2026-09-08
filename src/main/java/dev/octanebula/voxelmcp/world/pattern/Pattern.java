package dev.octanebula.voxelmcp.world.pattern;

import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.LocalWorld;
import dev.octanebula.voxelmcp.world.Syntax;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * What to place, evaluated per block in local space. WorldEdit syntax:
 * {@code stone}, {@code oak_stairs[facing=north]}, random mixes {@code 60%stone,40%cobblestone}
 * (weights default to 1), and {@code ^stone_brick_stairs} to swap the block type while keeping
 * every property the new block shares with the old one.
 */
public interface Pattern {
    BlockState apply(LocalWorld world, RandomGenerator random, int x, int y, int z, BlockState current);

    static Pattern parse(MinecraftServer server, String input) throws ToolException {
        if (input == null || input.isBlank()) throw new ToolException("pattern is empty");
        List<String> parts = Syntax.splitTopLevel(input.trim(), ',');
        List<Pattern> patterns = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        boolean weighted = false;
        for (String raw : parts) {
            String part = raw.trim();
            if (part.isEmpty()) throw new ToolException("pattern '" + input + "' has an empty entry; separate blocks with single commas");
            double weight = 1;
            int pct = part.indexOf('%');
            if (pct > 0 && pct < part.indexOf('[') + 1 || (pct > 0 && part.indexOf('[') < 0)) {
                String w = part.substring(0, pct);
                try {
                    weight = Double.parseDouble(w);
                } catch (NumberFormatException e) {
                    throw new ToolException("bad weight '" + w + "' in pattern '" + input + "'; write weights like 60%stone,40%cobblestone");
                }
                if (weight <= 0) throw new ToolException("weight must be positive in pattern '" + input + "'");
                part = part.substring(pct + 1).trim();
                weighted = true;
            }
            patterns.add(single(server, part, input));
            weights.add(weight);
        }
        if (patterns.size() == 1 && !weighted) return patterns.getFirst();
        return new RandomPattern(patterns, weights);
    }

    private static Pattern single(MinecraftServer server, String part, String whole) throws ToolException {
        if (part.startsWith("^")) {
            String rest = part.substring(1).trim();
            if (rest.isEmpty()) throw new ToolException("'^' must be followed by a block in pattern '" + whole + "'");
            BlockStateParser.BlockResult r = BlockParser.parseResult(server, rest);
            return new TypeApplying(r.blockState(), r.properties(), part);
        }
        BlockState state = BlockParser.parse(server, part);
        return new Constant(state, part);
    }

    record Constant(BlockState state, String source) implements Pattern {
        @Override
        public BlockState apply(LocalWorld world, RandomGenerator random, int x, int y, int z, BlockState current) {
            return state;
        }

        @Override
        public String toString() {
            return source;
        }
    }

    /** {@code ^block}: change the block but carry over shared properties, unless spelled out explicitly. */
    record TypeApplying(BlockState base, Map<Property<?>, Comparable<?>> explicit, String source) implements Pattern {
        @Override
        public BlockState apply(LocalWorld world, RandomGenerator random, int x, int y, int z, BlockState current) {
            BlockState out = base;
            for (Property<?> p : current.getProperties()) {
                if (out.hasProperty(p) && !explicit.containsKey(p)) out = copy(current, out, p);
            }
            return out;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static BlockState copy(BlockState from, BlockState to, Property<?> p) {
            return to.setValue((Property) p, (Comparable) from.getValue((Property) p));
        }

        @Override
        public String toString() {
            return source;
        }
    }

    final class RandomPattern implements Pattern {
        private final List<Pattern> patterns;
        private final double[] cumulative;
        private final double total;

        RandomPattern(List<Pattern> patterns, List<Double> weights) {
            this.patterns = patterns;
            this.cumulative = new double[weights.size()];
            double sum = 0;
            for (int i = 0; i < weights.size(); i++) {
                sum += weights.get(i);
                cumulative[i] = sum;
            }
            this.total = sum;
        }

        @Override
        public BlockState apply(LocalWorld world, RandomGenerator random, int x, int y, int z, BlockState current) {
            double r = random.nextDouble() * total;
            for (int i = 0; i < cumulative.length; i++) {
                if (r < cumulative[i]) return patterns.get(i).apply(world, random, x, y, z, current);
            }
            return patterns.getLast().apply(world, random, x, y, z, current);
        }

        @Override
        public String toString() {
            return patterns.toString();
        }
    }
}

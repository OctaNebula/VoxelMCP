package dev.octanebula.voxelmcp.world.pattern;

import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.world.BlockParser;
import dev.octanebula.voxelmcp.world.Syntax;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What to place, evaluated per block in local space. WorldEdit syntax:
 * {@code stone}, {@code oak_stairs[facing=north]}, random mixes {@code 60%stone,40%cobblestone}
 * (weights default to 1), and {@code ^stone_brick_stairs} to swap the block type while keeping
 * every property the new block shares with the old one. Auto orientation keywords
 * ({@code facing=inward|outward}, {@code half=auto}, {@code axis=auto}) are resolved per block
 * from the shape being placed; see {@link Oriented}.
 */
public interface Pattern {
    BlockState apply(PatternContext ctx, int x, int y, int z, BlockState current);

    /** True when the pattern uses {@code facing=inward|outward}, {@code half=auto} or {@code axis=auto}. */
    default boolean needsShape() {
        return false;
    }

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
        Oriented.Spec spec = Oriented.strip(part, whole);
        if (spec != null) return new Oriented(single(server, spec.stripped(), whole), spec);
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
        public BlockState apply(PatternContext ctx, int x, int y, int z, BlockState current) {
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
        public BlockState apply(PatternContext ctx, int x, int y, int z, BlockState current) {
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
        public BlockState apply(PatternContext ctx, int x, int y, int z, BlockState current) {
            double r = ctx.random().nextDouble() * total;
            for (int i = 0; i < cumulative.length; i++) {
                if (r < cumulative[i]) return patterns.get(i).apply(ctx, x, y, z, current);
            }
            return patterns.getLast().apply(ctx, x, y, z, current);
        }

        @Override
        public boolean needsShape() {
            for (Pattern p : patterns) if (p.needsShape()) return true;
            return false;
        }

        @Override
        public String toString() {
            return patterns.toString();
        }
    }

    /**
     * Orients directional blocks from the shape they are part of. {@code facing=inward} and
     * {@code facing=outward} point at or away from the shape centre (nearest cardinal, horizontal);
     * {@code half=auto} gives {@code bottom} at or above the centre height and {@code top} below,
     * the classic stair-dome technique; {@code axis=auto} aligns logs and pillars with a line.
     * Blocks without the property are left alone, so a mixed pattern is safe.
     */
    final class Oriented implements Pattern {
        record Spec(String stripped, String facing, boolean halfAuto, boolean axisAuto) {}

        private final Pattern inner;
        private final Spec spec;

        Oriented(Pattern inner, Spec spec) {
            this.inner = inner;
            this.spec = spec;
        }

        /** Pulls the auto keywords out of {@code block[...]}; null when there are none. */
        static Spec strip(String part, String whole) throws ToolException {
            int open = part.indexOf('[');
            if (open < 0 || !part.endsWith("]")) return null;
            String body = part.substring(open + 1, part.length() - 1);
            List<String> keep = new ArrayList<>();
            String facing = null;
            boolean halfAuto = false, axisAuto = false;
            for (String kv : body.split(",")) {
                String t = kv.trim();
                String lower = t.toLowerCase();
                if (lower.equals("facing=inward") || lower.equals("facing=outward")) facing = lower.substring("facing=".length());
                else if (lower.equals("half=auto")) halfAuto = true;
                else if (lower.equals("axis=auto")) axisAuto = true;
                else if (lower.endsWith("=auto") || lower.endsWith("=inward") || lower.endsWith("=outward")) {
                    throw new ToolException("'" + t + "' in pattern '" + whole + "' is not supported; auto orientation exists for facing=inward, facing=outward, half=auto, axis=auto");
                } else if (!t.isEmpty()) keep.add(t);
            }
            if (facing == null && !halfAuto && !axisAuto) return null;
            String stripped = part.substring(0, open) + (keep.isEmpty() ? "" : "[" + String.join(",", keep) + "]");
            return new Spec(stripped, facing, halfAuto, axisAuto);
        }

        @Override
        public boolean needsShape() {
            return true;
        }

        @Override
        public BlockState apply(PatternContext ctx, int x, int y, int z, BlockState current) {
            BlockState state = inner.apply(ctx, x, y, z, current);
            double[] c = ctx.center();
            if (spec.facing() != null && c != null) {
                double dx = c[0] - x, dz = c[2] - z; // toward the centre
                if (spec.facing().equals("outward")) {
                    dx = -dx;
                    dz = -dz;
                }
                if (dx != 0 || dz != 0) {
                    boolean useX = Math.abs(dx) > Math.abs(dz)
                            // exact diagonals: pinwheel tie-break so the four corners of a ring are rotations of each other
                            || (Math.abs(dx) == Math.abs(dz) && (dx > 0) == (dz > 0));
                    Direction d = useX
                            ? (dx > 0 ? Direction.EAST : Direction.WEST)
                            : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
                    if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
                    else if (state.hasProperty(BlockStateProperties.FACING)) state = state.setValue(BlockStateProperties.FACING, d);
                }
            }
            if (spec.halfAuto() && c != null && state.hasProperty(BlockStateProperties.HALF)) {
                state = state.setValue(BlockStateProperties.HALF, y >= c[1] ? Half.BOTTOM : Half.TOP);
            }
            if (spec.axisAuto() && ctx.lineAxis() != null) {
                if (state.hasProperty(BlockStateProperties.AXIS)) state = state.setValue(BlockStateProperties.AXIS, ctx.lineAxis());
                else if (state.hasProperty(BlockStateProperties.HORIZONTAL_AXIS) && ctx.lineAxis() != Direction.Axis.Y) state = state.setValue(BlockStateProperties.HORIZONTAL_AXIS, ctx.lineAxis());
            }
            return state;
        }

        @Override
        public String toString() {
            return inner + "+auto";
        }
    }
}

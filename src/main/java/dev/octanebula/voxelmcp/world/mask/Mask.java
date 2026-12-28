package dev.octanebula.voxelmcp.world.mask;

import dev.octanebula.voxelmcp.mcp.ToolException;
import dev.octanebula.voxelmcp.world.BlockMatcher;
import dev.octanebula.voxelmcp.world.LocalWorld;
import dev.octanebula.voxelmcp.world.Syntax;
import dev.octanebula.voxelmcp.world.Worlds;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Which existing blocks an operation may touch, evaluated in local space. WorldEdit syntax:
 * block lists {@code stone,dirt} (unlisted properties match anything), tags {@code ##logs},
 * negation {@code !air}, {@code #existing} (not air), {@code #solid}, {@code #surface}
 * (existing with air above), {@code #exposed} (existing touching air), {@code >stone}
 * (the block above stone), {@code <stone} (the block below stone). Space-separated masks
 * must all match.
 */
public interface Mask {
    boolean test(LocalWorld world, int x, int y, int z, BlockState current);

    static Mask parse(MinecraftServer server, String input) throws ToolException {
        if (input == null || input.isBlank()) throw new ToolException("mask is empty");
        String[] tokens = input.trim().split("\\s+");
        List<Mask> all = new ArrayList<>();
        for (String token : tokens) all.add(token(server, token, input));
        return all.size() == 1 ? all.getFirst() : new And(all);
    }

    private static Mask token(MinecraftServer server, String token, String whole) throws ToolException {
        if (token.startsWith("!")) {
            String rest = token.substring(1);
            if (rest.isEmpty()) throw new ToolException("'!' must be followed by a mask in '" + whole + "'");
            Mask inner = token(server, rest, whole);
            return (w, x, y, z, c) -> !inner.test(w, x, y, z, c);
        }
        if (token.startsWith(">") ) {
            Mask inner = token(server, requireRest(token, whole), whole);
            return (w, x, y, z, c) -> inner.test(w, x, y - 1, z, w.get(x, y - 1, z));
        }
        if (token.startsWith("<")) {
            Mask inner = token(server, requireRest(token, whole), whole);
            return (w, x, y, z, c) -> inner.test(w, x, y + 1, z, w.get(x, y + 1, z));
        }
        switch (token.toLowerCase()) {
            case "#existing" -> { return (w, x, y, z, c) -> !c.isAir(); }
            case "#air" -> { return (w, x, y, z, c) -> c.isAir(); }
            case "#solid" -> { return (w, x, y, z, c) -> Worlds.blocksMotion(c); }
            case "#surface" -> { return (w, x, y, z, c) -> !c.isAir() && w.get(x, y + 1, z).isAir(); }
            case "#exposed" -> { return (w, x, y, z, c) -> !c.isAir() && (w.get(x, y + 1, z).isAir() || w.get(x, y - 1, z).isAir()
                    || w.get(x + 1, y, z).isAir() || w.get(x - 1, y, z).isAir() || w.get(x, y, z + 1).isAir() || w.get(x, y, z - 1).isAir()); }
            default -> { }
        }
        if (token.startsWith("#") && !token.startsWith("#minecraft:") && !token.startsWith("##") && !token.contains(":")) {
            // "#foo" without a namespace: could be a WorldEdit keyword we don't support or a tag
            throw new ToolException("unknown mask '" + token + "'. Supported: block lists (stone,dirt), tags (##logs), !mask, #existing, #air, #solid, #surface, #exposed, >mask, <mask");
        }
        List<String> parts = Syntax.splitTopLevel(token, ',');
        List<BlockMatcher> matchers = new ArrayList<>();
        for (String part : parts) {
            if (part.isBlank()) throw new ToolException("mask '" + whole + "' has an empty entry; separate blocks with single commas");
            matchers.add(BlockMatcher.parse(server, part));
        }
        if (matchers.size() == 1) {
            BlockMatcher m = matchers.getFirst();
            return (w, x, y, z, c) -> m.test(c);
        }
        return (w, x, y, z, c) -> {
            for (BlockMatcher m : matchers) if (m.test(c)) return true;
            return false;
        };
    }

    private static String requireRest(String token, String whole) throws ToolException {
        String rest = token.substring(1);
        if (rest.isEmpty()) throw new ToolException("'" + token.charAt(0) + "' must be followed by a mask in '" + whole + "'");
        return rest;
    }

    record And(List<Mask> masks) implements Mask {
        @Override
        public boolean test(LocalWorld world, int x, int y, int z, BlockState current) {
            for (Mask m : masks) if (!m.test(world, x, y, z, current)) return false;
            return true;
        }
    }
}

package dev.octanebula.voxelmcp.world.edit;

import net.minecraft.world.level.block.Block;

/**
 * How blocks are written.
 *
 * <ul>
 * <li>{@code updates=CONNECT} (default): shape updates run, so fences, walls, panes and stair
 *     corners connect to their neighbours. The cost is that a fragile block next to an edit,
 *     such as a floating torch or a mid-air door, can pop off when its neighbour changes.</li>
 * <li>{@code updates=NONE}: no shape updates at all. Nothing pops and any block stays exactly as
 *     placed anywhere, but connections must be spelled out in the block state.</li>
 * <li>{@code physics}: gravity, fluid flow, redstone and neighbour notifications after placing,
 *     like vanilla {@code /fill}. Requires {@code updates=CONNECT}.</li>
 * </ul>
 */
public record EditOptions(Updates updates, boolean physics) {

    public enum Updates {
        CONNECT, NONE;

        public static Updates parse(String s) {
            return switch (s.toLowerCase()) {
                case "connect" -> CONNECT;
                case "none" -> NONE;
                default -> throw new IllegalArgumentException("updates must be 'connect' or 'none', got '" + s + "'");
            };
        }

        public String key() {
            return name().toLowerCase();
        }
    }

    public static final EditOptions DEFAULT = new EditOptions(Updates.CONNECT, false);

    /** Flags for {@code Level.setBlock}. */
    public int placeFlags() {
        int flags = Block.UPDATE_CLIENTS;
        if (!physics) flags |= Block.UPDATE_SKIP_ON_PLACE;
        if (updates == Updates.NONE) flags |= Block.UPDATE_KNOWN_SHAPE;
        return flags;
    }
}

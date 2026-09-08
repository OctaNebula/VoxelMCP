package dev.octanebula.voxelmcp.mcp;

/**
 * Sent to the client in the {@code initialize} response. This is the one place we get to
 * brief the model before it reads a single tool description, so keep it short and useful.
 */
public final class Instructions {
    private Instructions() {}

    public static final String TEXT = """
            VoxelMCP gives you direct, server-side access to a running Minecraft world.
            You are not a player: there is no reach limit, no inventory, no line of sight.
            Blocks are named as in commands, e.g. "stone", "oak_stairs[facing=north,half=top]";
            the "minecraft:" namespace is implied. Y is up. North is -Z, East is +X.
            Coordinates are integers naming the block cell at that position.
            """;
}

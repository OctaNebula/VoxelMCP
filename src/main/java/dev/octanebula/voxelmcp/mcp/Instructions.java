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

            Workflow: call server_info, then set_origin (it anchors to the online player and the way
            they are looking), then build. Every building tool takes LOCAL coordinates relative to
            that origin: y up, y=0 is the ground block, north = -z, east = +x. The player stands at
            (0, 1, 0) looking toward +z, so build at positive z and make fronts face north.
            Block-state directions are local too and are rotated into the world for you.

            Blocks are named as in commands, e.g. "stone", "oak_stairs[facing=north,half=top]";
            the "minecraft:" namespace is implied. Coordinates are integers naming block cells.
            Property semantics follow vanilla: for stairs, facing is the direction the step rises
            toward, so a viewer standing on that side sees the flat tall back; to show someone the
            step, face the stairs away from them. Doors and most furniture face their front toward
            the direction named.
            """;
}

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
            they are looking), then build, then render to look at what you built and fix it
            (screenshot gives a real in-game view through the player's client when it has the mod). Render
            draws only the box you give it: enlarge the box to zoom out, raise zoom with a focus
            point to inspect a detail, and try another view or the top when something is unclear. Every building tool takes LOCAL coordinates relative to
            that origin: y up, y=0 is the ground block, north = -z, east = +x. The player stands at
            (0, 1, 0) looking toward +z, so build at positive z and make fronts face north.
            Block-state directions are local too and are rotated into the world for you.

            Blocks are named as in commands, e.g. "stone", "oak_stairs[facing=north,half=top]";
            the "minecraft:" namespace is implied. Coordinates are integers naming block cells.
            Regions are inclusive boxes given as "from" plus either "to" (opposite corner) or
            "size" ([width, height, depth]); prefer "size" to avoid off-by-one errors.

            Patterns (what to place) use WorldEdit syntax: "stone"; "oak_stairs[facing=north]";
            a random mix "60%stone,40%cobblestone" (weights default to 1, so "stone,andesite" is
            50/50); "^stone_brick_stairs" swaps the block type but keeps shared properties such as
            facing. Masks (which existing blocks may be touched) too: "stone,dirt" (unlisted
            properties match anything); "##logs" (block tag); "!air"; "#existing" (not air);
            "#solid"; "#surface" (existing with air above); "#exposed" (existing touching air);
            ">stone" (the block above stone); "<stone" (the block below stone). Space-separated
            masks must all match, e.g. "#exposed stone".

            Shapes: fill (boxes; modes solid/walls/faces), sphere, cylinder, pyramid, line, and
            generate, which places a pattern wherever a WorldEdit-style expression is true. All take
            a pattern, an optional mask and 'hollow'. For anything procedural, organic or detailed at
            scale (a dragon, a tree, a facade with many features) write a run_script: JavaScript with
            set/fill/sphere/cylinder/line and noise, applied as one undo step. set_blocks places an
            explicit list. copy/paste (with rotate and flip), stack and move reuse what exists;
            schematic saves and loads the clipboard as .schem files. set_properties changes block
            states in place (open a door, turn stairs, waterlog); set_sign, set_container and
            block_entity handle what lives behind a block. Prefer bulk tools over set_block. Physics is off by default: nothing falls or flows.
            Block updates default to 'connect': fences, walls and stair corners connect, but a
            fragile block next to an edit (floating torch, mid-air door) can pop; switch
            edit_settings to updates 'none' for builds that rely on impossible placements.
            Every edit is one undo step (undo, redo, history). Your origin and history belong to
            your client and persist with the world; other clients have their own. Shape tools place block states
            literally unless you ask for auto orientation: "stone_brick_stairs[facing=inward,half=auto]"
            in a sphere makes a real stair dome (each stair faces the centre, top half below the
            equator); facing=inward on a fill in walls mode makes an eave; "oak_log[axis=auto]" on a
            line follows the line. facing=outward is the opposite. Small radii look stepped; use
            radius 6 or more for a smooth dome. At exact 45° cells a stair can only face one axis;
            for a truly round rim place shape=outer_left/outer_right there with updates 'none'.
            Property semantics follow vanilla: for stairs, facing is the direction the step rises
            toward, so a viewer standing on that side sees the flat tall back; to show someone the
            step, face the stairs away from them. Doors and most furniture face their front toward
            the direction named.
            """;
}

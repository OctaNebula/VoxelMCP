# VoxelMCP

A [Model Context Protocol](https://modelcontextprotocol.io) server that runs *inside* Minecraft
as a Fabric mod, built for one question: **how good are AI agents at Minecraft builds?**

Existing Minecraft MCP servers puppeteer a fake player through Mineflayer, so every block
placement obeys reach, inventory, and line-of-sight rules and the model spends its tokens on
navigation instead of design. VoxelMCP has direct, server-side world access: any coordinate,
any block, thousands of blocks per call, undo, and WorldEdit-style patterns, masks, and
transforms, all designed so the model describes intent and the mod computes voxels.

## Status

MVP complete: 30 tools covering origin and local coordinates, bulk fills with WorldEdit
pattern and mask syntax, shapes and expression-driven generation, batch and scripted
placement, undo, clipboard and schematics, block states and block entities, and two ways to
see the result. Everything below the roadmap is verified by the assertion suites in `scripts/`.

## Requirements

- Minecraft 26.2 (Java Edition), Fabric Loader 0.19.5+
- Java 25
- Optional, for the `screenshot` tool: the same jar installed on the game client

No other mods. Fabric API is not used; the mod's only bundled library is Rhino for scripting.

## Running

Drop the jar from `build/libs/` into your `mods/` folder on a dedicated server or a Fabric
client (the integrated singleplayer server works too). Nothing else is required. When a world is up, the MCP endpoint
listens at `http://127.0.0.1:8642/mcp` (Streamable HTTP, JSON responses).

Point Claude Code at it from the project directory (already configured via `.mcp.json`), or:

```
claude mcp add --transport http voxelmcp http://127.0.0.1:8642/mcp
```

Settings live in `config/voxelmcp.json` (`bind`, `port`, optional bearer `token`, limits).

Each MCP client gets its own origin and undo history, keyed by the client name it sends on
`initialize` (Claude Code, a test script, another agent), stored in the world save under
`<world>/voxelmcp/` so both survive restarts. Callers that never initialise share the
`anonymous` entry.

## Development

```
./gradlew build            # jar in build/libs/
./gradlew runServer        # dev server in run/ (game 25565, MCP 8642); EULA, flat creative world, config generated
./gradlew runTestServer    # second server in run-test/ (game 25566, MCP 8643) for automated tests
scripts/smoke.sh http://127.0.0.1:8643   # every assertion suite against the test server
```

Keep tests on the test server: histories are per client, but the world itself is shared, and a
regression run on the world you build in is not a good time.

To have every build drop the jar into your client (needed for `screenshot`), put the instance's
mods folder in `~/.gradle/gradle.properties`:

```
voxelmcp.clientModsDir=/path/to/instance/minecraft/mods
```

`./gradlew installClient` does it on demand; `build` runs it automatically when set.

## Roadmap (MVP)

1. ~~Mod on 26.2, MCP over Streamable HTTP, Claude Code connected~~
2. ~~Origin with facing; all tools take local coordinates~~
3. ~~Fill and replace with WorldEdit pattern and mask syntax~~
4. ~~Sphere, cylinder, pyramid, line, and `generate` with expressions~~
5. ~~Copy, paste, rotate, flip, stack~~
6. ~~Undo and redo~~
7. Region read-back and palette validation
8. ~~Block-state editing (change properties in place) and block entities: chests, signs,
   banners, and the rest, with clean tool surfaces~~

Reordered after the first live tests (renderer and scale before paste):

- ~~Render tool: server-side voxel raycaster returning a PNG so the model can see its build~~
- ~~Batch placement and an in-mod script tool for procedural builds at scale~~
- ~~History tied to the MCP session and persisted with the world; a separate test-server run
  config so automated tests never touch a play world~~
- ~~Copy, paste, rotate, flip, stack (roadmap step 5) and schematic import/export~~

Later: an optional Mineflayer bridge for player-perspective tasks; a versioned benchmark set
to compare models over time.

## Seeing the build

`render` is a server-side software raycaster: any box, any side, real textures and block
shapes, in well under a second, no client needed. `screenshot` is the real thing, rendered by a
player's game client. The tool borrows that player's view for about a second: their screen
shows the camera position, the frame is captured without HUD or hand, and their view returns.
The player entity itself never moves. It needs the jar installed on the client; singleplayer
has it by default, a vanilla client joining a dedicated server does not, and the tool says so.
The camera must be within the player's view distance, since the client only has chunks loaded
near them.

The client mod talks to the server over the MCP HTTP endpoint (it long-polls for capture
requests and posts the PNG back), not over Minecraft packets. It looks for
`http://127.0.0.1:8642` by default; set `endpoint` and `token` in `config/voxelmcp-client.json`
on the client for a remote server, and bind the server endpoint accordingly.

## Block states and block entities

`set_properties` changes properties in place on one block or across a box (with an optional
mask), so a model can open doors, turn stairs, light furnaces or waterlog without restating the
block. `block_entity` reads or merges the SNBT data behind a block (the `/data` format);
`set_sign` and `set_container` cover the two common cases without any NBT; `set_block` takes an
optional `data` compound to place and fill in one call. Undo restores blocks but not their
contents.

## Clipboard and schematics

`copy` (optionally `cut`) reads a box into a per-client clipboard with an anchor; `paste` places
it with quarter-turn rotation and x/z/y flips, skipping air unless asked and honouring a mask;
`stack` repeats a box along a direction; `move` shifts a box. `schematic` saves the clipboard
as a Sponge `.schem` (version 3) and loads versions 2 and 3, the format WorldEdit and most
tools exchange, from `config/voxelmcp/schematics/`. Block entities (chest contents, sign text)
are not carried yet; that is roadmap step 8.

## Scripting

`run_script` executes JavaScript inside the server against a block buffer and applies the
result as one undo step. It exposes `set`, `get`, `fill`, `sphere`, `cylinder`, `pyramid`,
`line`, the noise functions, and `log`, all in local coordinates with the same pattern syntax
as the tools. The engine is Mozilla Rhino (bundled): ES6 `let`/`const`, arrow functions,
template strings and destructuring work; classes do not. No Java access, no network.

## License

GPL-3.0-or-later. Parts adapted from [WorldEdit](https://github.com/EngineHub/WorldEdit); see
`THIRD_PARTY.md`. Bundles [Rhino](https://github.com/mozilla/rhino) (MPL-2.0).

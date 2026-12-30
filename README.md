<p align="center"><img src="docs/img/header.png" alt="VoxelMCP" width="720"></p>

<p align="center">
  A <a href="https://modelcontextprotocol.io">Model Context Protocol</a> server that runs inside Minecraft as a Fabric mod.
</p>

<p align="center">
  <a href="https://github.com/OctaNebula/VoxelMCP/actions/workflows/ci.yml"><img src="https://github.com/OctaNebula/VoxelMCP/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <img src="https://img.shields.io/badge/Minecraft-26.4.1-brightgreen" alt="Minecraft 26.4.1">
  <img src="https://img.shields.io/badge/Fabric%20Loader-0.20.1%2B-blue" alt="Fabric Loader">
  <img src="https://img.shields.io/badge/license-GPL--3.0-lightgrey" alt="GPL-3.0">
</p>

VoxelMCP lets an AI agent build in a Minecraft world through MCP tools that work directly on
the server: fills, shapes, WorldEdit-style patterns and masks, a scripting tool, clipboard and
schematics, undo, and a renderer that returns a picture of the result. It exists to find out how
well current models can build when they are not puppeteering a fake player one block at a time.

## Features

- A local coordinate frame: set an origin on a player and every tool takes small coordinates
  relative to it, with "north" always meaning toward the player.
- WorldEdit syntax for patterns (`60%stone,40%andesite`), masks (`#exposed stone`) and
  `//generate`-style expressions with noise functions.
- Bulk tools: fill, replace, sphere, cylinder, pyramid, line, generate, batch placement, and a
  JavaScript scripting tool that places hundreds of thousands of blocks in one call.
- Stairs, logs and other directional blocks can be oriented automatically from the shape they
  belong to.
- Clipboard with copy, paste, stack and move, plus Sponge schematic import and export.
- Block states, block entities, signs and container contents.
- Every edit is one undo step. History and origin are kept per MCP client and saved with the
  world.
- A server-side textured renderer that returns an image from any heading in well under a
  second, and an in-game screenshot tool for clients that have the mod installed.
- No dependencies beyond Fabric Loader. No Mojang assets are bundled.

## Installation

Requires Minecraft 26.4.1 with Fabric Loader 0.20.1 or newer, on a dedicated server or a client.
Put `voxelmcp-<version>.jar` in `mods/`. Fabric API is not needed.

Once a world is loaded the server listens at `http://127.0.0.1:8642/mcp` (MCP Streamable
HTTP). Settings live in `config/voxelmcp.json`: bind address, port, an optional bearer token
and size limits.

For the `screenshot` tool, install the same jar on the game client as well. It looks for the
endpoint at `http://127.0.0.1:8642`; change that in `config/voxelmcp-client.json`.

## Usage

Connect any MCP client that speaks Streamable HTTP. With Claude Code:

```
claude mcp add --transport http voxelmcp http://127.0.0.1:8642/mcp
```

Join the world and ask for a build. The model calls `set_origin` on you and starts placing
blocks in front of you.

## Tools

| Area | Tools |
|---|---|
| Orientation | `server_info`, `set_origin`, `get_origin` |
| Blocks | `get_block`, `set_block`, `set_blocks`, `fill`, `replace` |
| Shapes | `sphere`, `cylinder`, `pyramid`, `line`, `generate` |
| Scripting | `run_script` (JavaScript with the same API and pattern syntax) |
| Clipboard | `copy`, `paste`, `stack`, `move`, `schematic` (Sponge `.schem`) |
| Properties and data | `set_properties`, `block_entity`, `set_sign`, `set_container` |
| Seeing | `render`, `screenshot` |
| Safety | `undo`, `redo`, `history`, `edit_settings` |
| Escape hatch | `run_command` |

Every editing tool accepts a pattern, an optional mask and block-update options.

## Demo

<p align="center"><img src="docs/img/isd_v2_bow.png" alt="Imperial-class Star Destroyer, rendered by the mod" width="100%"></p>

An Imperial-class Star Destroyer, about 300 blocks long and half a million blocks, built by
Claude Fable 5.1 in a Claude Code session using only these tools. The first pass came from one
prompt with no reference images. A second pass, with a person comparing renders against
references and asking for corrections, reshaped the bridge, the terraces and the stern. The
renders are the mod's own `render` output; the last picture is the `screenshot` tool.

| Stern quarter | In-game |
|---|---|
| ![](docs/img/isd_v2_stern_quarter.png) | ![](docs/img/isd_v2_shot.jpg) |

Both passes together came to 495k output tokens over 95 API requests, about $77 at the time,
and the model never edited a file: every script arrived as a tool argument. The first pass is
kept unchanged in [`docs/builds/isd_v1`](docs/builds/isd_v1) so other models can be run against
the same prompt; the corrected build is in [`docs/builds/isd_v2`](docs/builds/isd_v2). The logo
at the top was made the same way, see [`docs/img`](docs/img/README.md).

## How it works

- The origin is a position plus a facing snapped to 90°. Block states are rotated with the
  frame, so `facing=north` always ends up facing the player.
- Edits run on the server thread in time-boxed slices queued through the server's task queue,
  so a fill of a few million blocks takes seconds without freezing the game. Physics is off by
  default; fences, walls and stair corners still connect unless block updates are turned off.
- The renderer snapshots a box on the server thread and raycasts it off-thread with block shapes
  and textures read from the game's own assets.
- Scripts run in Mozilla Rhino, bundled in the jar, with `set`, `fill`, `sphere`, `cylinder`,
  `line`, noise functions and the same pattern strings as the tools.

## Building

```
./gradlew build            # jar in build/libs/
./gradlew runServer        # dev server in run/ (game 25565, MCP 8642)
./gradlew runTestServer    # second server in run-test/ (game 25566, MCP 8643)
scripts/smoke.sh http://127.0.0.1:8643   # the assertion suites against the test server
```

The suites in `scripts/` cover fills, shapes, generate, undo, orientation, rendering, scripting,
sessions, clipboard, block entities and the screenshot channel. CI runs all of them. To have
every build copy the jar into a client instance, set
`voxelmcp.clientModsDir=/path/to/instance/minecraft/mods` in `~/.gradle/gradle.properties`.

## Contributing

Pull requests are welcome. Run `scripts/smoke.sh` against a test server before submitting; CI runs the same
suites. AI-assisted contributions are always welcome as long as they're reviewed properly and co-autorship is clearly displayed.
All contributions are licensed under the GPL like the rest of the project.

## Roadmap

A versioned benchmark set with a runner that records schematic, renders and token counts per
run; terrain tools (smooth, overlay, deform); a screenshot that does not move the player's view;
an optional Mineflayer bridge for player-perspective tasks.

## License

GPL-3.0-or-later. The sphere, cylinder, pyramid and line algorithms are adapted from
[WorldEdit](https://github.com/EngineHub/WorldEdit) (GPL-3.0), and the pattern, mask and
expression syntax follows WorldEdit's. [Rhino](https://github.com/mozilla/rhino) (MPL-2.0) is
bundled. See `THIRD_PARTY.md`.

<p align="center"><img src="docs/img/header.png" alt="VoxelMCP" width="720"></p>

<p align="center">
  A <a href="https://modelcontextprotocol.io">Model Context Protocol</a> server that runs <em>inside</em> Minecraft as a Fabric mod,
  built to find out how good AI agents are at Minecraft builds.
</p>

<p align="center">
  <a href="https://github.com/OctaNebula/VoxelMCP/actions/workflows/ci.yml"><img src="https://github.com/OctaNebula/VoxelMCP/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <img src="https://img.shields.io/badge/Minecraft-26.2-brightgreen" alt="Minecraft 26.2">
  <img src="https://img.shields.io/badge/Fabric%20Loader-0.19.5%2B-blue" alt="Fabric Loader">
  <img src="https://img.shields.io/badge/license-GPL--3.0-lightgrey" alt="GPL-3.0">
</p>

---

Existing Minecraft MCP servers puppeteer a fake player through Mineflayer: every block obeys
reach, inventory and line-of-sight rules, and the model spends its tokens walking instead of
designing. VoxelMCP has direct, server-side world access and a tool surface designed so the
model describes intent and the mod computes voxels.

- **Local coordinates with a facing.** Set an origin on the player and every tool works in a
  small, rotation-aware frame. "Front faces north" means toward the player, always.
- **WorldEdit vocabulary.** Patterns like `60%stone,40%andesite`, masks like `#exposed stone`,
  `//generate`-style expressions with noise: syntax the models already know.
- **Bulk everything.** Fills, shapes, batch placement, and a JavaScript scripting tool that
  places a hundred thousand blocks in one call, all undoable.
- **Eyes.** A server-side textured renderer returns an image in well under a second; a real
  in-game screenshot is one tool call away when a client has the mod.
- **No dependencies** beyond Fabric Loader. Nothing Mojang-owned is bundled.

## What models build with it

<p align="center"><img src="docs/img/isd_v2_bow.png" alt="Imperial-class Star Destroyer, rendered by the mod" width="100%"></p>

An Imperial-class Star Destroyer, about 300 blocks long and half a million blocks, built by
Claude Fable 5.1 in a Claude Code session with nothing but these tools. The first pass came from
one prompt and no reference images: hull and superstructure as mirror-symmetric scripts, then
four render-look-fix passes. In a second pass a person compared renders against reference
images and asked for corrections, which reshaped the bridge, the terraces and the stern.

| Stern quarter | Side |
|---|---|
| ![](docs/img/isd_v2_stern_quarter.png) | ![](docs/img/isd_v2_side.png) |
| **Stern** | **In-game screenshot** |
| ![](docs/img/isd_v2_stern.png) | ![](docs/img/isd_v2_shot.jpg) |

Before and after the feedback pass, same angles:

| First pass, one prompt | After feedback |
|---|---|
| ![](docs/img/isd_stern.png) | ![](docs/img/isd_v2_stern.png) |
| ![](docs/img/isd_side.png) | ![](docs/img/isd_v2_side.png) |

Both passes together, as reported by Claude Code's usage screen:

| Output tokens | API requests | API time | Cost | Files edited on disk |
|---|---|---|---|---|
| 495k | 95 | 2 h 25 min | about $77 | none |

The model never wrote a file: every script arrived as a tool argument and the mod executed it.
The first pass is archived as-is in [`docs/builds/isd_v1`](docs/builds/isd_v1) (schematic and
the scripts the model wrote) so later models can be compared against the same prompt; the
corrected build is in [`docs/builds/isd_v2`](docs/builds/isd_v2).

The header above is the same idea at small scale: the cube and the letters are blocks placed by
the tools, and the image is one `render` call over them, no drawing tool involved. The script
that rebuilds it against any running VoxelMCP server is [`docs/img/logo.py`](docs/img/logo.py).

## Quick start

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft 26.2 on a dedicated server
   or a client, and drop `voxelmcp-<version>.jar` into `mods/`. Nothing else is required.
2. Start a world. The endpoint listens at `http://127.0.0.1:8642/mcp` (Streamable HTTP).
3. Connect your agent. For Claude Code:
   ```
   claude mcp add --transport http voxelmcp http://127.0.0.1:8642/mcp
   ```
   Any MCP client that speaks Streamable HTTP works.
4. Join the world, then ask for a build. The model calls `set_origin` on you and starts placing.

Settings live in `config/voxelmcp.json`: bind address, port, optional bearer token, and limits.
For the `screenshot` tool, install the same jar on the game client; it finds the endpoint at
`http://127.0.0.1:8642` by default (`config/voxelmcp-client.json` to change).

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

Every editing tool takes a pattern, an optional mask, and block-update options; every edit is
one undo step. Stairs, logs and other directional blocks can be auto-oriented from the shape
they are part of (`facing=inward`, `half=auto`, `axis=auto`), which is how a hollow sphere of
stairs becomes a real dome.

## How it works

- **Frame.** The origin is a position plus a facing snapped to 90°. Block states rotate with the
  frame, so a model that says `facing=north` always gets a block facing the player.
- **Editor.** Edits run on the server thread in time-boxed slices chained through the server's
  task queue, so a 2M-block fill takes a few seconds without freezing the game. Physics is off
  by default; fences, walls and stair corners still connect unless block updates are turned off.
- **History and origin** are per MCP client and persist with the world.
- **Render** snapshots a box on the server thread and raycasts it off-thread with real block
  shapes and textures read from the game's own assets (never bundled), from any heading and
  pitch, with zoom, focus, background and supersampling options. **Screenshot** borrows a
  player's view for about a second through a small client mod that talks HTTP to the endpoint.
- **Scripting** uses Mozilla Rhino, bundled inside the jar: `set`, `fill`, `sphere`, `cylinder`,
  `line`, noise functions, and the same pattern strings as the tools.

## Development

```
./gradlew build            # jar in build/libs/; installs into a client if voxelmcp.clientModsDir is set
./gradlew runServer        # dev server in run/ (game 25565, MCP 8642)
./gradlew runTestServer    # second server in run-test/ (game 25566, MCP 8643) for the suites
scripts/smoke.sh http://127.0.0.1:8643   # every assertion suite against the test server
```

The suites in `scripts/` cover fills, shapes, generate, undo, orientation, render, scripting,
sessions, clipboard, block entities, and the screenshot channel (with a fake client). CI runs
all of them headlessly.

To have every build drop the jar into your client, put the instance's mods folder in
`~/.gradle/gradle.properties`: `voxelmcp.clientModsDir=/path/to/instance/minecraft/mods`.

## Roadmap

Done: the MVP above. Next: a versioned benchmark set with a runner that captures schematic,
render, screenshot and token counts per run, so models can be compared over time; terrain
tools (smooth, overlay, deform); a view-preserving offscreen screenshot; an optional Mineflayer
bridge for player-perspective tasks.

## License

GPL-3.0-or-later. The sphere, cylinder, pyramid and line algorithms are adapted from
[WorldEdit](https://github.com/EngineHub/WorldEdit) (GPL-3.0); pattern, mask and expression
syntax follow WorldEdit's for familiarity. Bundles [Rhino](https://github.com/mozilla/rhino)
(MPL-2.0). See `THIRD_PARTY.md`.

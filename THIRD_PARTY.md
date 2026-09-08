# Third-party code

VoxelMCP is licensed under the GNU GPL v3 (see `LICENSE`). Parts of it are adapted from
other GPL-compatible projects. Every vendored file keeps its original copyright header, and
this manifest records where each one came from so upstream fixes can be diffed and pulled in.

All vendored code lives under `dev.octanebula.voxelmcp.vendor.*` and is repackaged so that
VoxelMCP can coexist with the upstream mod in the same Fabric classloader.

## WorldEdit

- Upstream: https://github.com/EngineHub/WorldEdit
- License: GPL-3.0 (`LICENSE.txt` in the upstream repository)
- Vendored at tag: `7.4.5`, commit `b8dc4c1d9120065cad9abfb3add5b05f131a331f`

| VoxelMCP path | Upstream path | Notes |
|---|---|---|
| `world/shape/Shapes.java` | `worldedit-core/.../EditSession.java` (`makeSphere`, `makeCylinder`, `makePyramid`, `drawLine`, `getBallooned`, `getHollowed`) | Algorithms restated as membership tests over a bounding box; same +0.5 radius rule, same hollow-shell rule, same line rasterisation. |
| `world/shape/Shapes.java` (`generate`) | `worldedit-core/.../regions/shape/ArbitraryShape.java`, `internal/util/TransformUtil.java` | Hollow rule (six neighbours, evaluated past the box edge) and the unit / center / raw coordinate modes of `//generate`. |
| `world/expr/Expression.java` | `worldedit-core/src/main/antlr/.../Expression.g4`, `internal/expression/Functions.java` | **Syntax and function set only.** Independent tree-walking evaluator; no ANTLR, no jlibnoise. Loops and `if` statements are not implemented. Noise functions keep WorldEdit's signatures but use Minecraft's `ImprovedNoise`. |
| `world/pattern/Pattern.java`, `world/mask/Mask.java` | `worldedit-core/.../extension/factory/parser/**` | **Syntax only.** WorldEdit's parsers are bound to its Extent and BaseBlock types; reimplemented against vanilla block states. |

## Minecraft assets (Mojang)

Not vendored. The render tool needs block textures, which are Mojang's and may not be
redistributed. At build time `bakeBlockColors` reads the Minecraft jar on the compile classpath
and writes only derived metadata into the mod (`assets/voxelmcp/block_faces.json`: which texture
each block face uses, tint flags, and average colours). At run time textures are read from the
game's own assets: the classpath in singleplayer and in development, or a client jar that the
server downloads from Mojang once into `config/voxelmcp/assets/` (disable with
`downloadClientAssets` in `config/voxelmcp.json`). Without textures the renderer falls back to
the averaged colours.

## Rhino (Mozilla)

- Upstream: https://github.com/mozilla/rhino, version 1.8.0
- License: Mozilla Public License 2.0
- Bundled unmodified as a nested jar (`META-INF/jars/rhino-1.8.0.jar`) for the `run_script` tool.

## Sponge Schematic format

- Specification: https://github.com/SpongePowered/Schematic-Specification (MIT)
- Implemented independently in `world/clipboard/SpongeSchematic.java` against Minecraft's NBT
  classes; no code was taken from any reader or writer. Writes version 3, reads 2 and 3.

# Images

Every render here is the mod's own `render` tool output, saved with its `save` option;
`isd_v2_shot.jpg` is the `screenshot` tool (an in-game frame, view borrowed from a player's
client). Nothing was retouched beyond trimming and scaling.

| File | What |
|---|---|
| `isd_stern.png`, `isd_side.png` | first pass of the Star Destroyer, `docs/builds/isd_v1`, one prompt |
| `isd_v2_*.png` | the corrected build, `docs/builds/isd_v2`, background `#06080d` |
| `isd_v2_shot.jpg` | in-game screenshot of the same build |
| `logo.png`, `header.png` | the logo and README header, recipe below |

## Logo

One scene, built with `fill` and `set_blocks` at world (0, 120, 200): a ten-block cube banded
purple, blue, light blue and white, its top north-east corner cut along a diagonal plane and the
missing blocks on their way in as orange concrete, shrinking with distance; to its right, in the
plane of the cube's north face, the wordmark as free-standing block letters one block deep, light
blue for "Voxel" and orange for "MCP", laid out so they read left to right from the camera's side.

The header is a single `render` call on that scene from heading 26.6° (the 2:1 pixel-art
isometric, which keeps the letters' side faces thin and the line of text rising gently), pitched
30° down, transparent background, supersampled twice. The mark alone is the same call over the
cube's box at 512 and 128 px. The files are the PNGs the tool returned, byte for byte; the script
only chooses `zoom` and `focus` so the blocks fill the frame.

`logo.py` does all of it against a running server:

```
python3 docs/img/logo.py http://127.0.0.1:8642 docs/img
```

| File | What |
|---|---|
| `header.png` | mark and wordmark, the README header |
| `logo.png` | the mark, 512 px |
| `icon.png` | the mark at 128 px, copied to `src/main/resources/assets/voxelmcp/icon.png` |

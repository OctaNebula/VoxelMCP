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

One scene, built with `fill` and `set_blocks` at world (0, 120, 200) and rendered from the
isometric north-east view, 30° down. The mark is a ten-block cube banded purple, blue, light blue
and white, its top north-east corner cut along a diagonal plane and the missing blocks on their
way in as orange concrete, shrinking with distance.

The wordmark is built to be read at that 45° heading: each pixel of a 5x9 font is one cube placed
along the diagonal the camera looks down, so the camera sees every pixel corner-on, north and east
face side by side, and a row of pixels is horizontal on screen with no face straying into a
neighbouring gap. A corner-on cube is wider than it is tall in the image, which is why the font
is drawn tall. "Voxel" is light blue, "MCP" orange, and the letters stand on the same ground as
the cube, three steps past its right-hand corner.

The header is a single `render` call over the scene, transparent background, supersampled
twice. The mark alone is the same call over the cube's box at 512 and 128 px. The files are the
PNGs the tool returned, byte for byte; the script only chooses `zoom` and `focus` so the blocks
fill the frame.

`logo.py` does all of it against a running server:

```
python3 docs/img/logo.py http://127.0.0.1:8642 docs/img
```

| File | What |
|---|---|
| `header.png` | mark and wordmark, the README header |
| `logo.png` | the mark, 512 px |
| `icon.png` | the mark at 128 px, copied to `src/main/resources/assets/voxelmcp/icon.png` |

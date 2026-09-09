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

The mark is a ten-block cube banded purple, blue, light blue and white, with its top
north-east corner cut along a diagonal plane and the missing blocks on their way in as orange
concrete, shrinking with distance. The wordmark is a seven-block pixel font, two blocks deep,
light blue for "Voxel" and orange for "MCP", rendered from the south at a 15° pitch so the top
faces catch the light. Both are placed with `fill` and `set_blocks` at world (0, 120, 200) and
rendered with `render` on a transparent background; ImageMagick only trims, scales and puts the
two renders side by side.

`logo.py` does all of it against a running server and writes the three files:

```
python3 docs/img/logo.py http://127.0.0.1:8642 docs/img
```

| File | What |
|---|---|
| `logo.png` | the mark, 512 px |
| `header.png` | mark and wordmark, the README header |
| `icon.png` | the mark at 128 px, copied to `src/main/resources/assets/voxelmcp/icon.png` |

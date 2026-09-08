# Images

Every render here is the mod's own `render` tool output, saved with its `save` option;
`isd_v2_shot.jpg` is the `screenshot` tool (an in-game frame, view borrowed from a player's
client). Nothing was retouched beyond trimming and scaling.

| File | What |
|---|---|
| `isd_stern.png`, `isd_side.png` | first pass of the Star Destroyer, `docs/builds/isd_v1`, one prompt |
| `isd_v2_*.png` | the corrected build, `docs/builds/isd_v2`, background `#06080d` |
| `isd_v2_shot.jpg` | in-game screenshot of the same build |
| `logo.png` | the logo, recipe below |

## Logo

A 6-block cube with the top north-east corner missing and the missing piece on its way,
built and rendered with the tools, at world (0, 120, 200) facing south:

```
set_origin  x=0 y=120 z=200 facing=south
fill        from=[0,1,0]  size=[6,6,6]  pattern=smooth_quartz
fill        from=[3,4,0]  size=[3,3,3]  pattern=air              # the bite
fill        from=[3,10,0] size=[3,3,3]  pattern=orange_concrete  # the piece on its way
render      from=[0,1,0] to=[5,12,5] view=north-east pitch=25 width=1024 height=1024 background=transparent
```

The image is then trimmed, padded to a square and scaled: 512 px for `logo.png`,
128 px for the mod icon at `src/main/resources/assets/voxelmcp/icon.png`.

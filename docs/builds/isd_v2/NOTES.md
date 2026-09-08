# isd_v2 — fixes applied on top of isd_v1 (2026-09-08)

Run in order with the same origin (player platform, +z = bow), edit_settings updates=none:

1. 10_bridge.js    — clears the old T-shaped tower above the collar; short neck (15 wide, flared base) rising into a
                     61-wide command block with a 1:3 chamfered underside, window band along the front edge,
                     starboard shield dome r=6. Then: copy [16,87,88] size [15,10,15] anchor [23,90,95];
                     paste at [-23,90,95] flip x  (port dome).
2. 11_terraces.js  — clears the old terraces/skirt/city boxes/turrets; three crisp vertical-walled terraces with
                     chevron fronts (tops ridge+5 / +12 / +16), raised stepped spine, tower pedestal (top 32),
                     wall windows + seam greebles, large flat roof plates, turret footings + wall sockets, one turret.
                     Then: copy [22,45,148] size [9,4,5] anchor [24,45,150]; paste at [26,45,137], [28,46,124],
                     [29,46,111]; paste flip x at [-24,45,150], [-26,45,137], [-28,46,124], [-29,46,111].
3. 12_engines.js   — intermediate stern (protruding bells on a flat wall); superseded by 15_stern_v4.js but kept for history.
4. 14_tower_hex.js — final tower: shoulder ridge+17 with a 34-degree ramp to the stern deck; tapered neck (21->15 wide,
                     16 tall, slanted front, ribbed rear channel + waste pit); command block 71 wide x 17 tall x 33 deep with the
                     hexagonal cross-section (lower chamfer, flat vertical sides, roof facets to a narrow flat top); domes r=6
                     on stalks standing on the facets; gantry comm tower on the flat top. Supersedes 10_bridge.js and the
                     T3/collar of 11_terraces.js.

5. 16_stern_v5.js  — FINAL stern: the ISD hexagonal section (thin tips at trench level, shallow roof to a +13 crown, deep V
                     to a -26 flat bottom, blended in from d 230), superstructure stopping at d 293, engine wall recessed 4
                     under a 3-layer roof lip, squared housings around the three big bells, framed boxes for the stacked small
                     bells, machinery wall, tip columns restored to the natural hull top.
6. 17_stern_rim.js — lengthens the big bells to 14 and extrudes the hexagonal rim aft as a chevron in plan
                     (d 302 at the tips, d 314 at the centreline, covering the middle bell); the engines stay back.
7. 18_neck_slope.js — the tower's aft profile made one inclined plane from the bridge roof's rear edge (d 287) down to the
                     chevron rim roof (d 312): block rear layers extended onto it, neck with a vertical front, buttress below,
                     ribbed channel and waste pit down the whole face.

Run order for a full rebuild: isd_v1 scripts, then 11_terraces.js (+ turret pastes), 14_tower_hex.js, 16_stern_v5.js, 17_stern_rim.js, 18_neck_slope.js
(10_bridge.js / 12_engines.js are superseded and kept only for history).

Result saved as schematics/isd_v2.schem; renders in images/readme/isd_v2_{bow,side,stern}.png, in-game shot isd_v2_shot.png.

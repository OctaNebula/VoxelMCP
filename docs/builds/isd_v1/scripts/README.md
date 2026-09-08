# isd_v1 build scripts (VoxelMCP run_script)

Rebuild order, each as one run_script call with the origin at the player's platform (local +z = bow direction):

1. 01_hull.js           — hull, trench cut, ventral bulge + hangar, terraces, tower, domes, turrets, engine nozzles (~487k blocks)
2. 00_header.js + 02_trench_stern.js   — trench greebles, stern-face recolor + pipes, nozzle studs
3. 00_header.js + 03_city.js           — superstructure "city" boxes, terrace-wall windows, neck windows, domes/mast redo
4. 00_header.js + 04_hull_detail.js    — panel lines, raised plates, hull greebles, reactor bulb, ventral pods, darker stern recolor
5. 05_hangar_lights.js                 — sea lanterns in the hangar

Scripts 2-4 need 00_header.js prepended (shared geometry; it must match the constants in 01_hull.js).
Session settings used: edit_settings updates=none, physics=false.
The finished ship is saved as schematics/isd_v1.schem (anchor = stern-face centre at trench level, local (0,30,50)).
See PLAN.md for the dimension table.

# ISD v1 — dimension plan (local coords, origin = player platform, +z = away from player)

Length L = 300. Stern face at z = 50, bow tip at z = 350.  d = 350 - z = distance from bow (0..300).
Trench (waterline) level Y0 = 30.  All heights below are relative to Y0.

## Main hull = flat pyramid, apex at the bow, hexagonal base at the stern
  half-width      w(d) = 85 * d/300            -> stern width 171 (0.57 L), apex angle ~32 deg
  ridge height    R(d) = 14 * d/300            -> +14 at stern (upper hull slope 10/85 = 6.7 deg)
  keel depth      K(d) = 18 * d/300            -> -18 at stern (lower hull slope 14/85 = 9.4 deg)
  edge half-thick E(d) = min(4, 0.55 R(d))     -> edge 8 tall at stern, tapering forward
  top(x,d) = E + (R-E)(1-|x|/w);  bot(x,d) = -E - (K-E)(1-|x|/w)
  Stern centre thickness 32 (~11% of L).  Slabs used on both surfaces for half-block smoothing.

## Trench
  band y in [-1,1], cut 3 deep into the edge, dark back wall, for d >= 145
  band y = 0 only, 2 deep, for 75 <= d < 145.  Nothing forward of d = 75.

## Ventral bulge + hangar
  d in [88,218], half-width 5 -> 16 (d=140) -> 17 (d=195) -> 10 (d=218)
  bottom = keel - 7 (ramped in over the first/last 12 blocks), sides 2:1
  hangar opening |x| <= 10, d in [125,155], cut up to the keel line, dark walls, lit ceiling

## Superstructure (tops follow the ridge slope, sides 2:1)
  T1  d 130..300  top R+4   half-width 3 -> 28 (d200) -> 44 (d270..300)
  T2  d 170..285  top R+10  half-width 3 -> 22 (d230) -> 28 (d270..285)
  T3  d 215..275  top R+14  half-width 4 -> 16 (d245..275)
  collar   d 245..263 |x|<=11  top +30 (abs)
  neck     d 247..261 |x|<=9   top +48
  bridge   d 245..263 |x|<=19  y 48..54, front stepped forward going up, window band y=51
  domes    r=5 centred (x=+-14, y=59, d=254)
  mast     x=0, d=258, y 55..66
  8 turbolaser turrets on T1 at d = 180,200,220,240, |x| = hw1-5

## Engines (stern face z=50, nozzles recessed, rim protrudes 2 toward the player)
  large r=12 at (x=0,+-27, y=-1);  small r=5 at (x=+-47,+-59, y=-1)
  bowl depth 4 (edge) -> 12 (centre); glow: sea_lantern core, light_blue_concrete, gray_concrete

## Palette
  plating panels: smooth_stone 50%, polished_andesite 25%, light_gray_concrete 8%, stone 8%, polished_diorite 8%
  slabs: matching *_slab (light_gray_concrete -> smooth_stone_slab)
  dark/greeble: gray_concrete, polished_deepslate, deepslate_tiles, andesite, cobbled_deepslate, tuff
  total height: bulge bottom -20 .. dome top +64  => 84 blocks (0.28 L)

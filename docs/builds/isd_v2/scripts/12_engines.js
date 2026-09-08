// isd_v2 fix 3 (second version): protruding bell nozzles under a deck lip, small engines stacked in pairs between the big ones.
// Runs on the v1 stern (hexagonal cross-section) with the v2 T1 deck. Replaces the earlier "squared box" attempt.
const L = 300, ZS = 50, Y0 = 30, HW = 85, RID = 14, KEEL = 18, EDGE = 4;
const w = d => HW*d/L, R = d => RID*d/L, K = d => KEEL*d/L, E = d => Math.min(EDGE, R(d)*0.55), zOf = d => ZS + L - d;
function lerp(pts, d) { if (d <= pts[0][0]) return pts[0][1]; for (let i = 1; i < pts.length; i++) { if (d <= pts[i][0]) { const a = pts[i-1], b = pts[i]; return a[1] + (b[1]-a[1]) * (d-a[0]) / (b[0]-a[0]); } } return pts[pts.length-1][1]; }
function hash(a, b, c) { const s = Math.sin(a * 12.9898 + b * 78.233 + c * 37.719) * 43758.5453; return s - Math.floor(s); }
function pick(arr, r) { return arr[Math.min(arr.length - 1, Math.floor(r * arr.length))]; }
function box(x0,y0,z0,x1,y1,z1,p){ fill(Math.min(x0,x1),Math.min(y0,y1),Math.min(z0,z1),Math.max(x0,x1),Math.max(y0,y1),Math.max(z0,z1),p); }
const PLATE = []; function addP(n, k) { for (let i = 0; i < k; i++) PLATE.push(n); }
addP('smooth_stone', 33); addP('polished_andesite', 8); addP('clay', 6); addP('polished_diorite', 3);
const SLAB = { smooth_stone: 'smooth_stone_slab', polished_andesite: 'polished_andesite_slab', clay: 'smooth_stone_slab', stone: 'stone_slab', polished_diorite: 'polished_diorite_slab' };
function plate(x, z, face) { const px = Math.floor(Math.abs(x) / 4); const pz = Math.floor((z + (px % 3) * 5) / 14); return PLATE[Math.floor(hash(px, pz, face) * PLATE.length)]; }
function hullTop(x, d) { x = Math.abs(x); const wd = w(d), Ed = E(d), Rd = R(d); const f = wd > 0 ? x / wd : 0; return Ed + (Rd - Ed) * (1 - f); }
function hullBot(x, d) { x = Math.abs(x); const wd = w(d), Ed = E(d), Kd = K(d); const f = wd > 0 ? x / wd : 0; return -Ed - (Kd - Ed) * (1 - f); }
function topCells(t) { const yt = Math.floor(t), gt = t - yt; const tf = gt >= 0.75 ? yt : yt - 1; const ts = (gt >= 0.25 && gt < 0.75) ? yt : null; return { tf, ts, free: ts !== null ? ts + 1 : tf + 1 }; }
function botCells(b) { const yb = Math.floor(b), gb = b - yb; const bf = gb <= 0.25 ? yb : yb + 1; const bs = (gb > 0.25 && gb < 0.75) ? yb : null; return { bf, bs, free: bs !== null ? bs - 1 : bf - 1 }; }
const N1 = {hw:[[145,0],[165,30],[300,52]]};
const t1 = d => R(d) + 5;
const hwT = d => d >= 280 ? 63 : (d >= 272 ? Math.round(52 + (d - 272) * 11 / 8) : 52);
function deckTop(x, d) { const ax = Math.abs(x); if (ax <= lerp(N1.hw, d)) return t1(d); return t1(d) - 2 * Math.max(0, ax - hwT(d)); }
// 1. deck extension with a 2:1 chamfered outer edge (d >= 272)
for (let d = 272; d <= 300; d++) {
  const z = zOf(d), xi = Math.floor(w(d));
  for (let x = -xi; x <= xi; x++) {
    if (Math.abs(x) <= lerp(N1.hw, d)) continue;
    const top = deckTop(x, d), ht = hullTop(x, d); if (top <= ht + 0.01) continue;
    const hc = topCells(ht), tc = topCells(top), p = plate(x, z, 1), start = hc.ts !== null ? hc.ts : hc.tf + 1;
    if (tc.tf >= start) fill(x, Y0 + start, z, x, Y0 + tc.tf, z, p);
    if (tc.ts !== null) set(x, Y0 + tc.ts, z, SLAB[p] + '[type=bottom]');
  }
}
// 2. clear the old rims/greebles in front of the old face, then recess the wall 3 blocks under the deck
box(-70, Y0 - 20, 44, 70, Y0 + 22, 49, 'air');
function recessTop(x) { const t = deckTop(x, 300); return Math.min(15, topCells(t).tf - 3); }
for (let d = 298; d <= 300; d++) { const z = zOf(d); for (let x = -69; x <= 69; x++) { const bc = botCells(hullBot(x, d)); const rt = recessTop(x); if (rt >= bc.bf - 1) fill(x, Y0 + bc.bf - 1, z, x, Y0 + rt, z, 'air'); } }
// 3. solidify the old nozzle bowls behind the new wall (z 53..62)
for (let d = 288; d <= 297; d++) { const z = zOf(d); for (let x = -66; x <= 66; x++) { const bc = botCells(hullBot(x, d)); const top = Math.min(15, topCells(Math.max(hullTop(x, d), deckTop(x, d))).tf); if (top >= bc.bf) fill(x, Y0 + bc.bf, z, x, Y0 + top, z, plate(x, z, 1)); if (bc.bs !== null) set(x, Y0 + bc.bs, z, SLAB[plate(x, z, 2)] + '[type=top]'); } }
// 4. bells: [cx, cy, throat r, exit r, length, big]
const ZW = zOf(297);
const BELLS = [[0, 2, 8, 12, 10, true], [38, 2, 8, 12, 10, true], [-38, 2, 8, 12, 10, true], [19, 8, 3, 4, 6, false], [-19, 8, 3, 4, 6, false], [19, -4, 3, 4, 6, false], [-19, -4, 3, 4, 6, false]];
function inThroat(x, y, pad) { for (const b of BELLS) { const dx = x - b[0], dy = y - b[1]; if (dx*dx + dy*dy <= (b[2] + pad) * (b[2] + pad)) return true; } return false; }
function inExit(x, y, pad) { for (const b of BELLS) { const dx = x - b[0], dy = y - b[1]; if (dx*dx + dy*dy <= (b[3] + pad) * (b[3] + pad)) return true; } return false; }
// wall face (z = 53): dark machinery mix
const WALLG = ['gray_concrete','polished_deepslate','deepslate_tiles','cyan_terracotta','gray_wool','gray_concrete','polished_deepslate','polished_andesite'];
for (let x = -69; x <= 69; x++) { const bc = botCells(hullBot(x, 297)); const rt = recessTop(x); for (let y = bc.bf; y <= rt; y++) if (!inThroat(x, y, 0.75)) set(x, Y0 + y, ZW, pick(WALLG, hash(x, y, 31))); }
function bell(cx, cy, r0, r1, len, big) {
  for (let k = 0; k <= len; k++) {
    const z = ZW - k, r = r0 + (r1 - r0) * Math.pow(k / len, 1.6);
    for (let dx = -r1 - 2; dx <= r1 + 2; dx++) for (let dy = -r1 - 2; dy <= r1 + 2; dy++) {
      const rho = Math.sqrt(dx*dx + dy*dy), x = cx + dx, y = Y0 + cy + dy;
      if (k === len && rho > r + 0.75 && rho <= r + 1.6) { set(x, y, z, 'stone'); continue; }
      if (rho > r + 0.75) continue;
      if (rho > r - 0.75) { set(x, y, z, (k === len || k === 2 || (big && k === 6)) ? 'polished_deepslate' : (hash(dx, dy, k) < 0.8 ? 'smooth_stone' : 'polished_andesite')); continue; }
      if (big && rho > r - 1.75) { set(x, y, z, 'packed_ice'); continue; }
      if (k === 0) { if (rho <= 2.5) { set(x, y, z, 'air'); set(x, y, z + 1, 'air'); set(x, y, z + 2, 'sea_lantern'); } else if (rho <= (big ? 4.5 : 1.8)) set(x, y, z, big ? 'sea_lantern' : 'sea_lantern'); else set(x, y, z, 'light_blue_concrete'); }
      else set(x, y, z, 'air');
    }
  }
}
for (const b of BELLS) bell(b[0], b[1], b[2], b[3], b[4], b[5]);
// 5. pipes and machinery on the wall between and around the bells (protruding to z = 52)
function faceCell(x, y) { const bc = botCells(hullBot(x, 297)); return Math.abs(x) <= 69 && y >= bc.bf && y <= recessTop(x); }
for (const px of [-10, 10, -13, 13, -25, 25, -28, 28, -52, 52, -56, 56]) for (let y = -13; y <= 13; y++) if (faceCell(px, y) && !inExit(px, y, 0.5)) set(px, Y0 + y, ZW - 1, hash(px, y, 33) < 0.85 ? 'polished_deepslate' : 'gray_concrete');
for (let x = -62; x <= 62; x++) if (faceCell(x, 13) && !inExit(x, 13, 0.5)) set(x, Y0 + 13, ZW - 1, 'polished_deepslate');
for (let x = -69; x <= 69; x++) for (let y = -16; y <= 15; y++) if (faceCell(x, y) && !inExit(x, y, 1.5) && hash(x, y, 34) < 0.16) set(x, Y0 + y, ZW - 1, pick(['gray_concrete','deepslate_tiles','chiseled_deepslate','polished_basalt','cyan_terracotta'], hash(x, y, 35)));
log('engines v3 ops', count());
'engines v3'

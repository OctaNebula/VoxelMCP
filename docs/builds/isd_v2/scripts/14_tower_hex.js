// isd_v2 final tower (supersedes 10_bridge.js, 13_tower.js and the T3/collar of 11_terraces.js).
// Shoulder terrace ridge+17 (d 240..290) with a ramp down to the stern deck; neck 16 layers tapering 21 -> 15 wide with a
// slanted front and a ribbed vertical rear channel + waste pit; command block with a HEXAGONAL cross-section: lower chamfer
// (half-width 25 -> 34), FLAT vertical sides (35, 7 layers), long roof facets (32 -> 14) to a narrow flat top; d 255..287;
// window band on the vertical front face; domes r=6 on stalks standing on the roof facets; gantry comm tower on the flat top.
const L = 300, ZS = 50, Y0 = 30, HW = 85, RID = 14, EDGE = 4;
const w = d => HW*d/L, R = d => RID*d/L, E = d => Math.min(EDGE, R(d)*0.55), zOf = d => ZS + L - d;
function lerp(pts, d) { if (d <= pts[0][0]) return pts[0][1]; for (let i = 1; i < pts.length; i++) { if (d <= pts[i][0]) { const a = pts[i-1], b = pts[i]; return a[1] + (b[1]-a[1]) * (d-a[0]) / (b[0]-a[0]); } } return pts[pts.length-1][1]; }
function hash(a, b, c) { const s = Math.sin(a * 12.9898 + b * 78.233 + c * 37.719) * 43758.5453; return s - Math.floor(s); }
function pick(arr, r) { return arr[Math.min(arr.length - 1, Math.floor(r * arr.length))]; }
function box(x0,y0,z0,x1,y1,z1,p){ fill(Math.min(x0,x1),Math.min(y0,y1),Math.min(z0,z1),Math.max(x0,x1),Math.max(y0,y1),Math.max(z0,z1),p); }
const PLATE = []; function addP(n, k) { for (let i = 0; i < k; i++) PLATE.push(n); }
addP('smooth_stone', 33); addP('polished_andesite', 8); addP('clay', 6); addP('polished_diorite', 3);
const SLAB = { smooth_stone: 'smooth_stone_slab', polished_andesite: 'polished_andesite_slab', clay: 'smooth_stone_slab', stone: 'stone_slab', polished_diorite: 'polished_diorite_slab', gray_concrete: 'polished_deepslate_slab', polished_deepslate: 'polished_deepslate_slab', deepslate_tiles: 'deepslate_tile_slab', cyan_terracotta: 'polished_deepslate_slab' };
function plate(x, z, face) { const px = Math.floor(Math.abs(x) / 4); const pz = Math.floor((z + (px % 3) * 5) / 14); return PLATE[Math.floor(hash(px, pz, face) * PLATE.length)]; }
function hullTop(x, d) { x = Math.abs(x); const wd = w(d), Ed = E(d), Rd = R(d); const f = wd > 0 ? x / wd : 0; return Ed + (Rd - Ed) * (1 - f); }
function topCells(t) { const yt = Math.floor(t), gt = t - yt; const tf = gt >= 0.75 ? yt : yt - 1; const ts = (gt >= 0.25 && gt < 0.75) ? yt : null; return { tf, ts, free: ts !== null ? ts + 1 : tf + 1 }; }
const N1 = {hw:[[145,0],[165,30],[300,52]]}, N2 = {hw:[[180,0],[196,20],[285,32]]};
const T3H = 17;
const hw3 = d => lerp([[240, 8], [250, 23], [290, 23]], d);
const rampTop = d => (R(284) + T3H) - (d - 284) * ((R(284) + T3H - 19.5) / 16);
function baseTop(x, d) { x = Math.abs(x); let t = hullTop(x, d); if (d >= 145 && x <= lerp(N1.hw, d)) t = Math.max(t, R(d) + 5); if (d >= 180 && d <= 285 && x <= lerp(N2.hw, d)) t = Math.max(t, R(d) + 12); return t; }
function surfTop(x, d) { x = Math.abs(x); let t = baseTop(x, d);
  if (d >= 228 && d <= 240 && x <= 6) t = Math.max(t, d < 232 ? R(d) + 16 : R(d) + T3H);
  if (d >= 240 && d <= 290 && x <= hw3(d)) t = Math.max(t, d < 284 ? R(d) + T3H : rampTop(d));
  if (d > 290 && d <= 300 && x <= 23) t = Math.max(t, rampTop(d));
  return t; }
function protect(x, d) { const ax = Math.abs(x); return ax >= 23 && ((d >= 236 && d <= 242) || (d >= 223 && d <= 229)); }
for (let d = 226; d <= 300; d++) { const z = zOf(d), xi = Math.floor(w(d));
  for (let x = -36; x <= 36; x++) { if (Math.abs(x) > xi || protect(x, d)) continue;
    const bt = baseTop(x, d), bc = topCells(bt), startB = bc.ts !== null ? bc.ts : bc.tf + 1;
    if (Math.abs(x) <= 33) { fill(x, Y0 + startB, z, x, Y0 + 80, z, 'air'); if (bc.ts !== null) set(x, Y0 + bc.ts, z, SLAB[plate(x, z, 1)] + '[type=bottom]'); }
    else fill(x, Y0 + 40, z, x, Y0 + 80, z, 'air');
    const nt = surfTop(x, d); if (nt > bt + 0.01) { const tc = topCells(nt), p = plate(x, z, 1); if (tc.tf >= startB) fill(x, Y0 + startB, z, x, Y0 + tc.tf, z, p); if (tc.ts !== null) set(x, Y0 + tc.ts, z, SLAB[p] + '[type=bottom]'); }
  } }
for (const d of [288, 292, 296]) { const c = topCells(rampTop(d)), z = zOf(d); for (let x = -22; x <= 22; x++) { if (c.ts !== null) set(x, Y0 + c.ts, z, 'stone_slab[type=bottom]'); else set(x, Y0 + c.tf, z, 'stone'); } }
const yN0 = topCells(R(271) + T3H).free, NH = 16;   // neck: 16 layers, base 21 wide -> top 15, slanted front, ribbed rear channel + waste pit
for (let j = 0; j < NH; j++) { const y = Y0 + yN0 + j, dF = 259 + Math.round(j * 8 / (NH - 1)), hw = 10 - Math.round(j * 3 / (NH - 1));
  box(-hw, y, zOf(283), hw, y, zOf(dF), (j === 5 || j === 11) ? 'polished_andesite' : 'smooth_stone');
  const cw = j < 8 ? 2 : 1;
  box(-cw, y, zOf(283), cw, y, zOf(283), (j % 2 === 0) ? 'gray_concrete' : 'polished_andesite');
  if (j <= 3) box(-2, y, zOf(283), 2, y, zOf(283), 'black_concrete');
  if (j === 3 || j === 7 || j === 12) for (let d = dF + 2; d <= 281; d += 2) { set(hw, y, zOf(d), 'black_concrete'); set(-hw, y, zOf(d), 'black_concrete'); }
  set(hw, y, zOf(270), 'gray_concrete'); set(-hw, y, zOf(270), 'gray_concrete');
  if (j % 2 === 0) for (let x = -hw + 2; x <= hw - 2; x += 4) set(x, y, zOf(dF), 'gray_concrete');
}
const GS = ['gray_concrete','polished_deepslate_slab[type=bottom]','deepslate_tiles','polished_andesite_slab[type=bottom]','cyan_terracotta'];
for (let d = 258; d <= 284; d++) for (const x of [-11, 11]) if (hash(d, x, 43) < 0.55) set(x, Y0 + yN0, zOf(d), pick(GS, hash(d, x, 44)));
for (let x = -10; x <= 10; x++) if (hash(x, 9, 43) < 0.55) set(x, Y0 + yN0, zOf(258), pick(GS, hash(x, 10, 43)));
// command block: 17 layers; lower chamfer (25->34), flat vertical sides (35 x 7 layers), roof facets (32->14); d 255..287
const yB0 = yN0 + NH, HWS = [25, 28, 31, 34, 35, 35, 35, 35, 35, 35, 35, 32, 29, 26, 22, 18, 14];
for (let j = 0; j < HWS.length; j++) { const y = Y0 + yB0 + j; box(-HWS[j], y, zOf(287), HWS[j], y, zOf(255), (j === 4 || j === 10) ? 'stone' : 'smooth_stone'); }
for (let x = -33; x <= 33; x++) { set(x, Y0 + yB0 + 8, zOf(255), (x % 7 === 0) ? 'gray_concrete' : 'black_concrete'); if (x % 3 === 0 && Math.abs(x) <= 30) set(x, Y0 + yB0 + 2, zOf(255), 'gray_concrete'); }
for (let x = -33; x <= 33; x++) { set(x, Y0 + yB0 + 6, zOf(287), (x % 4 === 0) ? 'black_concrete' : 'gray_concrete'); set(x, Y0 + yB0 + 7, zOf(287), (x % 4 === 2) ? 'black_concrete' : 'gray_concrete'); }
for (const x of [-14, 14, -26, 26]) for (let j = 1; j <= 13; j++) if (Math.abs(x) <= HWS[j]) { set(x, Y0 + yB0 + j, zOf(287), 'polished_deepslate'); set(x, Y0 + yB0 + j, zOf(255), 'polished_deepslate'); }
for (let d = 257; d <= 285; d += 3) for (const j of [5, 9]) { set(35, Y0 + yB0 + j, zOf(d), 'black_concrete'); set(-35, Y0 + yB0 + j, zOf(d), 'black_concrete'); }
for (let d = 256; d <= 286; d++) { set(35, Y0 + yB0 + 7, zOf(d), 'gray_concrete'); set(-35, Y0 + yB0 + 7, zOf(d), 'gray_concrete'); }
for (let j = 11; j < HWS.length; j++) for (let d = 256; d <= 286; d += 2) for (const s of [-1, 1]) { const x = s * HWS[j]; if (hash(x, d, 45 + j) < 0.28) set(x, Y0 + yB0 + j + 1, zOf(d), pick(['polished_deepslate_slab[type=bottom]','gray_concrete','polished_andesite_slab[type=bottom]','deepslate_tile_slab[type=bottom]'], hash(x, d, 60 + j))); }
// domes on stalks standing on the roof facets; gantry comm tower on the flat top
const yTop = Y0 + yB0 + HWS.length;
for (const cx of [-22, 22]) { for (let dx = -2; dx <= 2; dx++) for (let dz = -2; dz <= 2; dz++) if (dx*dx + dz*dz <= 5.5) box(cx + dx, Y0 + yB0 + 14, zOf(280) + dz, cx + dx, yTop + 1, zOf(280) + dz, 'polished_andesite');
  sphere(cx, yTop + 7, zOf(280), 6, '80%smooth_stone,20%polished_andesite'); }
for (const ax of [-6, 6]) box(ax, yTop, zOf(259), ax, yTop + 5, zOf(259), 'polished_andesite');
box(-7, yTop + 6, zOf(260), 7, yTop + 6, zOf(258), 'polished_andesite'); box(-5, yTop + 7, zOf(260), 5, yTop + 7, zOf(258), 'gray_concrete');
box(-2, yTop, zOf(261), 2, yTop + 2, zOf(257), 'gray_concrete'); set(0, yTop + 8, zOf(259), 'lightning_rod');
for (let x = -13; x <= 13; x++) { if (hash(x, 1, 41) < 0.4) set(x, yTop, zOf(255), pick(['polished_deepslate_slab[type=bottom]','gray_concrete','polished_andesite_slab[type=bottom]'], hash(x, 2, 41))); if (hash(x, 3, 41) < 0.4) set(x, yTop, zOf(287), pick(['polished_deepslate_slab[type=bottom]','gray_concrete','deepslate_tile_slab[type=bottom]'], hash(x, 4, 41))); }
const DK = ['gray_concrete','polished_deepslate','deepslate_tiles','cyan_terracotta','polished_deepslate'], LT = ['polished_andesite','stone','smooth_stone'];
function seamCell(x, d, freeY, r, r2, dense) { const z = zOf(d);
  if (r < dense*0.45) set(x, Y0+freeY, z, pick(DK, r2)); else if (r < dense*0.8) set(x, Y0+freeY, z, SLAB[pick(DK, r2)] + '[type=bottom]');
  else if (r < dense) { set(x, Y0+freeY, z, pick(LT, r2)); set(x, Y0+freeY+1, z, SLAB[pick(DK, r2)] + '[type=bottom]'); } }
function wallDetail(d, s, seed) { const z = zOf(d);
  for (let x = 0; x < 33; x++) { const tIn = surfTop(x, d), tOut = surfTop(x+1, d); if (tIn - tOut < 2) continue;
    const yLo = topCells(tOut).free, yHi = topCells(tIn).tf;
    for (const yy of [yLo + 2, yLo + 5, yLo + 8]) if (yy < yHi && d % 2 === 0 && hash(d, yy, seed) < 0.7) set(s*x, Y0+yy, z, 'black_concrete');
    const co = topCells(tOut); if (co.ts !== null) set(s*(x+1), Y0 + co.ts, z, plate(x+1, z, 1));
    seamCell(s*(x+1), d, yLo, hash(d, x, seed+1), hash(d, x, seed+2), 0.6);
    if (hash(d, x, seed+5) < 0.3 && x >= 1) { const ct = topCells(tIn); if (ct.ts !== null) set(s*(x-1), Y0+ct.ts, z, plate(x-1, z, 1)); set(s*(x-1), Y0+ct.free, z, pick(['polished_deepslate_slab[type=bottom]','gray_concrete','polished_andesite_slab[type=bottom]','deepslate_tile_slab[type=bottom]'], hash(d,x,seed+6))); } } }
for (let d = 228; d <= 300; d++) for (const s of [-1, 1]) wallDetail(d, s, 101);
function dWallDetail(x, s, seed) { for (let d = 226; d <= 299; d++) { const t0 = surfTop(x, d), t1 = surfTop(x, d+1); if (Math.abs(t0 - t1) < 2) continue;
    const aft = t0 > t1, dw = aft ? d : d+1, df = aft ? d+1 : d, tHigh = Math.max(t0, t1), tLow = Math.min(t0, t1);
    const yLo = topCells(tLow).free, yHi = topCells(tHigh).tf, zw = zOf(dw), zf = zOf(df);
    for (const yy of [yLo + 2, yLo + 5, yLo + 8]) if (yy < yHi && x % 2 === 0 && hash(x, yy, seed) < 0.7) set(s*x, Y0+yy, zw, 'black_concrete');
    const cf = topCells(tLow); if (cf.ts !== null) set(s*x, Y0+cf.ts, zf, plate(x, zf, 1));
    seamCell(s*x, df, yLo, hash(x, d, seed+1), hash(x, d, seed+2), 0.6); } }
for (let x = 0; x <= 32; x++) for (const s of [-1, 1]) dWallDetail(x, s, 201);

// isd_v2 fix 2 — see README. Geometry header identical to isd_v1/00_header.js constants.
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
const O1 = {d0:130,d1:300,h:4,hw:[[130,2],[190,14],[205,30],[270,44],[300,44]]};
const O2 = {d0:170,d1:285,h:10,vert:true,hw:[[170,2],[205,12],[225,22],[270,28],[285,28]]};
const O3 = {d0:215,d1:275,h:14,vert:true,hw:[[215,4],[245,16],[275,16]]};
function oldTop(x, d) { x = Math.abs(x); let top = hullTop(x, d); const Rd = R(d);
  for (const T of [O1,O2,O3]) if (d >= T.d0 && d <= T.d1) { const hw = lerp(T.hw, d); const over = Math.max(0, x - hw); const t = (over > 0 && T.vert) ? -1e9 : Rd + T.h - 2*over; if (t > top) top = t; }
  if (d >= 245 && d <= 263 && x <= 11 && top < 30) top = 30;
  return top; }
const N1 = {d0:145,d1:300,h:5,hw:[[145,0],[165,30],[300,52]]};
const N2 = {d0:180,d1:285,h:12,hw:[[180,0],[196,20],[285,32]]};
const N3 = {d0:232,d1:272,h:16,hw:[[232,5],[240,17],[272,17]]};
const spineHW = d => d < 196 ? 5 : 6;
function spineTop(d) { if (d < 135 || d > 240) return -1e9; if (d < 165) return R(d)+8; if (d < 196) return R(d)+9; if (d < 232) return R(d)+16; return R(d)+20; }
function newTop(x, d) { x = Math.abs(x); let top = -1e9; const Rd = R(d);
  for (const T of [N1,N2,N3]) if (d >= T.d0 && d <= T.d1 && x <= lerp(T.hw, d)) top = Math.max(top, Rd + T.h);
  if (x <= spineHW(d)) top = Math.max(top, spineTop(d));
  if (d >= 241 && d <= 266 && x <= 11) top = Math.max(top, 32);
  return top; }
function surfTop(x, d) { return Math.max(newTop(x, d), hullTop(x, d)); }
for (let d = 125; d <= 300; d++) {
  const z = zOf(d), xi = Math.floor(w(d));
  for (let x = -62; x <= 62; x++) {
    if (Math.abs(x) > xi) continue;
    const ht = hullTop(x, d), hc = topCells(ht), ot = oldTop(x, d), nt = newTop(x, d);
    const inTower = Math.abs(x) <= 31 && d >= 242 && d <= 267, inFlare = Math.abs(x) <= 8 && d >= 246 && d <= 260;
    const limit = inTower ? (inFlare ? 29 : 30) : 70;
    const start = hc.ts !== null ? hc.ts : hc.tf + 1;
    if (ot > ht + 0.01) { fill(x, Y0 + start, z, x, Y0 + limit, z, 'air'); if (hc.ts !== null) set(x, Y0 + hc.ts, z, SLAB[plate(x, z, 1)] + '[type=bottom]'); }
    if (nt > ht + 0.01) { const tc = topCells(nt); const p = nt === 32 ? 'polished_andesite' : plate(x, z, 1);
      if (tc.tf >= start) fill(x, Y0 + start, z, x, Y0 + tc.tf, z, p);
      if (tc.ts !== null) set(x, Y0 + tc.ts, z, SLAB[p] + '[type=bottom]'); }
  }
}
const DK = ['gray_concrete','polished_deepslate','deepslate_tiles','cyan_terracotta','polished_deepslate'];
const LT = ['polished_andesite','stone','smooth_stone'];
function seamCell(x, d, freeY, r, r2, dense) { const z = zOf(d);
  if (r < dense*0.45) set(x, Y0+freeY, z, pick(DK, r2));
  else if (r < dense*0.8) set(x, Y0+freeY, z, SLAB[pick(DK, r2)] + '[type=bottom]');
  else if (r < dense) { set(x, Y0+freeY, z, pick(LT, r2)); set(x, Y0+freeY+1, z, SLAB[pick(DK, r2)] + '[type=bottom]'); } }
function wallDetail(d, s, seed) {
  const xi = Math.floor(w(d)), z = zOf(d);
  for (let x = 0; x < xi - 4; x++) {
    const tIn = surfTop(x, d), tOut = surfTop(x+1, d);
    if (tIn - tOut < 2) continue;
    const yLo = topCells(tOut).free, yHi = topCells(tIn).tf;
    for (const yy of [yLo + 2, yLo + 5, yLo + 8]) if (yy < yHi && d % 2 === 0 && hash(d, yy, seed) < 0.7) set(s*x, Y0+yy, z, 'black_concrete');
    const co = topCells(tOut); if (co.ts !== null) set(s*(x+1), Y0 + co.ts, z, plate(x+1, z, 1));
    seamCell(s*(x+1), d, yLo, hash(d, x, seed+1), hash(d, x, seed+2), 0.6);
    if (hash(d, x, seed+3) < 0.25 && Math.abs(surfTop(x+2, d) - tOut) < 0.5) { if (co.ts !== null) set(s*(x+2), Y0+co.ts, z, plate(x+2, z, 1)); set(s*(x+2), Y0+yLo, z, SLAB[pick(DK, hash(d,x,seed+4))] + '[type=bottom]'); }
    if (hash(d, x, seed+5) < 0.3 && x >= 1) { const ct = topCells(tIn); if (ct.ts !== null) set(s*(x-1), Y0+ct.ts, z, plate(x-1, z, 1)); set(s*(x-1), Y0+ct.free, z, pick(['polished_deepslate_slab[type=bottom]','gray_concrete','polished_andesite_slab[type=bottom]','deepslate_tile_slab[type=bottom]'], hash(d,x,seed+6))); }
  }
}
for (let d = 135; d <= 300; d++) for (const s of [-1, 1]) wallDetail(d, s, 101);
function dWallDetail(x, s, seed) {
  for (let d = 134; d <= 299; d++) {
    const t0 = surfTop(x, d), t1 = surfTop(x, d+1);
    if (Math.abs(t0 - t1) < 2) continue;
    const aft = t0 > t1, dw = aft ? d : d+1, df = aft ? d+1 : d;
    const tHigh = Math.max(t0, t1), tLow = Math.min(t0, t1);
    const yLo = topCells(tLow).free, yHi = topCells(tHigh).tf, zw = zOf(dw), zf = zOf(df);
    for (const yy of [yLo + 2, yLo + 5, yLo + 8]) if (yy < yHi && x % 2 === 0 && hash(x, yy, seed) < 0.7) set(s*x, Y0+yy, zw, 'black_concrete');
    const cf = topCells(tLow); if (cf.ts !== null) set(s*x, Y0+cf.ts, zf, plate(x, zf, 1));
    seamCell(s*x, df, yLo, hash(x, d, seed+1), hash(x, d, seed+2), 0.6);
  }
}
for (let x = 0; x <= 60; x++) for (const s of [-1, 1]) dWallDetail(x, s, 201);
for (let d = 135; d <= 240; d++) { const c = topCells(spineTop(d)), z = zOf(d); if (c.ts !== null) set(0, Y0+c.ts, z, 'stone_slab[type=bottom]'); else set(0, Y0+c.tf, z, 'stone'); }
function plateRect(s, x0, x1, d0, d1) { for (let d = d0; d <= d1; d++) for (let x = x0; x <= x1; x++) { const c = topCells(surfTop(x, d)), z = zOf(d), p = hash(x, d, 7) < 0.85 ? 'smooth_stone' : 'polished_andesite'; if (c.ts !== null) set(s*x, Y0+c.ts, z, p); else set(s*x, Y0+c.tf+1, z, SLAB[p] + '[type=bottom]'); } }
for (const s of [-1, 1]) { plateRect(s, 16, 26, 172, 186); plateRect(s, 34, 44, 248, 264); plateRect(s, 38, 48, 272, 292); plateRect(s, 10, 17, 206, 224); plateRect(s, 20, 26, 258, 278); }
const TD = [200, 213, 226, 239];
for (const d of TD) { const xw = Math.floor(lerp(N2.hw, d)), cx = xw + 4;
  for (const s of [-1, 1]) {
    for (let dx = -2; dx <= 2; dx++) for (let dd = -2; dd <= 2; dd++) { const c = topCells(surfTop(cx+dx, d+dd)); if (c.ts !== null) set(s*(cx+dx), Y0+c.ts, zOf(d+dd), plate(cx+dx, zOf(d+dd), 1)); }
    const y0 = topCells(R(d) + 5).free;
    for (let dd = -1; dd <= 1; dd++) for (let k = 0; k <= 2; k++) set(s*xw, Y0+y0+k, zOf(d+dd), 'black_concrete');
  }
}
{ const d = 200, xw = Math.floor(lerp(N2.hw, d)), cx = xw + 4, cz = zOf(d), y0 = Y0 + topCells(R(d) + 5).free;
  box(cx-2, y0, cz-2, cx+2, y0, cz+2, 'polished_andesite');
  for (const q of [[-2,-2],[2,-2],[-2,2],[2,2]]) set(cx+q[0], y0, cz+q[1], 'air');
  box(cx-1, y0+1, cz-1, cx+1, y0+2, cz+1, 'smooth_stone');
  box(cx-1, y0+3, cz-1, cx+1, y0+3, cz+1, 'polished_deepslate_slab[type=bottom]');
  box(cx+2, y0+2, cz-1, cx+6, y0+2, cz-1, 'polished_deepslate'); box(cx+2, y0+2, cz+1, cx+6, y0+2, cz+1, 'polished_deepslate');
  set(cx+6, y0+2, cz-1, 'gray_concrete'); set(cx+6, y0+2, cz+1, 'gray_concrete');
}

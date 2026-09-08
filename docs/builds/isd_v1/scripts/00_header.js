// ---- shared ISD geometry (must match 01_hull.js) ----
const L = 300, ZS = 50, Y0 = 30;
const HW = 85, RID = 14, KEEL = 18, EDGE = 4;
const w = d => HW * d / L, R = d => RID * d / L, K = d => KEEL * d / L, E = d => Math.min(EDGE, R(d) * 0.55);
const zOf = d => ZS + L - d;
function lerp(pts, d) { if (d <= pts[0][0]) return pts[0][1]; for (let i = 1; i < pts.length; i++) { if (d <= pts[i][0]) { const a = pts[i-1], b = pts[i]; return a[1] + (b[1]-a[1]) * (d-a[0]) / (b[0]-a[0]); } } return pts[pts.length-1][1]; }
function hash(a, b, c) { const s = Math.sin(a * 12.9898 + b * 78.233 + c * 37.719) * 43758.5453; return s - Math.floor(s); }
function pick(arr, r) { return arr[Math.min(arr.length - 1, Math.floor(r * arr.length))]; }
function box(x0,y0,z0,x1,y1,z1,p){ fill(Math.min(x0,x1),Math.min(y0,y1),Math.min(z0,z1),Math.max(x0,x1),Math.max(y0,y1),Math.max(z0,z1),p); }
const PLATE = []; function addP(n, k) { for (let i = 0; i < k; i++) PLATE.push(n); }
addP('smooth_stone', 33); addP('polished_andesite', 8); addP('clay', 6); addP('polished_diorite', 3);
const SLAB = { smooth_stone: 'smooth_stone_slab', polished_andesite: 'polished_andesite_slab', clay: 'smooth_stone_slab', stone: 'stone_slab', polished_diorite: 'polished_diorite_slab',
  gray_concrete: 'polished_deepslate_slab', polished_deepslate: 'polished_deepslate_slab', deepslate_tiles: 'deepslate_tile_slab', deepslate_bricks: 'deepslate_brick_slab', andesite: 'andesite_slab', cyan_terracotta: 'polished_deepslate_slab', polished_basalt: 'polished_deepslate_slab' };
function plate(x, z, face) { const px = Math.floor(Math.abs(x) / 4); const pz = Math.floor((z + (px % 3) * 5) / 14); return PLATE[Math.floor(hash(px, pz, face) * PLATE.length)]; }
const T1 = { d0: 130, d1: 300, h: 4,  hw: [[130, 2], [190, 14], [205, 30], [270, 44], [300, 44]] };
const T2 = { d0: 170, d1: 285, h: 10, vert: true, hw: [[170, 2], [205, 12], [225, 22], [270, 28], [285, 28]] };
const T3 = { d0: 215, d1: 275, h: 14, vert: true, hw: [[215, 4], [245, 16], [275, 16]] };
const TERR = [T1, T2, T3];
const HB = [[88, 8], [130, 16], [195, 17], [218, 10]], BD = [[88, 0], [96, 7], [208, 7], [218, 0]];
function hullTop(x, d) { x = Math.abs(x); const wd = w(d), Ed = E(d), Rd = R(d); const f = wd > 0 ? x / wd : 0; return Ed + (Rd - Ed) * (1 - f); }
function hullBot(x, d) { x = Math.abs(x); const wd = w(d), Ed = E(d), Kd = K(d); const f = wd > 0 ? x / wd : 0; return -Ed - (Kd - Ed) * (1 - f); }
function topAt(x, d) {
  x = Math.abs(x); let top = hullTop(x, d); const Rd = R(d);
  for (const T of TERR) if (d >= T.d0 && d <= T.d1) { const hw = lerp(T.hw, d); const over = Math.max(0, x - hw); const t = (over > 0 && T.vert) ? -1e9 : Rd + T.h - 2 * over; if (t > top) top = t; }
  if (d >= 245 && d <= 263 && x <= 11 && top < 30) top = 30;
  if (d >= 247 && d <= 261 && x <= 9 && top < 48) top = 48;
  return top;
}
function botAt(x, d) {
  x = Math.abs(x); let bot = hullBot(x, d); const Kd = K(d);
  if (d >= 88 && d <= 218) { const hb = lerp(HB, d), dep = lerp(BD, d); if (x <= hb) { const bb = -Kd - dep + 2 * Math.max(0, x - (hb - 6)); if (bb < bot) bot = bb; } }
  if (d >= 125 && d <= 155 && x <= 10) bot = Math.floor(-Kd) + 1;
  return bot;
}
function topCells(t) { const yt = Math.floor(t), gt = t - yt; const tf = gt >= 0.75 ? yt : yt - 1; const ts = (gt >= 0.25 && gt < 0.75) ? yt : null; return { tf, ts, free: ts !== null ? ts + 1 : tf + 1 }; }
function botCells(b) { const yb = Math.floor(b), gb = b - yb; const bf = gb <= 0.25 ? yb : yb + 1; const bs = (gb > 0.25 && gb < 0.75) ? yb : null; return { bf, bs, free: bs !== null ? bs - 1 : bf - 1 }; }
function inHull(x, d) { return d >= 1 && d <= L && Math.abs(x) <= Math.floor(w(d)); }
// stand a block (column of h) on the top surface at (x,d); a half-slab surface is first completed to a full block
function onTop(x, d, blk, h) { const z = zOf(d), c = topCells(topAt(x, d)); if (c.ts !== null) set(x, Y0 + c.ts, z, plate(x, z, 1)); for (let k = 0; k < (h || 1); k++) set(x, Y0 + c.free + k, z, blk); return c.free; }
function underBot(x, d, blk, h) { const z = zOf(d), c = botCells(botAt(x, d)); if (c.bs !== null) set(x, Y0 + c.bs, z, plate(x, z, 2)); for (let k = 0; k < (h || 1); k++) set(x, Y0 + c.free - k, z, blk); return c.free; }

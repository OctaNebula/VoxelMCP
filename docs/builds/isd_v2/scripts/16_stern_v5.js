// isd_v2 FINAL stern (supersedes 12_engines.js and 15_stern_v4.js). Run after 14_tower_hex.js.
// Cross-section at the stern is the ISD hexagon: thin tips at the trench level, a shallow roof rising to a flat +13 crown
// over |x|<=30, and a deep V below (from the tips down to a -26 flat bottom over |x|<=10), blended in from d 230.
// Superstructure (T1 + ramp) stops at d 293; the engine wall is recessed 4 under a 3-layer roof lip with a 2-layer floor lip;
// squared housings (recessed 2 more, light frames) around the three big bells (r 7.5->11, 10 long) at x 0/+-36, y -4;
// framed boxes with the stacked small bells (r 2.5->3.5, 6 long) at x +-18, y 4/-10; pipes and machinery outboard.
// Afterwards run the tip-restore block at the bottom (it puts the outermost three columns back to the natural hull top).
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
const N1 = {hw:[[145,0],[165,30],[300,52]]}, N2 = {hw:[[180,0],[196,20],[285,32]]};
const T3H = 17, rampTop = d => (R(284) + T3H) - (d - 284) * ((R(284) + T3H - 19.5) / 16);
function ssTop(x, d) { x = Math.abs(x); if (d > 293) return -1e9; let t = -1e9;
  if (d >= 145 && x <= lerp(N1.hw, d)) t = Math.max(t, R(d) + 5);
  if (d >= 180 && d <= 285 && x <= lerp(N2.hw, d)) t = Math.max(t, R(d) + 12);
  if (d >= 284 && x <= 23) t = Math.max(t, rampTop(d));
  if (d >= 250 && d < 284 && x <= 23) t = Math.max(t, R(d) + T3H);
  return t; }
function roofTop(x, d) { const ht = hullTop(x, d); if (d < 262) return ht; const crown = 13 - Math.max(0, Math.abs(x) - 30) * 0.2; const k = Math.min(1, (d - 262) / 18); return Math.max(ht, ht + (crown - ht) * k); }
function newBot(x, d) { const hb = hullBot(x, d); if (d < 230) return hb; const t = Math.min(1, (d - 230) / 55); const keel = hullBot(0, d) + (-26 - hullBot(0, d)) * t; const flat = 10 * t; const ax = Math.abs(x), wd = w(d);
  const b = ax <= flat ? keel : keel + (-E(d) - keel) * (ax - flat) / (wd - flat); return Math.min(hb, b); }
box(-90, Y0 - 30, 40, 90, Y0 + 30, 49, 'air');
for (let d = 230; d <= 261; d++) { const z = zOf(d), xi = Math.floor(w(d));
  for (let x = -(xi - 3); x <= xi - 3; x++) { const ob = botCells(hullBot(x, d)), nb = botCells(newBot(x, d)); if (nb.bf < ob.bf) { const pb = plate(x, z, 2); fill(x, Y0 + nb.bf, z, x, Y0 + ob.bf, z, pb); if (nb.bs !== null) set(x, Y0 + nb.bs, z, SLAB[pb] + '[type=top]'); if (ob.bs !== null && ob.bs > nb.bf) set(x, Y0 + ob.bs, z, pb); } } }
for (let d = 262; d <= 300; d++) { const z = zOf(d), xi = Math.floor(w(d));
  for (let x = -xi; x <= xi; x++) {
    const ax = Math.abs(x); if (ax >= xi - 2) continue;
    const rt = roofTop(x, d), rc = topCells(rt), p = plate(x, z, 1);
    const bc = botCells(newBot(x, d)), pb = plate(x, z, 2);
    fill(x, Y0 + bc.bf, z, x, Y0 + rc.tf, z, p);
    set(x, Y0 + bc.bf, z, pb); if (bc.bs !== null) set(x, Y0 + bc.bs, z, SLAB[pb] + '[type=top]');
    if (ssTop(x, d) <= rt + 0.01) { const start = rc.ts !== null ? rc.ts + 1 : rc.tf + 1; fill(x, Y0 + start, z, x, Y0 + 34, z, 'air'); if (rc.ts !== null) set(x, Y0 + rc.ts, z, SLAB[p] + '[type=bottom]'); }
  } }
function lipBot(x) { return topCells(roofTop(x, 300)).tf - 3; }
function floorTop(x) { return botCells(newBot(x, 300)).bf + 2; }
for (let d = 297; d <= 300; d++) { const z = zOf(d); for (let x = -78; x <= 78; x++) { const lo = floorTop(x), hi = lipBot(x); if (lo <= hi) fill(x, Y0 + lo, z, x, Y0 + hi, z, 'air'); } }
const ZW = zOf(296);
const BELLS = [[0, -4, 7.5, 11, 10, true], [36, -4, 7.5, 11, 10, true], [-36, -4, 7.5, 11, 10, true], [18, 4, 2.5, 3.5, 6, false], [-18, 4, 2.5, 3.5, 6, false], [18, -10, 2.5, 3.5, 6, false], [-18, -10, 2.5, 3.5, 6, false]];
const WALLG = ['gray_concrete','polished_deepslate','deepslate_tiles','cyan_terracotta','gray_wool','gray_concrete','polished_deepslate','deepslate_bricks'];
function faceCell(x, y) { return Math.abs(x) <= 78 && y >= floorTop(x) && y <= lipBot(x); }
for (let x = -78; x <= 78; x++) for (let y = floorTop(x); y <= lipBot(x); y++) set(x, Y0 + y, ZW, pick(WALLG, hash(x, y, 31)));
function frameRect(x0, x1, y0, y1, depth) {
  for (let x = x0; x <= x1; x++) for (let y = y0; y <= y1; y++) { if (!faceCell(x, y)) continue;
    const border = (x === x0 || x === x1 || y === y0 || y === y1);
    if (border) { set(x, Y0 + y, ZW, 'polished_andesite'); set(x, Y0 + y, ZW - 1, hash(x, y, 36) < 0.5 ? 'polished_andesite' : 'smooth_stone'); }
    else { for (let k = 0; k < depth; k++) set(x, Y0 + y, ZW + k, 'air'); set(x, Y0 + y, ZW + depth, pick(WALLG, hash(x, y, 37))); } } }
for (const cx of [0, 36, -36]) frameRect(cx - 13, cx + 13, -17, 8, 2);
for (const s of [-1, 1]) { const a = Math.min(s * 14, s * 22), b = Math.max(s * 14, s * 22); frameRect(a, b, 0, 8, 1); frameRect(a, b, -14, -6, 1); }
function bell(cx, cy, r0, r1, len, big) { const z0 = big ? ZW + 2 : ZW + 1;
  for (let k = 0; k <= len; k++) { const z = z0 - k, r = r0 + (r1 - r0) * Math.pow(k / len, 1.6);
    for (let dx = -r1 - 2; dx <= r1 + 2; dx++) for (let dy = -r1 - 2; dy <= r1 + 2; dy++) {
      const rho = Math.sqrt(dx*dx + dy*dy), x = cx + dx, y = Y0 + cy + dy;
      if (k === len && rho > r + 0.75 && rho <= r + 1.6) { set(x, y, z, 'stone'); continue; }
      if (rho > r + 0.75) continue;
      if (rho > r - 0.75) { set(x, y, z, (k === len || k === 2 || (big && k === 6)) ? 'polished_deepslate' : (hash(dx, dy, k) < 0.8 ? 'smooth_stone' : 'polished_andesite')); continue; }
      if (big && rho > r - 1.75) { set(x, y, z, 'packed_ice'); continue; }
      if (k === 0) { if (rho <= 2.5) { set(x, y, z, 'air'); set(x, y, z + 1, 'air'); set(x, y, z + 2, 'sea_lantern'); } else if (rho <= (big ? 4.5 : 1.5)) set(x, y, z, 'sea_lantern'); else set(x, y, z, 'light_blue_concrete'); }
      else set(x, y, z, 'air'); } } }
for (const b of BELLS) bell(b[0], b[1], b[2], b[3], b[4], b[5]);
function inHousing(x, y) { for (const cx of [0, 36, -36]) if (Math.abs(x - cx) <= 13 && y >= -17 && y <= 8) return true; if (Math.abs(x) >= 14 && Math.abs(x) <= 22 && ((y >= 0 && y <= 8) || (y >= -14 && y <= -6))) return true; return false; }
for (const px of [-52, 52, -57, 57, -62, 62, -68, 68, -74, 74]) for (let y = -26; y <= 12; y++) if (faceCell(px, y) && !inHousing(px, y)) set(px, Y0 + y, ZW - 1, hash(px, y, 33) < 0.85 ? 'polished_deepslate' : 'gray_concrete');
for (let x = -48; x <= 48; x++) for (const y of [-20, -22]) if (faceCell(x, y) && !inHousing(x, y)) set(x, Y0 + y, ZW - 1, 'polished_deepslate');
for (let x = -78; x <= 78; x++) for (let y = -26; y <= 12; y++) if (faceCell(x, y) && !inHousing(x, y) && hash(x, y, 34) < 0.15) set(x, Y0 + y, ZW - 1, pick(['gray_concrete','deepslate_tiles','chiseled_deepslate','polished_basalt','cyan_terracotta'], hash(x, y, 35)));
for (let x = -78; x <= 78; x++) { const g = topCells(roofTop(x, 300)).tf - 1; if (g >= lipBot(x) + 1) set(x, Y0 + g, zOf(300), 'gray_concrete'); }
for (let x = -52; x <= 52; x += 2) { const top = topCells(ssTop(x, 293)).tf, base = topCells(roofTop(x, 294)).free; for (let y = base + 2; y <= top - 1; y += 3) if (hash(x, y, 71) < 0.75) set(x, Y0 + y, zOf(293), 'black_concrete'); }
const GS = ['gray_concrete','polished_deepslate_slab[type=bottom]','deepslate_tiles','polished_andesite_slab[type=bottom]','cyan_terracotta','stone'];
for (let x = -52; x <= 52; x++) { const c = topCells(roofTop(x, 294)); if (c.ts !== null) set(x, Y0 + c.ts, zOf(294), plate(x, zOf(294), 1)); if (hash(x, 5, 72) < 0.6) set(x, Y0 + c.free, zOf(294), pick(GS, hash(x, 6, 72))); }
for (let d = 262; d <= 293; d++) for (const s of [-1, 1]) { const xw = Math.floor(lerp(N1.hw, d)) + 1; const c = topCells(roofTop(xw, d)); if (hash(d, s, 73) < 0.6) { if (c.ts !== null) set(s * xw, Y0 + c.ts, zOf(d), plate(xw, zOf(d), 1)); set(s * xw, Y0 + c.free, zOf(d), pick(GS, hash(d, s, 74))); } }
// tip restore: the outermost three (trench) columns keep the natural hull top
for (let d = 262; d <= 300; d++) { const z = zOf(d), xi = Math.floor(w(d));
  for (const s of [-1, 1]) for (let ax = xi - 2; ax <= xi; ax++) { const x = s * ax; const c = topCells(hullTop(x, d)), p = plate(x, z, 1);
    fill(x, Y0 + 2, z, x, Y0 + c.tf, z, p); fill(x, Y0 + c.free, z, x, Y0 + 34, z, 'air'); if (c.ts !== null) set(x, Y0 + c.ts, z, SLAB[p] + '[type=bottom]'); } }

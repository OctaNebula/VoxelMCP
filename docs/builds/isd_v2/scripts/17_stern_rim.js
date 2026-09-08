// isd_v2 final touch: lengthen the big bells to 14 (exits at d 308) and extrude the hexagonal stern rim aft as a CHEVRON in plan:
// roof lip (3 layers), floor lip (2 layers) and the thin tip columns run from d 301 to dEnd(x) = 302 + 12*(1-|x|/85),
// i.e. the rim reaches d 314 at the centreline (covering the middle bell in plan) and d 302 at the tips. Engines stay back.
const L = 300, ZS = 50, Y0 = 30, HW = 85, RID = 14, KEEL = 18, EDGE = 4;
const w = d => HW*d/L, R = d => RID*d/L, K = d => KEEL*d/L, E = d => Math.min(EDGE, R(d)*0.55), zOf = d => ZS + L - d;
function hash(a, b, c) { const s = Math.sin(a * 12.9898 + b * 78.233 + c * 37.719) * 43758.5453; return s - Math.floor(s); }
const PLATE = []; function addP(n, k) { for (let i = 0; i < k; i++) PLATE.push(n); }
addP('smooth_stone', 33); addP('polished_andesite', 8); addP('clay', 6); addP('polished_diorite', 3);
const SLAB = { smooth_stone: 'smooth_stone_slab', polished_andesite: 'polished_andesite_slab', clay: 'smooth_stone_slab', polished_diorite: 'polished_diorite_slab' };
function plate(x, z, face) { const px = Math.floor(Math.abs(x) / 4); const pz = Math.floor((z + (px % 3) * 5) / 14); return PLATE[Math.floor(hash(px, pz, face) * PLATE.length)]; }
function hullTop(x, d) { x = Math.abs(x); const wd = w(d), Ed = E(d), Rd = R(d); const f = wd > 0 ? x / wd : 0; return Ed + (Rd - Ed) * (1 - f); }
function hullBot(x, d) { x = Math.abs(x); const wd = w(d), Ed = E(d), Kd = K(d); const f = wd > 0 ? x / wd : 0; return -Ed - (Kd - Ed) * (1 - f); }
function topCells(t) { const yt = Math.floor(t), gt = t - yt; const tf = gt >= 0.75 ? yt : yt - 1; const ts = (gt >= 0.25 && gt < 0.75) ? yt : null; return { tf, ts, free: ts !== null ? ts + 1 : tf + 1 }; }
function botCells(b) { const yb = Math.floor(b), gb = b - yb; const bf = gb <= 0.25 ? yb : yb + 1; const bs = (gb > 0.25 && gb < 0.75) ? yb : null; return { bf, bs, free: bs !== null ? bs - 1 : bf - 1 }; }
function roofTop(x, d) { const ht = hullTop(x, d); if (d < 262) return ht; const crown = 13 - Math.max(0, Math.abs(x) - 30) * 0.2; const k = Math.min(1, (d - 262) / 18); return Math.max(ht, ht + (crown - ht) * k); }
function newBot(x, d) { const hb = hullBot(x, d); if (d < 230) return hb; const t = Math.min(1, (d - 230) / 55); const keel = hullBot(0, d) + (-26 - hullBot(0, d)) * t; const flat = 10 * t; const ax = Math.abs(x), wd = w(d);
  const b = ax <= flat ? keel : keel + (-E(d) - keel) * (ax - flat) / (wd - flat); return Math.min(hb, b); }
const xi = Math.floor(w(300));
const dEnd = x => 302 + Math.round(12 * (1 - Math.abs(x) / 85));
for (let x = -xi; x <= xi; x++) { const ax = Math.abs(x), rt = topCells(roofTop(x, 300)), bc = botCells(newBot(x, 300));
  for (let d = 301; d <= dEnd(x); d++) { const z = zOf(d), p = plate(x, z, 1), pb = plate(x, z, 2);
    if (ax >= xi - 2) { fill(x, Y0 + 2, z, x, Y0 + rt.tf, z, p); if (rt.ts !== null) set(x, Y0 + rt.ts, z, SLAB[p] + '[type=bottom]'); fill(x, Y0 + bc.bf, z, x, Y0 - 2, z, pb); continue; }
    if (ax >= 79) { fill(x, Y0 + bc.bf, z, x, Y0 + rt.tf, z, p); set(x, Y0 + bc.bf, z, pb); }
    else { fill(x, Y0 + rt.tf - 2, z, x, Y0 + rt.tf, z, p); fill(x, Y0 + bc.bf, z, x, Y0 + bc.bf + 1, z, pb); }
    if (rt.ts !== null) set(x, Y0 + rt.ts, z, SLAB[p] + '[type=bottom]');
    if (bc.bs !== null) set(x, Y0 + bc.bs, z, SLAB[pb] + '[type=top]');
  } }
for (let x = -78; x <= 78; x++) { const g = topCells(roofTop(x, 300)).tf - 1; set(x, Y0 + g, zOf(dEnd(x)), 'gray_concrete'); }
const ZW = zOf(296);
function bell(cx, cy, r0, r1, len, big) { const z0 = big ? ZW + 2 : ZW + 1;
  for (let k = 0; k <= len; k++) { const z = z0 - k, r = r0 + (r1 - r0) * Math.pow(k / len, 1.6);
    for (let dx = -r1 - 2; dx <= r1 + 2; dx++) for (let dy = -r1 - 2; dy <= r1 + 2; dy++) {
      const rho = Math.sqrt(dx*dx + dy*dy), x = cx + dx, y = Y0 + cy + dy;
      if (k === len && rho > r + 0.75 && rho <= r + 1.6) { set(x, y, z, 'stone'); continue; }
      if (rho > r + 0.75) continue;
      if (rho > r - 0.75) { set(x, y, z, (k === len || k === 3 || k === 8) ? 'polished_deepslate' : (hash(dx, dy, k) < 0.8 ? 'smooth_stone' : 'polished_andesite')); continue; }
      if (big && rho > r - 1.75) { set(x, y, z, 'packed_ice'); continue; }
      if (k === 0) { if (rho <= 2.5) { set(x, y, z, 'air'); set(x, y, z + 1, 'air'); set(x, y, z + 2, 'sea_lantern'); } else if (rho <= 4.5) set(x, y, z, 'sea_lantern'); else set(x, y, z, 'light_blue_concrete'); }
      else set(x, y, z, 'air'); } } }
for (const cx of [0, 36, -36]) {
  for (let z = 40; z <= 55; z++) for (let dx = -13; dx <= 13; dx++) for (let dy = -13; dy <= 13; dy++) if (Math.sqrt(dx*dx + dy*dy) <= 12.9) set(cx + dx, Y0 - 4 + dy, z, 'air');
  bell(cx, -4, 7.5, 11, 14, true);
}

// ===== detail B: superstructure city, terrace walls, tower windows, domes =====
const occ = {};
const CITY = ['smooth_stone','smooth_stone','polished_andesite','clay','gray_concrete','stone'];
const DARK = ['gray_concrete','polished_deepslate','deepslate_tiles','cyan_terracotta'];
function key(x, d) { return x + ',' + d; }
for (const td of [180, 200, 220, 240]) { const tx = Math.round(lerp(T1.hw, td) - 5); for (let x = tx - 6; x <= tx + 6; x++) for (let d = td - 3; d <= td + 3; d++) { occ[key(x, d)] = 1; occ[key(-x, d)] = 1; } }
let placed = 0, cells = 0;
function tryBox(s, d0, x0, bw, bl, bh, blk, inner, outer, dTo) {
  for (let x = x0; x < x0 + bw; x++) for (let d = d0; d < d0 + bl; d++) {
    if (d > dTo) return false;
    if (x < inner(d) + 1.5 || x > outer(d) - 1.5) return false;
    if (occ[key(s * x, d)]) return false;
  }
  for (let x = x0; x < x0 + bw; x++) for (let d = d0; d < d0 + bl; d++) { occ[key(s * x, d)] = 1; onTop(s * x, d, blk, bh); cells++; }
  if (hash(d0, x0, 51) < 0.6) { const c = topCells(topAt(s * x0, d0)); set(s * x0, Y0 + c.free + bh, zOf(d0), pick(DARK, hash(d0, x0, 52))); }
  if (bh >= 2 && hash(d0, x0, 53) < 0.5) { const c = topCells(topAt(s * (x0 + bw - 1), d0 + bl - 1)); set(s * (x0 + bw - 1), Y0 + c.free + bh, zOf(d0 + bl - 1), 'polished_deepslate_slab[type=bottom]'); }
  placed++; return true;
}
function shelf(dFrom, dTo, inner, outer, attempts, wMax, lMax, hMax, seed) {
  for (let i = 0; i < attempts; i++) {
    const s = (i % 2) ? 1 : -1;
    const d0 = dFrom + Math.floor(hash(i, seed, 1) * (dTo - dFrom));
    const inn = inner(d0), out = outer(d0);
    if (out - inn < 5) continue;
    const bw = 2 + Math.floor(hash(i, seed, 2) * (wMax - 1));
    const bl = 2 + Math.floor(hash(i, seed, 3) * (lMax - 1));
    const bh = 1 + Math.floor(hash(i, seed, 4) * hMax);
    const x0 = Math.ceil(inn + 1.5) + Math.floor(hash(i, seed, 5) * Math.max(1, out - inn - bw - 2));
    tryBox(s, d0, x0, bw, bl, bh, pick(CITY, hash(i, seed, 6)), inner, outer, dTo);
  }
}
const hw1 = d => lerp(T1.hw, d), hw2 = d => lerp(T2.hw, d), hw3 = d => lerp(T3.hw, d);
shelf(136, 298, d => (d >= 170 && d <= 285) ? hw2(d) : -1.5, d => hw1(d), 1400, 4, 9, 3, 61);
shelf(176, 284, d => (d >= 215 && d <= 275) ? hw3(d) : -1.5, d => hw2(d), 600, 3, 7, 3, 62);
shelf(220, 274, d => (d >= 245 && d <= 263) ? 11 : -1.5, d => hw3(d), 250, 3, 5, 2, 63);
log('boxes', placed, 'cells', cells);

// ---- terrace walls: recessed windows + protrusions ----
function wallSide(d, s, wallXf, baseTop, wallTop, seed) {
  const wx = Math.floor(wallXf), z = zOf(d);
  const yLo = topCells(baseTop).free, yHi = topCells(wallTop).tf;
  for (let y = yLo; y <= yHi; y++) {
    const r = hash(d, y, seed + s);
    if (r < 0.18) set(s * wx, Y0 + y, z, 'black_concrete');
    else if (r < 0.30) set(s * (wx + 1), Y0 + y, z, pick(DARK, hash(d, y, seed + 7)));
    else if (r < 0.36) set(s * (wx + 1), Y0 + y, z, 'polished_andesite_slab[type=bottom]');
  }
}
for (let d = 171; d <= 285; d++) for (const s of [-1, 1]) wallSide(d, s, hw2(d), R(d) + 4, R(d) + 10, 64);
for (let d = 216; d <= 275; d++) for (const s of [-1, 1]) wallSide(d, s, hw3(d), R(d) + 10, R(d) + 14, 65);
for (let d = 245; d <= 263; d++) for (const s of [-1, 1]) wallSide(d, s, 11, R(d) + 14, 30, 66);
function wallRear(dWall, xHalf, baseTopFn, wallTopFn, seed) {
  const z = zOf(dWall + 1);
  for (let x = -xHalf; x <= xHalf; x++) {
    const yLo = topCells(baseTopFn(x)).free, yHi = topCells(wallTopFn(x)).tf;
    for (let y = yLo; y <= yHi; y++) {
      const r = hash(x, y, seed);
      if (r < 0.2) set(x, Y0 + y, zOf(dWall), 'black_concrete');
      else if (r < 0.32) set(x, Y0 + y, z, pick(DARK, hash(x, y, seed + 1)));
    }
  }
}
wallRear(285, 28, x => topAt(x, 286), x => topAt(x, 285), 71);
wallRear(275, 16, x => topAt(x, 276), x => topAt(x, 275), 72);
wallRear(263, 11, x => topAt(x, 264), x => 30, 73);

// ---- tower neck: window rows, vertical grooves ----
for (const y of [33, 37, 41, 45]) {
  for (let x = -7; x <= 7; x += 2) { set(x, Y0 + y, zOf(247), 'black_concrete'); set(x, Y0 + y, zOf(261), 'black_concrete'); }
  for (let d = 249; d <= 259; d += 2) { set(9, Y0 + y, zOf(d), 'black_concrete'); set(-9, Y0 + y, zOf(d), 'black_concrete'); }
}
for (let y = 30; y <= 47; y++) { set(9, Y0 + y, zOf(254), 'gray_concrete'); set(-9, Y0 + y, zOf(254), 'gray_concrete'); set(-4, Y0 + y, zOf(247), 'gray_concrete'); set(4, Y0 + y, zOf(247), 'gray_concrete'); }
// ---- bridge module: chin window row, side windows ----
for (let x = -16; x <= 16; x += 2) set(x, Y0 + 49, zOf(247), 'black_concrete');
for (let d = 248; d <= 262; d += 2) { set(19, Y0 + 53, zOf(d), 'black_concrete'); set(-19, Y0 + 53, zOf(d), 'black_concrete'); }
// ---- domes: lower them so they sit as hemispheres, seam rings, mast ----
box(-19, Y0 + 55, zOf(259), 19, Y0 + 66, zOf(249), 'air');
sphere(-14, Y0 + 57, zOf(254), 5, '75%smooth_stone,25%polished_andesite');
sphere(14, Y0 + 57, zOf(254), 5, '75%smooth_stone,25%polished_andesite');
for (const cx of [-14, 14]) for (let dx = -6; dx <= 6; dx++) for (let dz = -6; dz <= 6; dz++) { const rho = Math.sqrt(dx*dx + dz*dz); if (rho > 4.7 && rho <= 5.9) set(cx + dx, Y0 + 55, zOf(254) + dz, 'polished_deepslate_slab[type=bottom]'); }
box(0, Y0 + 55, zOf(258), 0, Y0 + 66, zOf(258), 'polished_andesite');
box(-1, Y0 + 63, zOf(259), 1, Y0 + 63, zOf(257), 'gray_concrete');
set(0, Y0 + 67, zOf(258), 'lightning_rod');
// ---- turrets: longer barrels, cap ----
for (const dd of [180, 200, 220, 240]) { const tx = Math.round(lerp(T1.hw, dd) - 5), ty = Math.ceil(R(dd) + 4), z = zOf(dd); for (const s of [-1, 1]) { const cx = s * tx; set(cx, Y0 + ty + 3, z, 'polished_deepslate_slab[type=bottom]'); box(cx + s*2, Y0+ty+2, z-1, cx + s*5, Y0+ty+2, z-1, 'polished_deepslate'); box(cx + s*2, Y0+ty+2, z+1, cx + s*5, Y0+ty+2, z+1, 'polished_deepslate'); } }
log('city ops', count());
'B done'

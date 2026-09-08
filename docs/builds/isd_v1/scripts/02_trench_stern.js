// ===== detail A: trench greebles, stern face, engine surroundings =====
const TG = ['polished_deepslate','deepslate_tiles','gray_concrete','deepslate_bricks','cyan_terracotta','polished_basalt','gray_wool','chiseled_deepslate'];
let n = 0;
for (let d = 75; d <= 300; d++) {
  const z = zOf(d), xi = Math.floor(w(d));
  const band = d >= 120 ? [-1, 1] : [0, 0];
  const wallX = d >= 120 ? xi - 3 : xi - 2;
  const depth = xi - wallX;
  for (const s of [-1, 1]) {
    if (d >= 120) {  // dark trench ceiling and floor (not the outermost lip cell)
      for (let x = wallX + 1; x <= xi - 1; x++) { set(s * x, Y0 + band[1] + 1, z, 'gray_concrete'); set(s * x, Y0 + band[0] - 1, z, 'polished_deepslate'); }
    }
    if (d >= 120 && d % 12 === 0) {   // bulkhead rib across the trench
      for (let x = wallX + 1; x <= xi; x++) for (let y = band[0]; y <= band[1]; y++) { set(s * x, Y0 + y, z, 'polished_deepslate'); n++; }
      continue;
    }
    const r = hash(d, s, 11);
    if (r < 0.6) {
      const y = band[0] + Math.floor(hash(d, s, 12) * (band[1] - band[0] + 1));
      set(s * (wallX + 1), Y0 + y, z, pick(TG, hash(d, s, 13))); n++;
      if (depth === 3 && hash(d, s, 14) < 0.35) { set(s * (wallX + 2), Y0 + y, z, pick(TG, hash(d, s, 15))); n++; }
    }
    if (d >= 120 && hash(d, s, 16) < 0.3) { set(s * (wallX + 1 + Math.floor(hash(d, s, 17) * depth)), Y0 + band[0], z, 'polished_deepslate_slab[type=bottom]'); n++; }
    if (d >= 120 && hash(d, s, 18) < 0.3) { set(s * (wallX + 1 + Math.floor(hash(d, s, 19) * depth)), Y0 + band[1], z, 'deepslate_tile_slab[type=top]'); n++; }
    if (d >= 120 && hash(d, s, 20) < 0.10) { set(s * (wallX + 2), Y0 + band[0], z, 'iron_bars'); n++; }
  }
}
log('trench greebles', n);

// ---- stern face: per-cell dark plating, nozzle housings, protruding greebles, pipes ----
const NOZ = [[0,-1,12],[27,-1,12],[-27,-1,12],[47,-1,5],[-47,-1,5],[59,-1,5],[-59,-1,5]];
function inNozzle(x, y, pad) { for (const q of NOZ) { const dx = x - q[0], dy = y - q[1]; if (dx*dx + dy*dy <= (q[2] + pad) * (q[2] + pad)) return true; } return false; }
const SF = ['gray_concrete','gray_concrete','polished_deepslate','deepslate_tiles','stone','polished_andesite','cyan_terracotta','deepslate_bricks','gray_wool'];
const GRE = ['polished_deepslate','gray_concrete','deepslate_tiles','chiseled_deepslate','polished_basalt'];
const xi300 = Math.floor(w(300));
const faceCells = {};
let m = 0;
for (let x = -xi300; x <= xi300; x++) {
  const tc = topCells(topAt(x, 300)), bc = botCells(botAt(x, 300));
  for (let y = bc.bf; y <= tc.tf; y++) {
    if (Math.abs(x) >= xi300 - 2 && y >= -1 && y <= 1) continue;
    if (inNozzle(x, y, 1)) continue;
    faceCells[x + ',' + y] = 1;
    if (inNozzle(x, y, 3)) { set(x, Y0 + y, ZS, hash(x, y, 24) < 0.7 ? 'deepslate_tiles' : 'polished_deepslate'); m++; continue; }
    set(x, Y0 + y, ZS, pick(SF, hash(x, y, 21))); m++;
    if (hash(x, y, 22) < 0.12) { set(x, Y0 + y, ZS - 1, pick(GRE, hash(x, y, 23))); m++; }
  }
}
function pipe(y, x0, x1) { for (let x = x0; x <= x1; x++) if (faceCells[x + ',' + y] && !inNozzle(x, y, 2)) { set(x, Y0 + y, ZS - 1, 'polished_deepslate'); m++; } }
pipe(12, -46, 46); pipe(13, -30, 30); pipe(-15, -24, 24); pipe(-16, -12, 12);
for (const x of [-13, 13, -40, 40, -53, 53]) for (let y = -12; y <= 11; y++) if (faceCells[x + ',' + y] && !inNozzle(x, y, 1)) { set(x, Y0 + y, ZS - 1, 'gray_concrete'); m++; }
// engine rim detail: 8 studs around each large nozzle rim
for (const q of NOZ) { if (q[2] < 10) continue; for (let a = 0; a < 8; a++) { const ang = a * Math.PI / 4; const x = Math.round(q[0] + (q[2] + 1) * Math.cos(ang)), y = Math.round(q[1] + (q[2] + 1) * Math.sin(ang)); set(x, Y0 + y, ZS - 3, 'polished_deepslate'); m++; } }
log('stern ops', m);
'A done'

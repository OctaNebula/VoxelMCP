// ===== detail C: hull panel lines, raised panels, hull greebles, reactor bulb, ventral pods =====
const LINE = 'stone';
let ops = 0;
function plainTop(x, d) { return inHull(x, d) && topAt(x, d) <= hullTop(x, d) + 0.01 && Math.abs(x) <= w(d) - 4; }
function plainBot(x, d) { return inHull(x, d) && Math.abs(x) <= w(d) - 4 && !(Math.abs(x) <= 11 && d >= 124 && d <= 156); }
function lineTop(x, d) { if (!plainTop(x, d)) return; const c = topCells(topAt(x, d)), z = zOf(d); if (c.ts !== null) set(x, Y0 + c.ts, z, 'stone_slab[type=bottom]'); else set(x, Y0 + c.tf, z, LINE); ops++; }
function lineBot(x, d) { if (!plainBot(x, d)) return; const c = botCells(botAt(x, d)), z = zOf(d); if (c.bs !== null) set(x, Y0 + c.bs, z, 'stone_slab[type=top]'); else set(x, Y0 + c.bf, z, LINE); ops++; }
for (const k of [0.30, 0.55, 0.80]) for (let d = 30; d <= 300; d++) { const x = Math.round(k * w(d)); lineTop(x, d); lineTop(-x, d); lineBot(x, d); lineBot(-x, d); }
for (let i = 0; i < 30; i++) { const k = 0.1 + hash(i, 1, 81) * 0.8, d0 = 40 + Math.floor(hash(i, 2, 81) * 230), len = 15 + Math.floor(hash(i, 3, 81) * 40); const s = i % 2 ? 1 : -1; for (let d = d0; d < d0 + len && d <= 300; d++) { const x = s * Math.round(k * w(d)); if (i % 3 === 0) lineBot(x, d); else lineTop(x, d); } }
for (const d of [48, 84, 118, 152, 186, 222, 256, 288]) { const xi = Math.floor(w(d)); for (let x = -xi; x <= xi; x++) { lineTop(x, d); lineBot(x, d); } }
for (let i = 0; i < 24; i++) { const d = 40 + Math.floor(hash(i, 4, 82) * 255), len = 6 + Math.floor(hash(i, 5, 82) * 20); const s = i % 2 ? 1 : -1; const xi = Math.floor(w(d)) - 4; for (let x = xi - len; x <= xi; x++) { if (i % 3 === 0) lineBot(s * x, d); else lineTop(s * x, d); } }
log('line cells', ops);
let rp = 0;
for (let i = 0; i < 70; i++) {
  const s = i % 2 ? 1 : -1;
  const d0 = 40 + Math.floor(hash(i, 1, 91) * 250), bl = 8 + Math.floor(hash(i, 2, 91) * 18);
  const kx = 0.08 + hash(i, 3, 91) * 0.78, bw = 3 + Math.floor(hash(i, 4, 91) * 5);
  const x0 = Math.round(kx * w(d0));
  const lower = (i % 4 === 3);
  for (let d = d0; d < d0 + bl && d <= 300; d++) for (let x = x0; x < x0 + bw; x++) {
    const xx = s * x, z = zOf(d);
    if (lower) { if (!plainBot(xx, d)) continue; const c = botCells(botAt(xx, d)), p = plate(xx, z, 2); if (c.bs !== null) set(xx, Y0 + c.bs, z, p); else set(xx, Y0 + c.bf - 1, z, SLAB[p] + '[type=top]'); }
    else { if (!plainTop(xx, d)) continue; const c = topCells(topAt(xx, d)), p = plate(xx, z, 1); if (c.ts !== null) set(xx, Y0 + c.ts, z, p); else set(xx, Y0 + c.tf + 1, z, SLAB[p] + '[type=bottom]'); }
    rp++;
  }
}
log('raised panel cells', rp);
const HG = ['gray_concrete','polished_deepslate','polished_andesite','stone','deepslate_tiles','cyan_terracotta'];
const LG = ['polished_andesite','stone','smooth_stone','clay','polished_andesite','stone'];
let hg = 0;
function topGreeble(x, d, blk, kind) {
  const z = zOf(d);
  if (kind < 0.35) onTop(x, d, blk, 1);
  else if (kind < 0.8) { const c = topCells(topAt(x, d)); if (c.ts !== null) set(x, Y0 + c.ts, z, plate(x, z, 1)); set(x, Y0 + c.free, z, SLAB[blk] + '[type=bottom]'); }
  else if (kind < 0.93) { onTop(x, d, blk, 1); if (plainTop(x, d + 1)) onTop(x, d + 1, blk, 1); if (plainTop(x, d + 2)) onTop(x, d + 2, blk, 1); }
  else onTop(x, d, blk, 2);
  hg++;
}
// cluster of dark machinery along the superstructure base
for (let i = 0; i < 520; i++) {
  const s = i % 2 ? 1 : -1;
  const d = 128 + Math.floor(hash(i, 5, 41) * 172);
  const x = s * Math.round(lerp(T1.hw, d) + 3 + hash(i, 7, 41) * 8);
  if (!plainTop(x, d)) continue;
  topGreeble(x, d, pick(HG, hash(i, 8, 41)), hash(i, 9, 41));
}
// sparse light fittings on the open hull
for (let i = 0; i < 140; i++) {
  const s = i % 2 ? 1 : -1;
  const d = 60 + Math.floor(hash(i, 5, 45) * 240);
  const x = s * Math.round(hash(i, 7, 45) * (w(d) - 6));
  if (!plainTop(x, d)) continue;
  topGreeble(x, d, pick(LG, hash(i, 8, 45)), Math.min(0.92, hash(i, 9, 45)));
}
log('upper greebles', hg);
let lg = 0;
function botGreeble(x, d, blk, kind) {
  const z = zOf(d);
  if (kind < 0.4) underBot(x, d, blk, 1);
  else if (kind < 0.85) { const c = botCells(botAt(x, d)); if (c.bs !== null) set(x, Y0 + c.bs, z, plate(x, z, 2)); set(x, Y0 + c.free, z, SLAB[blk] + '[type=top]'); }
  else underBot(x, d, blk, 2);
  lg++;
}
for (let i = 0; i < 260; i++) {
  const s = i % 2 ? 1 : -1;
  const d = 84 + Math.floor(hash(i, 5, 43) * 138);
  const x = s * Math.round(lerp(HB, d) + 1 + hash(i, 7, 43) * 7);
  if (!plainBot(x, d)) continue;
  botGreeble(x, d, pick(HG, hash(i, 8, 43)), hash(i, 9, 43));
}
for (let i = 0; i < 120; i++) {
  const s = i % 2 ? 1 : -1;
  const d = 60 + Math.floor(hash(i, 5, 47) * 240);
  const x = s * Math.round(hash(i, 7, 47) * (w(d) - 6));
  if (!plainBot(x, d)) continue;
  botGreeble(x, d, pick(LG, hash(i, 8, 47)), Math.min(0.84, hash(i, 9, 47)));
}
log('lower greebles', lg);
// reactor bulb under the aft hull
sphere(0, Y0 - 10, zOf(235), 12, '75%smooth_stone,25%polished_andesite');
for (let dx = -13; dx <= 13; dx++) for (let dz = -13; dz <= 13; dz++) { const rho = Math.sqrt(dx*dx + dz*dz); if (rho <= 11.5 || rho > 13) continue; const d = 235 - dz; if (!plainBot(dx, d)) continue; underBot(dx, d, 'gray_concrete', 1); }
// two ventral pods aft
for (const s of [-1, 1]) for (let d = 255; d <= 280; d++) for (let x = 26; x <= 34; x++) if (plainBot(s * x, d)) underBot(s * x, d, hash(x, d, 44) < 0.8 ? 'smooth_stone' : 'polished_andesite', 2);

// ---- stern face: darker recolor (keeps the protruding greebles at z = ZS-1) ----
const NOZ = [[0,-1,12],[27,-1,12],[-27,-1,12],[47,-1,5],[-47,-1,5],[59,-1,5],[-59,-1,5]];
function inNozzle(x, y, pad) { for (const q of NOZ) { const dx = x - q[0], dy = y - q[1]; if (dx*dx + dy*dy <= (q[2] + pad) * (q[2] + pad)) return true; } return false; }
const SF2 = ['gray_concrete','gray_concrete','gray_concrete','polished_deepslate','deepslate_tiles','deepslate_bricks','cyan_terracotta','gray_wool','stone'];
const xi300 = Math.floor(w(300));
for (let x = -xi300; x <= xi300; x++) {
  const tc = topCells(topAt(x, 300)), bc = botCells(botAt(x, 300));
  for (let y = bc.bf; y <= tc.tf; y++) {
    if (Math.abs(x) >= xi300 - 2 && y >= -1 && y <= 1) continue;
    if (inNozzle(x, y, 3)) continue;
    set(x, Y0 + y, ZS, pick(SF2, hash(x, y, 25)));
  }
}
log('total ops', count());
'C2 done'

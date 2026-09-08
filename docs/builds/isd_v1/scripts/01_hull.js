// ===== ISD v1 : main hull, trench, bulge, hangar, superstructure, tower, engines =====
const L = 300, ZS = 50, Y0 = 30;
const HW = 85, RID = 14, KEEL = 18, EDGE = 4;
const w = d => HW * d / L;
const R = d => RID * d / L;
const K = d => KEEL * d / L;
const E = d => Math.min(EDGE, R(d) * 0.55);
const zOf = d => ZS + L - d;

function lerp(pts, d) {
  if (d <= pts[0][0]) return pts[0][1];
  for (let i = 1; i < pts.length; i++) {
    if (d <= pts[i][0]) { const a = pts[i-1], b = pts[i]; return a[1] + (b[1]-a[1]) * (d-a[0]) / (b[0]-a[0]); }
  }
  return pts[pts.length-1][1];
}
function box(x0,y0,z0,x1,y1,z1,p){ fill(Math.min(x0,x1),Math.min(y0,y1),Math.min(z0,z1),Math.max(x0,x1),Math.max(y0,y1),Math.max(z0,z1),p); }

// ---- plating palette (per panel, mirrored across x=0) ----
const PLATE = [];
function addP(n, k) { for (let i = 0; i < k; i++) PLATE.push(n); }
addP('smooth_stone', 33); addP('polished_andesite', 8); addP('clay', 6); addP('polished_diorite', 3);
const SLAB = { smooth_stone: 'smooth_stone_slab', polished_andesite: 'polished_andesite_slab', clay: 'smooth_stone_slab', light_gray_concrete: 'smooth_stone_slab',
  stone: 'stone_slab', polished_diorite: 'polished_diorite_slab', gray_concrete: 'polished_deepslate_slab', sea_lantern: 'polished_deepslate_slab' };
function hash(a, b, c) { const s = Math.sin(a * 12.9898 + b * 78.233 + c * 37.719) * 43758.5453; return s - Math.floor(s); }
function plate(x, z, face) {
  const px = Math.floor(Math.abs(x) / 4);
  const pz = Math.floor((z + (px % 3) * 5) / 14);
  return PLATE[Math.floor(hash(px, pz, face) * PLATE.length)];
}

// ---- one vertical column of hull between real heights bot..top (relative to Y0) ----
function col(x, z, bot, top, tp, bp, cut, dark) {
  if (top - bot < 0.35) return;
  const yt = Math.floor(top), gt = top - yt;
  const yb = Math.floor(bot), gb = bot - yb;
  const tf = gt >= 0.75 ? yt : yt - 1, ts = (gt >= 0.25 && gt < 0.75) ? yt : null;
  const bf = gb <= 0.25 ? yb : yb + 1, bs = (gb > 0.25 && gb < 0.75) ? yb : null;
  if (bf > tf) {
    if (ts !== null && bs !== null && ts === bs + 1) {
      set(x, Y0 + ts, z, SLAB[tp] + '[type=bottom]'); set(x, Y0 + bs, z, SLAB[bp] + '[type=top]');
    } else set(x, Y0 + Math.floor((top + bot) / 2), z, tp);
    return;
  }
  if (cut && cut[0] <= tf && cut[1] >= bf) {
    if (bf <= cut[0] - 1) fill(x, Y0 + bf, z, x, Y0 + cut[0] - 1, z, bp);
    if (cut[1] + 1 <= tf) fill(x, Y0 + cut[1] + 1, z, x, Y0 + tf, z, tp);
  } else {
    fill(x, Y0 + bf, z, x, Y0 + tf, z, tp);
    if (bf < tf) set(x, Y0 + bf, z, bp);
  }
  if (dark && Math.max(bf, dark[0]) <= Math.min(tf, dark[1])) fill(x, Y0 + Math.max(bf, dark[0]), z, x, Y0 + Math.min(tf, dark[1]), z, 'gray_concrete');
  if (ts !== null) set(x, Y0 + ts, z, SLAB[tp] + '[type=bottom]');
  if (bs !== null) set(x, Y0 + bs, z, SLAB[bp] + '[type=top]');
}

// ---- superstructure terraces: top = ridge + h, sides 2:1 ----
const T1 = { d0: 130, d1: 300, h: 4,  hw: [[130, 2], [190, 14], [205, 30], [270, 44], [300, 44]] };
const T2 = { d0: 170, d1: 285, h: 10, vert: true, hw: [[170, 2], [205, 12], [225, 22], [270, 28], [285, 28]] };
const T3 = { d0: 215, d1: 275, h: 14, vert: true, hw: [[215, 4], [245, 16], [275, 16]] };
const TERR = [T1, T2, T3];
const HB = [[88, 8], [130, 16], [195, 17], [218, 10]];   // bulge half-width
const BD = [[88, 0], [96, 7], [208, 7], [218, 0]];      // bulge depth below keel

for (let d = 0; d <= L; d++) {
  const z = zOf(d);
  const wd = w(d), Rd = R(d), Kd = K(d), Ed = E(d);
  const xi = Math.floor(wd);
  let trench = null, cutFrom = 1e9, wallX = -1;
  if (d >= 120) { trench = [-1, 1]; cutFrom = xi - 2; wallX = xi - 3; }
  else if (d >= 75) { trench = [0, 0]; cutFrom = xi - 1; wallX = xi - 2; }
  for (let x = 0; x <= xi; x++) {
    const f = wd > 0 ? x / wd : 0;
    let top = Ed + (Rd - Ed) * (1 - f);
    let bot = -Ed - (Kd - Ed) * (1 - f);
    let tp = plate(x, z, 1), bp = plate(x, z, 2);
    if (d === 300) { tp = bp = ['gray_concrete','polished_deepslate','stone','polished_andesite'][Math.floor(hash(x, 7, 3) * 4)]; }
    if (d >= 88 && d <= 218) {
      const hb = lerp(HB, d), dep = lerp(BD, d);
      if (x <= hb) { const bb = -Kd - dep + 2 * Math.max(0, x - (hb - 6)); if (bb < bot) bot = bb; }
    }
    let dark = null;
    if (d >= 125 && d <= 155 && x <= 10) {
      bot = Math.floor(-Kd) + 1; bp = 'gray_concrete';
      if (x === 5 && (d - 125) % 6 === 3) bp = 'sea_lantern';
    } else if (d >= 124 && d <= 156 && x === 11) {
      const hb = lerp(HB, d), dep = lerp(BD, d);
      dark = [Math.ceil(-Kd - dep + 2 * Math.max(0, 12 - (hb - 6))), Math.floor(-Kd) + 1];
    } else if ((d === 124 || d === 156) && x <= 10) {
      dark = [-999, Math.floor(-Kd) + 1];
    }
    for (const T of TERR) {
      if (d >= T.d0 && d <= T.d1) {
        const hw = lerp(T.hw, d);
        const over = Math.max(0, x - hw);
        const t = (over > 0 && T.vert) ? -1e9 : Rd + T.h - 2 * over;
        if (t > top) top = t;
      }
    }
    if (d >= 245 && d <= 263 && x <= 11 && top < 30) top = 30;
    if (d >= 247 && d <= 261 && x <= 9 && top < 48) top = 48;
    const cut = (trench && x >= cutFrom) ? trench : null;
    col(x, z, bot, top, tp, bp, cut, dark);
    if (x > 0) col(-x, z, bot, top, tp, bp, cut, dark);
    if (trench && x === wallX) {
      for (let y = trench[0]; y <= trench[1]; y++) { set(x, Y0 + y, z, 'gray_concrete'); set(-x, Y0 + y, z, 'gray_concrete'); }
    }
  }
}
const hullCount = count();

// ---- bridge module, domes, mast ----
function fillD(x0, x1, y0, y1, d0, d1, p) { box(x0, Y0 + y0, zOf(d1), x1, Y0 + y1, zOf(d0), p); }
fillD(-16, 16, 48, 49, 247, 262, 'smooth_stone');
fillD(-18, 18, 50, 51, 246, 263, 'smooth_stone');
fillD(-19, 19, 52, 54, 245, 263, 'polished_andesite');
fillD(-17, 17, 51, 51, 246, 246, 'black_concrete');
sphere(-14, Y0 + 59, zOf(254), 5, '70%smooth_stone,30%polished_andesite');
sphere(14, Y0 + 59, zOf(254), 5, '70%smooth_stone,30%polished_andesite');
fillD(0, 0, 55, 66, 258, 258, 'polished_andesite');
fillD(-1, 1, 63, 63, 257, 259, 'gray_concrete');

// ---- 8 turbolaser turrets on T1 ----
for (const dd of [180, 200, 220, 240]) {
  const tx = Math.round(lerp(T1.hw, dd) - 5), ty = Math.ceil(R(dd) + 4), z = zOf(dd);
  for (const s of [-1, 1]) {
    const cx = s * tx;
    box(cx-1, Y0+ty, z-1, cx+1, Y0+ty, z+1, 'stone');
    box(cx-1, Y0+ty+1, z-1, cx+1, Y0+ty+2, z+1, 'polished_andesite');
    box(cx + s*2, Y0+ty+2, z-1, cx + s*4, Y0+ty+2, z-1, 'gray_concrete');
    box(cx + s*2, Y0+ty+2, z+1, cx + s*4, Y0+ty+2, z+1, 'gray_concrete');
  }
}

// ---- engine nozzles carved into the stern face (z = ZS), rims protrude toward -z ----
function nozzle(cx, cy, r) {
  const ri = r - 1;
  for (let dx = -r-1; dx <= r+1; dx++) for (let dy = -r-1; dy <= r+1; dy++) {
    const rho = Math.sqrt(dx*dx + dy*dy), x = cx + dx, y = Y0 + cy + dy;
    if (rho <= ri) {
      const depth = 4 + Math.round(8 * (1 - (rho/ri)*(rho/ri)));
      for (let k = 0; k < depth; k++) set(x, y, ZS + k, 'air');
      set(x, y, ZS + depth, rho < 0.35*ri ? 'sea_lantern' : (rho < 0.7*ri ? 'light_blue_concrete' : 'gray_concrete'));
    } else if (rho <= r) {
      for (let k = -2; k < 4; k++) set(x, y, ZS + k, k < 0 ? 'polished_andesite' : 'gray_concrete');
    } else if (rho <= r + 1) {
      for (let k = -2; k < 0; k++) set(x, y, ZS + k, 'stone');
    }
  }
}
nozzle(0, -1, 12); nozzle(27, -1, 12); nozzle(-27, -1, 12);
nozzle(47, -1, 5); nozzle(-47, -1, 5); nozzle(59, -1, 5); nozzle(-59, -1, 5);
log('hull ops', hullCount, 'total ops', count());
'done'

// isd_v2 fix 1: replace the T-shaped tower with a short neck flaring into a wide chamfered command block
// (run on top of isd_v1; the port dome is copy/pasted mirrored from the starboard one afterwards)
const ZS = 50, Y0 = 30, L = 300; const zOf = d => ZS + L - d;
function box(x0,y0,z0,x1,y1,z1,p){ fill(Math.min(x0,x1),Math.min(y0,y1),Math.min(z0,z1),Math.max(x0,x1),Math.max(y0,y1),Math.max(z0,z1),p); }
function fillD(x0,x1,y0,y1,d0,d1,p){ box(x0, Y0+y0, zOf(d1), x1, Y0+y1, zOf(d0), p); }
function hash(a,b,c){ const s = Math.sin(a*12.9898 + b*78.233 + c*37.719) * 43758.5453; return s - Math.floor(s); }
function pick(a, r){ return a[Math.min(a.length-1, Math.floor(r*a.length))]; }
fillD(-21, 21, 30, 72, 242, 267, 'air');
fillD(-8, 8, 30, 32, 246, 260, 'polished_andesite');
fillD(-7, 7, 33, 43, 247, 259, 'smooth_stone');
for (const y of [35, 38, 41]) {
  for (let x = -5; x <= 5; x += 2) { set(x, Y0+y, zOf(247), 'black_concrete'); set(x, Y0+y, zOf(259), 'black_concrete'); }
  for (let d = 249; d <= 257; d += 2) { set(7, Y0+y, zOf(d), 'black_concrete'); set(-7, Y0+y, zOf(d), 'black_concrete'); }
}
for (let y = 33; y <= 43; y++) { set(7, Y0+y, zOf(253), 'gray_concrete'); set(-7, Y0+y, zOf(253), 'gray_concrete'); set(0, Y0+y, zOf(247), 'gray_concrete'); set(0, Y0+y, zOf(259), 'gray_concrete'); }
const layers = [[44, 9, 247, 261], [45, 12, 246, 262], [46, 15, 245, 264], [47, 18, 245, 265], [48, 21, 245, 265], [49, 24, 245, 265], [50, 27, 245, 265]];
for (const q of layers) fillD(-q[1], q[1], q[0], q[0], q[2], q[3], 'polished_andesite');
fillD(-30, 30, 51, 51, 245, 265, 'stone');
fillD(-30, 30, 52, 54, 245, 265, 'smooth_stone');
fillD(-30, 30, 55, 56, 244, 265, 'smooth_stone');
fillD(-28, 28, 54, 54, 245, 245, 'black_concrete');
for (let x = -24; x <= 24; x += 8) set(x, Y0+54, zOf(245), 'gray_concrete');
fillD(-30, 30, 56, 56, 244, 265, 'polished_andesite');
for (let d = 247; d <= 263; d += 3) { set(30, Y0+53, zOf(d), 'black_concrete'); set(-30, Y0+53, zOf(d), 'black_concrete'); }
for (let x = -26; x <= 26; x += 3) set(x, Y0+53, zOf(265), 'black_concrete');
for (let x = -29; x <= 29; x++) {
  if (hash(x, 1, 5) < 0.45) set(x, Y0+57, zOf(244), pick(['polished_deepslate_slab[type=bottom]','gray_concrete','polished_andesite_slab[type=bottom]','deepslate_tiles'], hash(x, 2, 5)));
  if (hash(x, 3, 5) < 0.35) set(x, Y0+57, zOf(265), pick(['polished_deepslate_slab[type=bottom]','gray_concrete','polished_andesite_slab[type=bottom]'], hash(x, 4, 5)));
  if (hash(x, 5, 5) < 0.3) set(x, Y0+52, zOf(244), pick(['gray_concrete','polished_deepslate','deepslate_tiles'], hash(x, 6, 5)));
}
for (let d = 245; d <= 265; d++) if (hash(d, 7, 5) < 0.4) { set(30, Y0+57, zOf(d), 'polished_deepslate_slab[type=bottom]'); set(-30, Y0+57, zOf(d), 'polished_deepslate_slab[type=bottom]'); }
sphere(23, Y0+60, zOf(255), 6, '80%smooth_stone,20%polished_andesite');
for (let dx = -8; dx <= 8; dx++) for (let dz = -8; dz <= 8; dz++) { const rho = Math.sqrt(dx*dx+dz*dz); if (rho > 5.4 && rho <= 6.9) set(23+dx, Y0+57, zOf(255)+dz, 'polished_deepslate_slab[type=bottom]'); }
fillD(-1, 1, 57, 57, 258, 260, 'gray_concrete');
fillD(0, 0, 58, 63, 259, 259, 'polished_andesite');
fillD(-1, 1, 64, 65, 258, 260, 'gray_concrete');
set(0, Y0+66, zOf(259), 'lightning_rod');
// then: copy from [16,87,88] size [15,10,15] anchor [23,90,95]; paste at [-23,90,95] flip x

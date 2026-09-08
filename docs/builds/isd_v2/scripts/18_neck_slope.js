// isd_v2 final tower fix (run after 17_stern_rim.js): the tower's aft profile is ONE inclined plane from the bridge roof's
// rear edge (d 287, y 62) down to the chevron rim roof (d 312, y 13). The hexagonal block's rear layers are extended aft onto
// that plane, the neck (vertical front at d 260, 21 -> 15 wide) and the 21-wide buttress below follow it, and the ribbed
// channel + waste pit run down the whole face. Earlier versions (slanted front / 60-degree back / slope stopping at the
// block underside) were all rejected against the side-view reference.
const L = 300, ZS = 50, Y0 = 30; const zOf = d => ZS + L - d;
function box(x0,y0,z0,x1,y1,z1,p){ fill(Math.min(x0,x1),Math.min(y0,y1),Math.min(z0,z1),Math.max(x0,x1),Math.max(y0,y1),Math.max(z0,z1),p); }
const yN0 = 30, NH = 16, yB0 = 46, HWS = [25, 28, 31, 34, 35, 35, 35, 35, 35, 35, 35, 32, 29, 26, 22, 18, 14];
const dS = y => Math.floor(287 + (62 - y) * 25 / 49);
box(-12, Y0 + 32, zOf(300), 12, Y0 + 45, zOf(258), 'air');
for (let y = 13; y <= 31; y++) box(-10, Y0 + y, zOf(312), 10, Y0 + y, zOf(284), 'air');
for (let j = 0; j < HWS.length; j++) { const y = yB0 + j, dR = dS(y); if (dR > 287) box(-HWS[j], Y0 + y, zOf(dR), HWS[j], Y0 + y, zOf(288), (j === 4 || j === 10) ? 'stone' : 'smooth_stone'); }
for (let j = 0; j < NH; j++) { const y = yN0 + j, hw = 10 - Math.round(j * 3 / (NH - 1)), dR = dS(y);
  box(-hw, Y0 + y, zOf(dR), hw, Y0 + y, zOf(260), (j === 5 || j === 11) ? 'polished_andesite' : 'smooth_stone');
  if (j % 2 === 0) for (let x = -hw + 2; x <= hw - 2; x += 4) set(x, Y0 + y, zOf(260), 'gray_concrete');
  if (j === 3 || j === 8 || j === 13) for (let d = 262; d <= dR - 3; d += 2) { set(hw, Y0 + y, zOf(d), 'black_concrete'); set(-hw, Y0 + y, zOf(d), 'black_concrete'); }
  set(hw, Y0 + y, zOf(270), 'gray_concrete'); set(-hw, Y0 + y, zOf(270), 'gray_concrete');
}
for (let y = 13; y <= 29; y++) box(-10, Y0 + y, zOf(dS(y)), 10, Y0 + y, zOf(284), (y % 6 === 0) ? 'polished_andesite' : 'smooth_stone');
for (let j = 0; j < HWS.length; j++) { const y = yB0 + j, z = zOf(dS(y));
  if (j === 6 || j === 7) for (let x = -33; x <= 33; x++) if (Math.abs(x) <= HWS[j]) set(x, Y0 + y, z, ((x + j) % 4 === 0) ? 'black_concrete' : 'gray_concrete');
  if (j >= 1 && j <= 12) for (const x of [-26, -14, 14, 26]) if (Math.abs(x) <= HWS[j]) set(x, Y0 + y, z, 'polished_deepslate');
  set(HWS[j], Y0 + y, z, 'polished_andesite'); set(-HWS[j], Y0 + y, z, 'polished_andesite'); }
for (let y = 13; y <= 62; y++) { const z = zOf(dS(y));
  box(-2, Y0 + y, z, 2, Y0 + y, z, (y % 2 === 0) ? 'gray_concrete' : 'polished_andesite');
  if (y <= 16) box(-2, Y0 + y, z, 2, Y0 + y, z, 'black_concrete');
  if (y < yB0) { const hw = y >= yN0 ? 10 - Math.round((y - yN0) * 3 / (NH - 1)) : 10; set(hw, Y0 + y, z, 'polished_andesite'); set(-hw, Y0 + y, z, 'polished_andesite'); }
  if (y <= 29 && y % 4 === 1) for (const x of [-10, 10]) for (let dd = 285; dd <= dS(y) - 2; dd += 3) set(x, Y0 + y, zOf(dd), 'black_concrete');
}

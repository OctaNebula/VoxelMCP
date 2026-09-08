const ZS = 50, Y0 = 30, L = 300; const zOf = d => ZS + L - d; const K = d => 18 * d / L;
for (let d = 126; d <= 154; d++) {
  const ceil = Math.floor(-K(d)) + 1, z = zOf(d);
  for (let x = -9; x <= 9; x += 3) if ((d - 126) % 4 === 0) set(x, Y0 + ceil, z, 'sea_lantern');
  if ((d - 126) % 5 === 0) { set(11, Y0 + ceil - 3, z, 'sea_lantern'); set(-11, Y0 + ceil - 3, z, 'sea_lantern'); }
}

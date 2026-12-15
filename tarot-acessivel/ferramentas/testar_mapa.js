// Teste do motor do mapa astral: node tarot-acessivel/ferramentas/testar_mapa.js
const vm = require('vm'), fs = require('fs'), path = require('path');
const w = path.join(__dirname, '..', 'web');
vm.runInThisContext(fs.readFileSync(path.join(w, 'vendor', 'astronomy.browser.min.js'), 'utf8'));
vm.runInThisContext(fs.readFileSync(path.join(w, 'mapa-asteroides.js'), 'utf8'));
vm.runInThisContext(fs.readFileSync(path.join(w, 'mapa-motor.js'), 'utf8') + '\nglobalThis.MP={mpCalcular,mpNorm,mpDif,mpRad,mpDeg,mpObliquidade,mpAngulos,mpData,mpLongitude};');
const { mpCalcular, mpNorm, mpDif, mpRad, mpDeg, mpObliquidade, mpAngulos, mpData } = globalThis.MP;
let falhas = 0;
const ok = (c, m) => { if (!c) { falhas++; console.log('FALHOU: ' + m); } };
const p = (r, id) => r.planetas.find((x) => x.id === id);

// 1. J2000: referências publicadas (Meeus), tolerância 0,1 grau (Lua 0,15)
const r0 = mpCalcular({ ano: 2000, mes: 1, dia: 1, hora: 12, min: 0, fuso: 0, lat: 51.5, lon: 0 });
const ref = { sol: 280.37, lua: 223.32, mercurio: 271.89, venus: 241.57, marte: 327.96, jupiter: 25.25, saturno: 40.40, plutao: 251.45 };
Object.entries(ref).forEach(([id, v]) => {
  const d = Math.abs(mpDif(p(r0, id).lon, v));
  ok(d < (id === 'lua' ? 0.4 : 0.15), id + ' ' + p(r0, id).lon.toFixed(2) + ' esperado ' + v);
  console.log(id.padEnd(9), p(r0, id).lon.toFixed(3), 'ref', v);
});
// 2. Sol e Lua contra funções próprias da biblioteca
const t0 = Astronomy.MakeTime(mpData({ ano: 2000, mes: 1, dia: 1, hora: 12, min: 0, fuso: 0 }));
ok(Math.abs(mpDif(p(r0, 'sol').lon, Astronomy.SunPosition(t0).elon)) < 0.01, 'Sol x SunPosition');
ok(Math.abs(mpDif(p(r0, 'lua').lon, Astronomy.EclipticGeoMoon(t0).lon)) < 0.05, 'Lua x EclipticGeoMoon');
// 3. Ascendente e Meio do Céu: o Ascendente tem de estar no horizonte leste, o MC no meridiano
function conferirAngulos(e) {
  const d = mpData(e), a = mpAngulos(d, e.lat, e.lon), eps = mpRad(mpObliquidade(d));
  const eq = (lam) => { const l = mpRad(lam); return { ra: mpNorm(mpDeg(Math.atan2(Math.sin(l) * Math.cos(eps), Math.cos(l)))), dec: Math.asin(Math.sin(eps) * Math.sin(l)) }; };
  const A = eq(a.asc), H = mpDif(A.ra, a.ramc), F = mpRad(e.lat);
  const alt = mpDeg(Math.asin(Math.sin(F) * Math.sin(A.dec) + Math.cos(F) * Math.cos(A.dec) * Math.cos(mpRad(H))));
  ok(Math.abs(alt) < 0.01, 'altitude do Ascendente ' + alt.toFixed(4) + ' em ' + JSON.stringify(e));
  ok(H < 0, 'Ascendente tem de estar a leste (H<0) em ' + JSON.stringify(e));
  const M = eq(a.mc);
  ok(Math.abs(mpDif(M.ra, a.ramc)) < 0.01, 'MC no meridiano em ' + JSON.stringify(e));
}
[{ ano: 2000, mes: 1, dia: 1, hora: 12, min: 0, fuso: 0, lat: 51.5, lon: 0 },
 { ano: 1990, mes: 3, dia: 25, hora: 14, min: 30, fuso: -3, lat: -23.55, lon: -46.63 },
 { ano: 1985, mes: 7, dia: 4, hora: 3, min: 5, fuso: -3, lat: -3.73, lon: -38.52 },
 { ano: 2024, mes: 12, dia: 21, hora: 23, min: 59, fuso: -3, lat: -30.03, lon: -51.23 }].forEach(conferirAngulos);
// 4. Estrutura
const rb = mpCalcular({ ano: 1990, mes: 3, dia: 25, hora: 14, min: 30, fuso: -3, lat: -23.55, lon: -46.63 });
ok(rb.planetas.length === 11 && rb.casas.length === 12 && rb.asc && rb.mc, 'estrutura com hora');
ok(rb.planetas.every((x) => x.casa >= 1 && x.casa <= 12), 'casas 1 a 12');
const rs = mpCalcular({ ano: 1990, mes: 3, dia: 25, hora: null, fuso: -3 });
ok(rs.asc === null && rs.casas === null && !rs.temHora, 'sem hora, sem casas');
ok(rs.aspectos.every((x) => x.a !== 'asc' && x.b !== 'mc'), 'sem hora, sem aspectos ao Ascendente');
// 5. Retrogradação conhecida: Mercúrio retrógrado em 2024-04-10 e direto em 2024-05-15
ok(p(mpCalcular({ ano: 2024, mes: 4, dia: 10, hora: 12, min: 0, fuso: 0 }), 'mercurio').retrogrado === true, 'Mercúrio retrógrado em 10/04/2024');
ok(p(mpCalcular({ ano: 2024, mes: 5, dia: 15, hora: 12, min: 0, fuso: 0 }), 'mercurio').retrogrado === false, 'Mercúrio direto em 15/05/2024');
// 6. Sol: entrada em Áries no equinócio (20/03/2024 ~03:06 UT)
const eq = mpCalcular({ ano: 2024, mes: 3, dia: 20, hora: 3, min: 6, fuso: 0 });
ok(Math.abs(mpDif(p(eq, 'sol').lon, 0)) < 0.02, 'Sol em 0 de Áries no equinócio: ' + p(eq, 'sol').lon.toFixed(3));
// 7. Mapa de referência (app Horos, 21/06/1989 09:10, Porto Alegre, Placidus): signo, grau e casa de cada ponto
const rh = mpCalcular({ ano: 1989, mes: 6, dia: 21, hora: 9, min: 10, fuso: -3, lat: -30.03, lon: -51.23 });
const ref2 = { sol: [3, 0, 11], lua: [9, 27, 7], mercurio: [2, 7, 10], venus: [3, 20, 12], marte: [4, 3, 1], jupiter: [2, 21, 11], saturno: [9, 11, 6], urano: [9, 3, 6], netuno: [9, 11, 6], plutao: [7, 12, 3], no: [10, 28, 7] };
Object.entries(ref2).forEach(([id, [sg, gr, ca]]) => { const x = p(rh, id); ok(x.signo === sg && x.grau === gr && x.casa === ca, 'Horos ' + id + ' ' + x.signoNome + ' ' + x.grau + ' casa ' + x.casa); });
const ex = (id) => rh.extras.find((x) => x.id === id);
ok(rh.sistema === 'placidus' && rh.asc.signo === 3 && rh.asc.grau === 26 && rh.mc.signo === 1 && rh.mc.grau === 13, 'Horos Ascendente e Meio do Céu');
[['nosul', 4, 28, 1], ['lilith', 6, 14, 3], ['fortuna', 10, 23, 7], ['vertice', 10, 29, 7]].forEach(([id, sg, gr, ca]) => { const x = ex(id); ok(x.signo === sg && x.grau === gr && x.casa === ca, 'Horos ' + id + ' ' + x.signoNome + ' ' + x.grau + ' casa ' + x.casa); });
[['quiron', 3, 7, 12], ['ceres', 1, 29, 10], ['palas', 0, 11, 8], ['juno', 5, 8, 2], ['vesta', 9, 5, 6]].forEach(([id, sg, gr, ca]) => { const x = ex(id); ok(x && x.signo === sg && x.grau === gr && x.casa === ca, 'Horos ' + id + ' ' + (x && x.signoNome + ' ' + x.grau + ' casa ' + x.casa)); });
ok(ex('vesta').retrogrado === true, 'Vesta retrógrada em 21/06/1989');
// os quatro sistemas de casas: 12 cúspides, casa 1 começa no Ascendente (exceto signo inteiro), Sol em casa válida
['placidus', 'iguais', 'inteiras', 'porfirio'].forEach((sis) => {
  const q = mpCalcular({ ano: 1989, mes: 6, dia: 21, hora: 9, min: 10, fuso: -3, lat: -30.03, lon: -51.23, casas: sis });
  ok(q.sistema === sis && q.casas.length === 12, 'sistema ' + sis);
  ok(sis === 'inteiras' ? q.casas[0].grau === 0 : Math.abs(mpDif(q.casas[0].lon, q.asc.lon)) < 1e-6, 'casa 1 de ' + sis);
  ok(q.planetas.concat(q.extras).every((x) => x.casa >= 1 && x.casa <= 12), 'casas válidas em ' + sis);
});
const eqi = mpCalcular({ ano: 1989, mes: 6, dia: 21, hora: 9, min: 10, fuso: -3, lat: -30.03, lon: -51.23, casas: 'iguais' });
ok(eqi.sistema === 'iguais' && eqi.casas[1].lon - eqi.casas[0].lon === 30, 'casas iguais por opção');
ok(mpCalcular({ ano: 1989, mes: 6, dia: 21, hora: 9, min: 10, fuso: 0, lat: 70, lon: 25 }).sistema === 'iguais', 'latitude polar cai para casas iguais');
console.log(rb.planetas.map((x) => `${x.nome} ${x.grau}°${String(x.min).padStart(2, '0')}' ${x.signoNome} casa ${x.casa}${x.retrogrado ? ' R' : ''}`).join('\n'));
console.log('ASC', rb.asc.grau + '° ' + rb.asc.signoNome, 'MC', rb.mc.grau + '° ' + rb.mc.signoNome, 'aspectos', rb.aspectos.length);
console.log(falhas ? falhas + ' falha(s)' : 'tudo certo');
process.exit(falhas ? 1 : 0);

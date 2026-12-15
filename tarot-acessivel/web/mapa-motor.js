// Mapa astral (Ânima, Fase 7), só o cálculo, sem tela. Módulo à parte: para tirar o recurso, apague este arquivo,
// web/vendor/astronomy.browser.min.js (MIT) e a tela do mapa.
// Usa o global Astronomy (astronomy-engine, MIT, em web/vendor). Posições geocêntricas aparentes, zodíaco tropical,
// eclíptica verdadeira da data. Casas iguais a partir do Ascendente. Nó lunar médio.
// Entrada de mpCalcular: { ano, mes, dia, hora, min, fuso (horas em relação a UTC, ex.: -3), lat, lon (leste positivo) }.
// Sem hora (hora == null): só planetas e aspectos, sem Ascendente, Meio do Céu nem casas.
// Opcional e.casas: 'placidus' (padrão) ou 'iguais'. Placidus cai para iguais acima de 66 graus de latitude.
// Pontos extras: Nó Sul, Lilith média, Parte da Fortuna e Vértice (os dois últimos só com hora e lugar). Fora dos aspectos.
'use strict';

const MP_SIGNOS = ['Áries', 'Touro', 'Gêmeos', 'Câncer', 'Leão', 'Virgem', 'Libra', 'Escorpião', 'Sagitário', 'Capricórnio', 'Aquário', 'Peixes'];
const MP_CORPOS = [
  ['sol', 'Sol', 'Sun'], ['lua', 'Lua', 'Moon'], ['mercurio', 'Mercúrio', 'Mercury'], ['venus', 'Vênus', 'Venus'],
  ['marte', 'Marte', 'Mars'], ['jupiter', 'Júpiter', 'Jupiter'], ['saturno', 'Saturno', 'Saturn'],
  ['urano', 'Urano', 'Uranus'], ['netuno', 'Netuno', 'Neptune'], ['plutao', 'Plutão', 'Pluto']
];
// nome do aspecto, ângulo, margem (orbe) em graus
const MP_ASPECTOS = [
  ['conjunção', 0, 8], ['sextil', 60, 5], ['quadratura', 90, 7], ['trígono', 120, 7], ['oposição', 180, 8]
];

function mpNorm(x) { x %= 360; return x < 0 ? x + 360 : x; }
function mpRad(x) { return x * Math.PI / 180; }
function mpDeg(x) { return x * 180 / Math.PI; }
/** Diferença assinada de a para b, de -180 a 180. */
function mpDif(a, b) { let d = mpNorm(b - a); return d > 180 ? d - 360 : d; }

/** Instante em UT a partir da hora civil e do fuso. */
function mpData(e) {
  const h = e.hora == null ? 12 : e.hora;
  const m = e.min == null ? 0 : e.min;
  return new Date(Date.UTC(e.ano, e.mes - 1, e.dia, h, m, 0) - (e.fuso || 0) * 3600000);
}

/** Longitude eclíptica (graus, 0 a 360) de um corpo, eclíptica verdadeira da data. */
function mpLongitude(corpo, data) {
  const t = Astronomy.MakeTime(data);
  const v = Astronomy.GeoVector(corpo, t, true);
  const r = Astronomy.RotateVector(Astronomy.Rotation_EQJ_ECT(t), v);
  return mpNorm(mpDeg(Math.atan2(r.y, r.x)));
}

/** Nó lunar norte médio (Meeus). */
function mpNo(data) {
  const T = (data.getTime() - Date.UTC(2000, 0, 1, 12)) / 86400000 / 36525;
  return mpNorm(125.0445479 - 1934.1362891 * T + 0.0020754 * T * T);
}

/** Obliquidade média da eclíptica, em graus. */
function mpObliquidade(data) {
  const T = (data.getTime() - Date.UTC(2000, 0, 1, 12)) / 86400000 / 36525;
  return 23.4392911 - 0.0130042 * T - 1.64e-7 * T * T;
}

/** Ascendente e Meio do Céu (graus). RAMC = tempo sideral local em graus. */
function mpAngulos(data, lat, lon) {
  const ramc = mpNorm(Astronomy.SiderealTime(data) * 15 + lon);
  const eps = mpObliquidade(data);
  const R = mpRad(ramc), E = mpRad(eps), F = mpRad(lat);
  const mc = mpNorm(mpDeg(Math.atan2(Math.sin(R), Math.cos(R) * Math.cos(E))));
  const asc = mpNorm(mpDeg(Math.atan2(Math.cos(R), -(Math.sin(R) * Math.cos(E) + Math.tan(F) * Math.sin(E)))));
  return { ramc, asc, mc };
}

/** Lilith média = apogeu médio da Lua (o perigeu médio de Meeus mais 180 graus). */
function mpLilith(data) {
  const T = (data.getTime() - Date.UTC(2000, 0, 1, 12)) / 86400000 / 36525;
  return mpNorm(83.3532465 + 4069.0137287 * T - 0.0103200 * T * T + 180);
}

/** Ascendente para um tempo sideral (ramc), obliquidade e latitude em graus. */
function mpAscDe(ramc, eps, lat) {
  const R = mpRad(ramc), E = mpRad(eps), F = mpRad(lat);
  return mpNorm(mpDeg(Math.atan2(Math.cos(R), -(Math.sin(R) * Math.cos(E) + Math.tan(F) * Math.sin(E)))));
}

/** Vértice: Ascendente do primeiro vertical (colatitude, ramc + 180), no lado oeste do mapa. */
function mpVertice(ramc, eps, lat, mc) {
  const f = lat >= 0 ? 90 - lat : -90 - lat;
  let v = mpAscDe(ramc + 180, eps, f);
  if (mpNorm(v - mc) < 180) v = mpNorm(v + 180);
  return v;
}

/** Casas de Placidus: 12 cúspides (índice 0 = casa 1). null se a latitude for alta demais. */
function mpPlacidus(ramc, eps, lat, asc, mc) {
  if (Math.abs(lat) > 66) return null;
  const E = mpRad(eps), F = mpRad(lat);
  const lonDeRA = (ra) => mpNorm(mpDeg(Math.atan2(Math.sin(mpRad(ra)), Math.cos(mpRad(ra)) * Math.cos(E))));
  const semiarco = (ra) => { // semi-arco diurno, em graus, do ponto da eclíptica com essa ascensão reta
    const l = mpRad(lonDeRA(ra));
    const x = -Math.tan(F) * Math.tan(Math.asin(Math.sin(E) * Math.sin(l)));
    return Math.abs(x) >= 1 ? null : mpDeg(Math.acos(x));
  };
  const cuspide = (fracao, diurna) => {
    let ra = diurna ? ramc + fracao * 90 : ramc + 180 - fracao * 90;
    for (let i = 0; i < 60; i++) {
      const h = semiarco(ra);
      if (h == null) return null;
      ra = diurna ? ramc + fracao * h : ramc + 180 - fracao * (180 - h);
    }
    return lonDeRA(ra);
  };
  const c11 = cuspide(1 / 3, true), c12 = cuspide(2 / 3, true);
  const c2 = cuspide(2 / 3, false), c3 = cuspide(1 / 3, false);
  if ([c11, c12, c2, c3].some((x) => x == null)) return null;
  const o = (x) => mpNorm(x + 180);
  return [asc, c2, c3, o(mc), o(c11), o(c12), o(asc), o(c2), o(c3), mc, c11, c12];
}

function mpPosicao(lon) {
  const signo = Math.floor(lon / 30);
  const resto = lon - signo * 30;
  let grau = Math.floor(resto), min = Math.floor((resto - grau) * 60 + 1e-9);
  return { lon, signo, signoNome: MP_SIGNOS[signo], grau, min };
}

/** Casa de um ponto dadas as 12 cúspides (a casa 1 começa em cusp[0]). */
function mpCasaPor(lon, cusp) {
  for (let i = 0; i < 12; i++) {
    if (mpNorm(lon - cusp[i]) < mpNorm(cusp[(i + 1) % 12] - cusp[i])) return i + 1;
  }
  return 1;
}

function mpCalcular(e) {
  const data = mpData(e);
  const temHora = e.hora != null;
  const temLugar = temHora && typeof e.lat === 'number' && typeof e.lon === 'number';
  const ang = temLugar ? mpAngulos(data, e.lat, e.lon) : null;
  const pontos = [];
  let sol = null, lua = null;
  MP_CORPOS.forEach(([id, nome, corpo]) => {
    const lon = mpLongitude(corpo, data);
    const p = mpPosicao(lon);
    p.id = id; p.nome = nome;
    if (id !== 'sol' && id !== 'lua') {
      const antes = mpLongitude(corpo, new Date(data.getTime() - 43200000));
      const depois = mpLongitude(corpo, new Date(data.getTime() + 43200000));
      p.retrogrado = mpDif(antes, depois) < 0;
    } else p.retrogrado = false;
    pontos.push(p);
    if (id === 'sol') sol = p; else if (id === 'lua') lua = p;
  });
  const no = mpPosicao(mpNo(data)); no.id = 'no'; no.nome = 'Nó Norte da Lua'; no.retrogrado = true;
  pontos.push(no);
  const nsul = mpPosicao(mpNorm(mpNo(data) + 180)); nsul.id = 'nosul'; nsul.nome = 'Nó Sul da Lua'; nsul.retrogrado = true;
  const lil = mpPosicao(mpLilith(data)); lil.id = 'lilith'; lil.nome = 'Lilith média'; lil.retrogrado = false;
  const extras = [nsul, lil]; // fora dos aspectos e da leitura por signo
  let asc = null, mc = null, casas = null, sistema = null;
  if (ang) {
    asc = mpPosicao(ang.asc); asc.id = 'asc'; asc.nome = 'Ascendente'; asc.retrogrado = false;
    mc = mpPosicao(ang.mc); mc.id = 'mc'; mc.nome = 'Meio do Céu'; mc.retrogrado = false;
    const eps = mpObliquidade(data);
    let cusp = e.casas === 'iguais' ? null : mpPlacidus(ang.ramc, eps, e.lat, ang.asc, ang.mc);
    sistema = cusp ? 'placidus' : 'iguais';
    if (!cusp) { cusp = []; for (let i = 0; i < 12; i++) cusp.push(mpNorm(ang.asc + i * 30)); }
    casas = cusp.map(mpPosicao);
    const dia = mpNorm(sol.lon - ang.asc) > 180; // Sol acima do horizonte
    const fort = mpPosicao(mpNorm(ang.asc + (dia ? lua.lon - sol.lon : sol.lon - lua.lon)));
    fort.id = 'fortuna'; fort.nome = 'Parte da Fortuna'; fort.retrogrado = false;
    const vx = mpPosicao(mpVertice(ang.ramc, eps, e.lat, ang.mc)); vx.id = 'vertice'; vx.nome = 'Vértice'; vx.retrogrado = false;
    extras.push(fort, vx);
    pontos.concat(extras).forEach((p) => { p.casa = mpCasaPor(p.lon, cusp); });
  }
  // aspectos entre os dez corpos, o nó, o Ascendente e o Meio do Céu
  const base = pontos.concat(asc ? [asc, mc] : []);
  const aspectos = [];
  for (let i = 0; i < base.length; i++) {
    for (let j = i + 1; j < base.length; j++) {
      const d = Math.abs(mpDif(base[i].lon, base[j].lon));
      for (const [nome, angulo, orbe] of MP_ASPECTOS) {
        const luz = base[i].id === 'sol' || base[i].id === 'lua' || base[j].id === 'sol' || base[j].id === 'lua';
        const max = orbe + (luz ? 1 : 0) - (base[i].id === 'asc' || base[i].id === 'mc' || base[j].id === 'asc' || base[j].id === 'mc' || base[i].id === 'no' || base[j].id === 'no' ? 2 : 0);
        const desvio = Math.abs(d - angulo);
        if (desvio <= max) { aspectos.push({ a: base[i].id, b: base[j].id, nome, angulo, desvio }); break; }
      }
    }
  }
  return { data, temHora, temLugar, planetas: pontos, extras, asc, mc, casas, aspectos, sistema };
}

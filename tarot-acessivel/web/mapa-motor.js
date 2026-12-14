// Mapa astral (Ânima, Fase 7), só o cálculo, sem tela. Módulo à parte: para tirar o recurso, apague este arquivo,
// web/vendor/astronomy.browser.min.js (MIT) e a tela do mapa.
// Usa o global Astronomy (astronomy-engine, MIT, em web/vendor). Posições geocêntricas aparentes, zodíaco tropical,
// eclíptica verdadeira da data. Casas iguais a partir do Ascendente. Nó lunar médio.
// Entrada de mpCalcular: { ano, mes, dia, hora, min, fuso (horas em relação a UTC, ex.: -3), lat, lon (leste positivo) }.
// Sem hora (hora == null): só planetas e aspectos, sem Ascendente, Meio do Céu nem casas.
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

function mpPosicao(lon) {
  const signo = Math.floor(lon / 30);
  const resto = lon - signo * 30;
  let grau = Math.floor(resto), min = Math.floor((resto - grau) * 60 + 1e-9);
  return { lon, signo, signoNome: MP_SIGNOS[signo], grau, min };
}

function mpCasaDe(lon, asc) { return Math.floor(mpNorm(lon - asc) / 30) + 1; }

function mpCalcular(e) {
  const data = mpData(e);
  const temHora = e.hora != null;
  const temLugar = temHora && typeof e.lat === 'number' && typeof e.lon === 'number';
  const ang = temLugar ? mpAngulos(data, e.lat, e.lon) : null;
  const pontos = [];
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
  });
  const no = mpPosicao(mpNo(data)); no.id = 'no'; no.nome = 'Nó Norte da Lua'; no.retrogrado = true;
  pontos.push(no);
  let asc = null, mc = null, casas = null;
  if (ang) {
    asc = mpPosicao(ang.asc); asc.id = 'asc'; asc.nome = 'Ascendente'; asc.retrogrado = false;
    mc = mpPosicao(ang.mc); mc.id = 'mc'; mc.nome = 'Meio do Céu'; mc.retrogrado = false;
    casas = [];
    for (let i = 0; i < 12; i++) casas.push(mpPosicao(mpNorm(ang.asc + i * 30)));
    pontos.forEach((p) => { p.casa = mpCasaDe(p.lon, ang.asc); });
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
  return { data, temHora, temLugar, planetas: pontos, asc, mc, casas, aspectos };
}

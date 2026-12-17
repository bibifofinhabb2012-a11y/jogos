// Sinastria (Ânima), só o cálculo: compara dois resultados de mpCalcular (mapa-motor.js). Para tirar o recurso: apague
// sinastria-motor.js, sinastria-dados.js, sinastria-roda.js, sinastria.js, o botão b-sinastria e a seção tela-sinastria do index.html.
// snCalcular(rA, rB) devolve { aspectos, casasAemB, casasBemA, elementos, composto, resumo }.
'use strict';

const SN_PESO = { sol: 4, lua: 4, asc: 4, venus: 3, marte: 3, mercurio: 2, mc: 2, jupiter: 2, saturno: 2, no: 1, urano: 1, netuno: 1, plutao: 1 };
const SN_GERACIONAIS = ['urano', 'netuno', 'plutao'];
const SN_DEZ = ['sol', 'lua', 'mercurio', 'venus', 'marte', 'jupiter', 'saturno', 'urano', 'netuno', 'plutao'];

/** Pontos de um mapa que entram na sinastria: dez corpos, nó, e Ascendente e Meio do Céu se houver hora. */
function snPontos(r) { return r.planetas.concat(r.asc ? [r.asc, r.mc] : []); }

/** Natureza do aspecto: 'conjuncao', 'fluxo' (sextil, trígono) ou 'tensao' (quadratura, oposição). */
function snNatureza(nome) { return nome === 'conjunção' ? 'conjuncao' : (nome === 'sextil' || nome === 'trígono') ? 'fluxo' : 'tensao'; }

/** Aspectos de cada ponto da pessoa A com cada ponto da B, ordenados do mais importante ao menos. Pares só de planetas geracionais ficam de fora. */
function snAspectos(rA, rB) {
  const out = [];
  snPontos(rA).forEach((a) => {
    snPontos(rB).forEach((b) => {
      if (SN_GERACIONAIS.indexOf(a.id) >= 0 && SN_GERACIONAIS.indexOf(b.id) >= 0) return;
      const d = Math.abs(mpDif(a.lon, b.lon));
      const luz = a.id === 'sol' || a.id === 'lua' || b.id === 'sol' || b.id === 'lua';
      const ang = (x) => x.id === 'asc' || x.id === 'mc' || x.id === 'no';
      for (const [nome, angulo, orbe] of MP_ASPECTOS) {
        const max = orbe + (luz ? 1 : 0) - (ang(a) || ang(b) ? 2 : 0);
        const desvio = Math.abs(d - angulo);
        if (desvio <= max) { out.push({ a: a.id, b: b.id, nome, natureza: snNatureza(nome), desvio, peso: SN_PESO[a.id] + SN_PESO[b.id] }); break; }
      }
    });
  });
  out.sort((x, y) => y.peso - x.peso || x.desvio - y.desvio);
  return out;
}

/** Casa em que cada um dos dez corpos de `de` cai no mapa `em` (só com a hora dos dois). */
function snCasas(de, em) {
  if (!de.temHora || !em.temHora || !em.casas) return null;
  const cusp = em.casas.map((c) => c.lon);
  return SN_DEZ.map((id) => { const p = de.planetas.find((x) => x.id === id); return { id, casa: mpCasaPor(p.lon, cusp) }; });
}

/** Quantos dos dez corpos em cada elemento (fogo, terra, ar, água) e modo (cardinal, fixo, mutável). */
function snContagem(r) {
  const el = [0, 0, 0, 0], mo = [0, 0, 0];
  SN_DEZ.forEach((id) => { const s = r.planetas.find((x) => x.id === id).signo; el[s % 4]++; mo[s % 3]++; });
  return { el, mo };
}

/** Ponto médio (pelo arco menor) entre duas longitudes. */
function snMedio(a, b) { return mpNorm(a + mpDif(a, b) / 2); }

/** Mapa composto: ponto médio de cada par do mesmo corpo. Ascendente e Meio do Céu só se as duas pessoas têm hora. */
function snComposto(rA, rB) {
  const pontos = [];
  rA.planetas.forEach((a) => {
    const b = rB.planetas.find((x) => x.id === a.id);
    const p = mpPosicao(snMedio(a.lon, b.lon)); p.id = a.id; p.nome = a.nome; pontos.push(p);
  });
  if (rA.asc && rB.asc) {
    [['asc', 'Ascendente'], ['mc', 'Meio do Céu']].forEach(([id, nome]) => {
      const p = mpPosicao(snMedio(rA[id].lon, rB[id].lon)); p.id = id; p.nome = nome; pontos.push(p);
    });
  }
  return pontos;
}

function snCalcular(rA, rB) {
  const aspectos = snAspectos(rA, rB);
  const n = (nat) => aspectos.filter((x) => x.natureza === nat).length;
  return {
    aspectos, casasAemB: snCasas(rA, rB), casasBemA: snCasas(rB, rA),
    elementos: [snContagem(rA), snContagem(rB)], composto: snComposto(rA, rB),
    resumo: { fluxo: n('fluxo'), tensao: n('tensao'), conjuncao: n('conjuncao'), total: aspectos.length }
  };
}

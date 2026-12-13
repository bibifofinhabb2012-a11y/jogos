// Runas (Ânima 1.30): baralhos embutidos "Runas" (Elder Futhark, 24) e "Runas, Futhark Mais Novo" (16).
// Dados em runas-dados.js (gerado de RUNAS-RASCUNHO.md). Imagens: ferramentas/gerar_runas.py.
'use strict';

const RUNAS_PROP = 400 / 600;
const RUNAS_POR_BARALHO = { runas: RUNAS_ELDER, 'runas-novo': RUNAS_NOVO };
const runaDe = (baralhoId, cartaId) => (RUNAS_POR_BARALHO[baralhoId] || []).find((r) => r[0] === cartaId);

EMBUTIDOS.push(
  { id: 'runas', nome: 'Runas, Elder Futhark (24)', pasta: 'runas', prop: RUNAS_PROP,
    cartas: () => RUNAS_ELDER.map((r) => ({ id: r[0], nome: r[1] + ', ' + r[2] })) },
  { id: 'runas-novo', nome: 'Runas, Futhark Mais Novo (16)', pasta: 'runas-novo', prop: RUNAS_PROP,
    cartas: () => RUNAS_NOVO.map((r) => ({ id: r[0], nome: r[1] + ', ' + r[2] })) }
);

/** Nove runas do Elder (e as cinco que o Mais Novo herda) têm o desenho igual de cabeça para baixo: nunca invertem. */
function naoInverteCarta(baralhoId, cartaId) {
  const r = runaDe(baralhoId, cartaId);
  return !!(r && r[3]);
}

const ehRunas = (baralhoId) => !!RUNAS_POR_BARALHO[baralhoId];

/** Texto de significado para falar (sem ponto final); '' quando o baralho não tem significados ou o estilo é "só o nome". */
function significadoDaCarta(baralhoId, cartaId, invertida, estilo) {
  const r = runaDe(baralhoId, cartaId);
  if (!r || estilo === 'nenhum') return '';
  const t = r[estilo === 'poetico' ? 5 : 4];
  const txt = invertida && !r[3] ? 'Invertida: ' + t[1] : t[0];
  return txt.replace(/[.\s]+$/, '');
}

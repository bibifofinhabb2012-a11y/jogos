#!/usr/bin/env node
// Mede (em ms, sem aparelho) o desenho da tela do projeto com um projeto pesado: 30 cenas e 6 faixas de 20 trechos.
// desenharProjeto, desenharAbas, abrir cada aba (selecionarAba), abrir a faixa e salvar(). Mediana de 15 rodadas.
// É o teste pesado: fica fora do testar-tudo.sh. node cena-falada/ferramentas/medir-desempenho.js
// O celular é mais lento que o PC: some de 3 a 5 vezes para ter uma ideia no Poco.
'use strict';
const { rodar } = require('./ajuda-teste.js');
const { cena } = require('./fixtures.js');

function pesado() {
  const clipes = [];
  for (let i = 0; i < 30; i++) clipes.push(cena('c' + i, 4000 + (i % 5) * 1000, i % 7 === 3 ? { origem: 'foto', imagem: true, temAudio: false } :
    { textos: i % 4 === 0 ? [{ texto: 'Texto ' + i, ini: 0, dur: 2000, posicao: 'base', tamanho: 'medio' }] : [], desc: i % 3 === 0 ? 'Descrição da cena ' + i : '' }));
  const fontes = [], faixas = [];
  for (let k = 0; k < 6; k++) {
    fontes.push({ id: 's' + k, uri: 'content://a/som' + k + '.m4a', nome: 'som ' + k, duracao: 60000 });
    const trechos = [];
    for (let j = 0; j < 20; j++) trechos.push({ id: 't' + k + '_' + j, fonte: 's' + k, ini: j * 1000, fim: j * 1000 + 3000, entra: j * 7000, repetir: j === 19 });
    faixas.push({ id: 'f' + k, nome: k ? '' : 'Voz', volume: 100, abaixar: k === 0, trechos });
  }
  const outros = [];
  for (let n = 0; n < 15; n++) outros.push({ id: 'o' + n, nome: 'Outro ' + n, criado: n, clipes: clipes.slice(0, 10).map(c => Object.assign({}, c, { id: c.id + 'o' + n })), faixas: [], versaoFaixas: 41 });
  return [{ id: 'pesado', nome: 'Pesado', criado: 100, clipes, fontes, faixas, album: [], marcadores: [], versaoFaixas: 41 }].concat(outros);
}

rodar('Desempenho', async t => {
  const pg = await t.abrir(pesado());
  const r = await pg.evaluate(() => {
    const med = (f, n = 15) => { const l = []; for (let i = 0; i < n; i++) { const a = performance.now(); f(); void document.body.offsetHeight; l.push(performance.now() - a); } l.sort((x, y) => x - y); return Math.round(l[n >> 1] * 10) / 10; };
    abrirProjeto(projetos.find(p => p.id === 'pesado'));
    const m = {};
    m['cenas na lista'] = document.querySelectorAll('#lista-clipes button[id^=clipe-]:not([id$=-acoes])').length;
    m.desenharProjeto = med(() => desenharProjeto());
    m.desenharAbas = med(() => desenharAbas());
    for (const a of ['linha', 'midia', 'audio', 'texto', 'criar', 'resultado', 'faixa-0']) m['aba ' + a] = med(() => selecionarAba(a, false));
    selecionarAba('faixa-0', false);
    m['abrir trecho'] = med(() => { trechoAberto = null; abrirTrecho('t0_5'); });
    m.salvar = med(() => salvar());
    m['tamanho guardado (KB)'] = Math.round(localStorage.getItem('cena.projetos').length / 1024);
    return m;
  });
  for (const [k, v] of Object.entries(r)) console.log(k + ': ' + v + (/KB|lista/.test(k) ? '' : ' ms'));
  for (const [k, v] of Object.entries(r)) if (!/KB|lista/.test(k)) t.conferir(k + ' abaixo de 100 ms', v < 100, v);
});

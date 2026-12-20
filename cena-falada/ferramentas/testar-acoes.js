#!/usr/bin/env node
// Ações por item (4.1, passos 3 e 4): cenas, trechos, faixas e projeto. node cena-falada/ferramentas/testar-acoes.js
'use strict';
const path = require('path');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/opt/node22/lib/node_modules/playwright')); }
const URL = 'file://' + path.join(__dirname, '..', 'web', 'index.html');
(async () => {
  const b = await chromium.launch(); const pg = await b.newPage();
  const erros = []; pg.on('pageerror', e => erros.push(e.message));
  let ok = 0, falhas = [];
  const conf = (n, c, x) => { if (c) ok++; else falhas.push(n + (x !== undefined ? ' => ' + JSON.stringify(x) : '')); };
  await pg.addInitScript(() => {
    window.Android = new Proxy({}, { get: (o, k) => () => '' });
    const c = (id, ms) => ({ id, uri: 'u' + id, origem: 'gravado', ini: 0, fim: ms, fonteDur: ms, textos: [], volume: 100 });
    localStorage.setItem('cena.projetos', JSON.stringify([{ id: 'a', nome: 'Proj', clipes: [c('c1', 5000), c('c2', 6000), c('c3', 7000)], musica: null,
      fontes: [{ id: 's1', uri: 'x.m4a', nome: 'x', duracao: 20000 }],
      faixas: [{ id: 'f1', nome: '', volume: 100, trechos: [{ id: 't1', fonte: 's1', ini: 0, fim: 4000, entra: 1000, repetir: false }, { id: 't2', fonte: 's1', ini: 0, fim: 3000, entra: 8000, repetir: false }] }] }]));
  });
  await pg.goto(URL);
  const ev = f => pg.evaluate(f);
  const foco = () => ev(() => document.activeElement.id);
  const acao = async t => { await pg.locator('#ap-lista button', { hasText: t }).click(); await pg.waitForTimeout(250); };
  const nomes = () => ev(() => P.clipes.map(c => c.id).join());
  await ev(() => abrirProjeto(projetos[0])); await pg.waitForTimeout(200);
  conf('mostra 1 de 3, com Ações', await pg.locator('#lista-clipes .item-projeto').count() === 1 && /Cena 1 de 3/.test(await ev(() => $('nav-cenas-pos').textContent)));
  await pg.locator('#nav-cenas-prox').click(); await pg.waitForTimeout(100);
  conf('Próxima mostra a cena 2', /Cena 2 de 3/.test(await ev(() => $('nav-cenas-pos').textContent)) && await foco() === 'nav-cenas-prox', await foco());
  // toque longo na cena 2 -> mover para antes
  await pg.locator('#clipe-c2').dispatchEvent('contextmenu');
  conf('janela com 6 ações', (await pg.locator('#ap-lista button').count()) === 6);
  await acao('Mover para antes');
  conf('moveu', await nomes() === 'c2,c1,c3', await nomes()); conf('foco ficou na cena', await foco() === 'clipe-c2', await foco());
  // desfazer diz o quê
  const fala = () => ev(() => $('status').textContent);
  await pg.locator('#b-desfazer').click(); await pg.waitForTimeout(200);
  conf('desfazer diz o quê', /Desfeito: mover a cena 2/.test(await fala()), await fala()); conf('voltou', await nomes() === 'c1,c2,c3');
  // duplicar e apagar
  await pg.locator('#proj-acoes-x, #lista-clipes .proj-acoes').nth(0).click(); await acao('Duplicar a cena');
  conf('duplicou', (await nomes()).split(',').length === 4 && (await foco()).startsWith('clipe-'), await foco());
  await pg.locator('#lista-clipes .proj-acoes').nth(0).click(); await acao('Apagar a cena');
  conf('apagou', (await nomes()).split(',').length === 3 && (await foco()).startsWith('clipe-'), [await nomes(), await foco()]);
  // limites
  await ev(() => moverCena(P.clipes[0].id, -1)); await pg.waitForTimeout(150); conf('limite fala', /primeira/.test(await fala()), await fala());
  // faixa e trechos
  await ev(() => selecionarAba('audio', false)); await pg.waitForTimeout(150);
  conf('faixa tem Ações', await pg.locator('#lista-faixas .proj-acoes').count() === 1);
  await pg.locator('#b-faixa-0').dispatchEvent('contextmenu'); conf('janela da faixa', await pg.locator('#ap-lista button').count() === 3);
  await acao('Abrir a faixa'); await pg.waitForTimeout(200);
  conf('2 trechos com ações', await pg.locator('#fx-trechos .proj-acoes').count() === 2);
  await pg.locator('#fx-trechos .proj-acoes').nth(0).click(); await acao('Entrar 1 segundo depois');
  conf('entra 2000', await ev(() => P.faixas[0].trechos.find(t => t.id === 't1').entra) === 2000, await ev(() => P.faixas[0].trechos.map(t => t.entra)));
  conf('foco no trecho', await foco() === 'trecho-t1', await foco());
  await pg.locator('#fx-trechos .proj-acoes').nth(1).click(); await acao('Tirar o trecho');
  conf('tirou', await ev(() => P.faixas[0].trechos.length) === 1);
  await pg.locator('#b-desfazer').click(); await pg.waitForTimeout(200);
  conf('desfez trecho', await ev(() => P.faixas[0].trechos.length) === 2 && /Desfeito: tirar o trecho/.test(await fala()), await fala());
  // Voltar do Android com faixa aberta
  const v = await ev(() => { const r = window.voltarAndroid(); return [r, abaAtual, telaAtual]; });
  conf('voltar android da faixa', v[0] && v[1] === 'audio' && v[2] === 'projeto', v);
  // ações do projeto
  await pg.locator('#b-pr-acoes').click(); await acao('Renomear o projeto');
  await pg.locator('#pg-valor').fill('Novo'); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(250);
  conf('renomeou no projeto', await ev(() => P.nome) === 'Novo' && await foco() === 'b-pr-acoes', [await foco()]);
  console.log('Ações por item: ' + ok + ' passaram, ' + falhas.length + ' falharam' + (erros.length ? ', erros de página: ' + erros.join(' | ') : '') + '.');
  falhas.forEach(f => console.log('FALHOU: ' + f));
  await b.close();
  process.exit(falhas.length || erros.length ? 1 : 0);
})().catch(e => { console.log('Ações por item: o teste quebrou: ' + e.stack); process.exit(1); });

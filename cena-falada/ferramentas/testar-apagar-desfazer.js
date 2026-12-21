#!/usr/bin/env node
// Apagar sem confirmação com Desfazer, ferramentas escondíveis e lerTempo (4.1). node cena-falada/ferramentas/testar-apagar-desfazer.js
'use strict';
const path = require('path');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/opt/node22/lib/node_modules/playwright')); }
const URL = 'file://' + path.join(__dirname, '..', 'web', 'index.html');
(async () => {
  const b = await chromium.launch(); const pg = await b.newPage(); const erros = []; pg.on('pageerror', e => erros.push(e.message));
  await pg.addInitScript(() => { window.Android = new Proxy({}, { get: () => () => '' });
    localStorage.setItem('cena.projetos', JSON.stringify([{ id: 'a', nome: 'P', clipes: [{ id: 'c1', uri: 'u', origem: 'gravado', ini: 0, fim: 9000, fonteDur: 9000, textos: [], volume: 100 }, { id: 'c2', uri: 'v', origem: 'gravado', ini: 0, fim: 9000, fonteDur: 9000, textos: [], volume: 100 }], musica: null,
      fontes: [{ id: 's', uri: 'x', nome: 'x', duracao: 9000 }], faixas: [{ id: 'f', nome: '', volume: 100, trechos: [{ id: 't', fonte: 's', ini: 0, fim: 3000, entra: 0, repetir: false }] }] }])); });
  await pg.goto(URL);
  const ev = f => pg.evaluate(f); let ok = 0; const fal = [];
  const c = (n, v, x) => v ? ok++ : fal.push(n + ' ' + JSON.stringify(x));
  const t = await ev(() => ['1:30', '1 30', '45', '12,5', '12.5', '0:07,5', 'abc', ''].map(lerTempo));
  c('tempos', JSON.stringify(t) === JSON.stringify([90000, 90000, 45000, 12500, 12500, 7500, null, null]), t);
  await ev(() => abrirProjeto(projetos[0])); await pg.waitForTimeout(150);
  // apagar cena pelo editor da cena: sem confirmação
  await ev(() => abrirClipe(0)); await pg.waitForTimeout(150);
  await pg.locator('#b-apagar-clipe').click(); await pg.waitForTimeout(300);
  c('apagou sem confirmar', await ev(() => P.clipes.length) === 1 && await ev(() => telaAtual) === 'projeto');
  await pg.locator('#b-desfazer').click(); await pg.waitForTimeout(150);
  c('desfez', await ev(() => P.clipes.length) === 2);
  // faixa: abrir, ferramentas escondidas e abertas
  await ev(() => selecionarAba('faixa-0', false)); await pg.waitForTimeout(150);
  const vis = id => pg.locator(id).isVisible();
  c('ferramentas fechadas', !(await vis('#b-fx-tirar')));
  await pg.locator('button.alternar[data-alvo=ft-faixa]').click();
  c('ferramentas abertas', await vis('#b-fx-tirar') && await pg.locator('button.alternar[data-alvo=ft-faixa]').getAttribute('aria-expanded') === 'true');
  await pg.locator('#b-fx-tirar').click(); await pg.waitForTimeout(300);
  c('tirou faixa sem confirmar', await ev(() => P.faixas.length) === 0 && await ev(() => abaAtual) === 'audio', await ev(() => abaAtual));
  // projeto: apagar pelas Ações do projeto (barra de baixo) vai para a lista com desfazer
  await pg.locator('#b-pr-acoes').click(); await pg.locator('#ap-lista button', { hasText: 'Apagar o projeto' }).click(); await pg.waitForTimeout(300);
  c('projeto apagado com desfazer', await ev(() => projetos.length) === 0 && await pg.locator('#b-restaurar-projeto').isVisible());
  console.log('Apagar e desfazer: ' + ok + ' passaram, ' + fal.length + ' falharam' + (erros.length ? ', erros de página: ' + erros.join(' | ') : '') + '.');
  fal.forEach(f => console.log('FALHOU: ' + f));
  await b.close();
  process.exit(fal.length || erros.length ? 1 : 0);
})().catch(e => { console.log('Apagar e desfazer: o teste quebrou: ' + e.stack); process.exit(1); });

#!/usr/bin/env node
// Linear 4.1 passo 2, tudo é faixa: migração, payload, tela Áudio, renomear, limite de 6. node cena-falada/ferramentas/testar-faixas.js
'use strict';
const path = require('path');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/opt/node22/lib/node_modules/playwright')); }
const URL = 'file://' + path.join(__dirname, '..', 'web', 'index.html');
(async () => {
  const b = await chromium.launch(); const pg = await b.newPage();
  const erros = []; pg.on('pageerror', e => erros.push(e.message));
  let ok = 0, falhas = [];
  const conf = (nome, cond, extra) => { if (cond) ok++; else falhas.push(nome + (extra !== undefined ? ' => ' + JSON.stringify(extra) : '')); };
  await pg.addInitScript(() => {
    window.__tocou = []; window.__musica = 0;
    window.Android = new Proxy({
      tocarProjeto: j => window.__tocou.push(JSON.parse(j)),
      escolherMusica: () => window.__musica++,
    }, { get: (o, k) => k in o ? o[k] : () => '' });
    localStorage.setItem('cena.projetos', JSON.stringify([
      { id: 'a', nome: 'Antigo', clipes: [{ id: 'c1', uri: 'u1', origem: 'gravado', ini: 0, fim: 20000, fonteDur: 20000, textos: [], volume: 100, abaixarMusica: true }],
        musica: { uri: 'mus.mp3', nome: 'Minha música', duracao: 60000, volume: 40, ini: 5000, batidas: [5000, 5500, 6000], bpm: 120 },
        narracao: { uri: 'voz.m4a', nome: 'Narração', duracao: 12000, ini: 1000, fim: 9000, volume: 0, galeria: 'g/voz.m4a' },
        faixas: [{ id: 'f1', uri: 'chuva.mp3', arquivo: 'chuva.mp3', duracao: 8000, ini: 0, fim: 8000, entra: 2000, volume: 80, repetir: false, abaixar: true }] },
      { id: 'b', nome: 'Sem som', clipes: [{ id: 'c2', uri: 'u2', origem: 'gravado', ini: 0, fim: 5000, fonteDur: 5000, textos: [], volume: 100 }], musica: null }]));
  });
  await pg.goto(URL);
  const ev = f => pg.evaluate(f);
  // 1. abre o projeto antigo: migra
  await ev(() => abrirProjeto(projetos.find(p => p.id === 'a')));
  let r = await ev(() => ({ temM: 'musica' in P, temN: 'narracao' in P, fx: P.faixas.map(f => ({ o: f.origemLegado || '', v: f.volume, ab: f.abaixar, n: f.trechos.length, t: f.trechos[0], nome: f.nome })), fontes: P.fontes.map(f => f.uri), ver: P.versaoFaixas }));
  conf('sem musica/narracao', !r.temM && !r.temN, r);
  conf('3 faixas', r.fx.length === 3, r.fx);
  conf('faixa antiga primeiro', r.fx[0].o === '' && r.fx[0].t.entra === 2000);
  conf('musica vira faixa 2', r.fx[1].o === 'musica' && r.fx[1].v === 40 && r.fx[1].t.ini === 5000 && r.fx[1].t.fim === 60000 && r.fx[1].t.repetir === true && r.fx[1].t.entra === 0, r.fx[1]);
  conf('narracao vira faixa 3', r.fx[2].o === 'narracao' && r.fx[2].v === 100 && r.fx[2].ab === true && r.fx[2].t.ini === 1000 && r.fx[2].t.fim === 9000 && !r.fx[2].t.repetir, r.fx[2]);
  conf('sem nome de arquivo', r.fx.every(f => !f.nome), r.fx.map(f => f.nome));
  conf('fontes', r.fontes.slice().sort().join() === 'chuva.mp3,mus.mp3,voz.m4a', r.fontes);
  conf('versao', r.ver === 41);
  // 2. idempotente
  r = await ev(() => { const a = JSON.stringify(P); migrarProjetoFaixas(P); faixasDe(P); migrarProjetoFaixas(P); return a === JSON.stringify(P); });
  conf('idempotente', r);
  // vistas antigas
  r = await ev(() => { const m = musicaDe(P), n = narracaoDe(P); return { m: m && [m.uri, m.volume, m.ini, m.bpm, m.batidas.length], n: n && [n.uri, n.ini, n.fim, n.volume, n.galeria] }; });
  conf('musicaDe', JSON.stringify(r.m) === JSON.stringify(['mus.mp3', 40, 5000, 120, 3]), r.m);
  conf('narracaoDe', JSON.stringify(r.n) === JSON.stringify(['voz.m4a', 1000, 9000, 100, 'g/voz.m4a']), r.n);
  // 3. o que vai para o Android: igual ao da 3.x
  await ev(() => $('b-ver-projeto').onclick());
  r = await ev(() => { const j = __tocou.pop(); pararProjetoInteiro(); return j; });
  conf('payload musica', r.musica && r.musica.uri === 'mus.mp3' && r.musica.volume === 40 && r.musica.ini === 5000 && r.musica.fim === 20000 && r.musica.sumir === 2000, r.musica);
  // abaixar: clipe (0-20000) + narração (0-8000) + chuva (2000-10000) juntos
  conf('payload abaixar', JSON.stringify(r.musica && r.musica.abaixar) === '[[0,20000]]', r.musica && r.musica.abaixar);
  conf('payload narracao', r.narracao && r.narracao.uri === 'voz.m4a' && r.narracao.ini === 1000 && r.narracao.fim === 9000 && r.narracao.volume === 100, r.narracao);
  conf('payload faixas só a chuva', r.faixas.length === 1 && r.faixas[0].trechos[0].uri === 'chuva.mp3', r.faixas);
  // 4. tela Áudio: lista só de faixas
  await ev(() => selecionarAba('audio', true));
  // 4.1: cada faixa tem o botão dela e um botão Ações ao lado; aqui só os botões das faixas
  r = await ev(() => ({ itens: [...document.querySelectorAll('#lista-faixas button.proj-abrir')].map(x => x.textContent), musicaSec: !!document.getElementById('h-musica'), narr: !!document.getElementById('sec-narracao'),
    botoes: ['b-musica', 'b-audio-gravar-voz', 'b-nova-faixa'].map(i => !$(i).hidden), aba: $('aba-audio').getAttribute('aria-label') }));
  conf('cada faixa com Ações', await ev(() => document.querySelectorAll('#lista-faixas button.proj-acoes').length) === 3);
  conf('sem ponto repetido', r.itens.every(x => !x.includes('..')), r.itens);
  conf('lista 3 faixas', r.itens.length === 3 && r.itens[0].startsWith('Faixa 1: 1 trecho, chuva') && r.itens[1].startsWith('Faixa 2: 1 trecho, Minha música, toca como fundo') && r.itens[2].startsWith('Faixa 3:'), r.itens);
  conf('sem seção música/narração', !r.musicaSec && !r.narr);
  conf('botões úteis', r.botoes.every(x => x), r.botoes);
  conf('aba áudio', r.aba === 'Áudio, 3 faixas, 3 trechos', r.aba);
  // 5. renomear por botão e janela
  await ev(() => selecionarAba('faixa-1', true));
  await pg.locator('button.alternar[data-alvo=ft-faixa]').click(); await pg.locator('#b-fx-renomear').click(); await pg.waitForTimeout(100);
  await pg.locator('#pg-valor').fill('Fundo'); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(150);
  r = await ev(() => ({ nome: P.faixas[1].nome, h: $('h-faixa').textContent, b: $('b-fx-renomear').textContent, abaixarOculto: $('fx-abaixar').hidden }));
  conf('renomear', r.nome === 'Fundo' && r.h === 'Faixa 2: Fundo' && r.b.includes('Fundo'), r);
  conf('fundo sem abaixar', r.abaixarOculto);
  // batida no começo do trecho
  await ev(() => { trechoAberto = P.faixas[1].trechos[0].id; desenharFaixa(); });
  await pg.locator('#b-tr-ini').click(); await pg.waitForTimeout(100);
  await pg.locator('#pg-valor').fill('5,4'); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(150);
  r = await ev(() => P.faixas[1].trechos[0].ini);
  conf('ini na batida', r === 5500, r);
  // 6. faixa de fundo mexida: vira faixa comum
  await ev(() => { lembrar(); P.faixas[1].trechos.push({ id: 'x', fonte: P.faixas[1].trechos[0].fonte, ini: 0, fim: 3000, entra: 15000, repetir: false }); });
  await ev(() => $('b-ver-projeto').onclick());
  r = await ev(() => { const j = __tocou.pop(); pararProjetoInteiro(); return { m: j.musica, nf: j.faixas.length, txt: textoFaixa(P.faixas[1], 1) }; });
  conf('mexida: sem musica, 2 faixas', r.m === null && r.nf === 2, r);
  conf('mexida: avisa', r.txt.includes('não abaixa sozinha'), r.txt);
  await ev(() => desfazer());
  r = await ev(() => P.faixas[1].trechos.length);
  conf('desfazer', r === 1, r);
  // 7. Colocar música cria faixa nova (a segunda música é faixa comum)
  await ev(() => { $('b-musica').onclick(); arquivosEscolhidos('musica', JSON.stringify([{ uri: 'outra.mp3', nome: 'Outra', duracao: 30000 }])); });
  await pg.waitForTimeout(150);
  r = await ev(() => ({ n: P.faixas.length, f: P.faixas[3], aba: abaAtual, pedidos: __musica }));
  conf('colocar música', r.n === 4 && !r.f.origemLegado && r.f.volume === 30 && r.f.trechos[0].repetir && r.aba === 'faixa-3' && r.pedidos === 1, r);
  // 8. trazer áudio não dá nome à faixa
  await ev(() => { $('b-nova-faixa').onclick(); $('b-fx-escolher').onclick(); arquivosEscolhidos('audio', JSON.stringify([{ uri: 'sino.mp3', nome: 'sino.mp3', duracao: 2000 }])); });
  r = await ev(() => ({ n: P.faixas.length, nome: P.faixas[4].nome, tr: P.faixas[4].trechos.length }));
  conf('trazer áudio sem nome', r.n === 5 && r.nome === '' && r.tr === 1, r);
  // 9. voz da tela Áudio: faixa nasce com a voz
  await ev(() => { selecionarAba('audio', false); $('b-audio-gravar-voz').onclick(); });
  r = await ev(() => ({ tela: telaAtual, v: vozParaFaixa }));
  conf('gravar voz abre', r.tela === 'slides' && r.v === 'nova', r);
  await ev(() => { S.narracao = { uri: 'eu.m4a', nome: 'Eu', duracao: 4000, ini: 0, fim: 4000, volume: 100 }; $('b-sl-montar').onclick(); });
  await pg.waitForTimeout(150);
  r = await ev(() => ({ tela: telaAtual, n: P.faixas.length, f: P.faixas[5], aba: abaAtual }));
  conf('voz vira faixa 6', r.tela === 'projeto' && r.n === 6 && r.f.trechos.length === 1 && r.f.abaixar === true && r.aba === 'faixa-5', r);
  // 9b. gravar voz e voltar sem gravar: não sobra faixa; gravar para uma faixa que já existe segue igual
  await ev(() => { P.faixas.pop(); selecionarAba('audio', false); $('b-audio-gravar-voz').onclick(); $('b-voltar-slides').onclick(); });
  await pg.waitForTimeout(150);
  r = await ev(() => ({ tela: telaAtual, n: P.faixas.length, foco: document.activeElement.id }));
  conf('voltar sem voz', r.tela === 'projeto' && r.n === 5 && r.foco === 'b-aud-adicionar', r);
  await ev(() => { selecionarAba('faixa-4', false); $('b-fx-gravar-voz').onclick(); S.narracao = { uri: 'eu2.m4a', nome: 'Eu', duracao: 3000, ini: 0, fim: 3000, volume: 100 }; $('b-sl-montar').onclick(); });
  await pg.waitForTimeout(150);
  r = await ev(() => ({ n: P.faixas.length, tr: P.faixas[4].trechos.length }));
  conf('voz em faixa existente', r.n === 5 && r.tr === 2, r);
  await ev(() => { S.narracao = { uri: 'eu.m4a', nome: 'Eu', duracao: 4000, ini: 0, fim: 4000, volume: 100 }; vozParaFaixa = 'nova'; vozNaFaixa(P, S.narracao); });
  // 10. limite 6
  await ev(() => selecionarAba('audio', false));
  r = await ev(() => ({ nova: $('b-nova-faixa').hidden, mus: $('b-musica').hidden, voz: $('b-audio-gravar-voz').hidden }));
  conf('limite 6 esconde', r.nova && r.mus && r.voz, r);
  r = await ev(() => { musicaNaFaixaNova({ uri: 'z.mp3', nome: 'z', duracao: 1000 }); return P.faixas.length; });
  conf('limite 6 recusa', r === 6, r);
  // 11. outras telas que liam a música
  r = await ev(() => { abrirClipe(0); const a = !$('cl-abaixar').disabled && !$('cl-pulso').hidden; abrirExportar(); const t = textoLinhaDoTempo(P); abrirMontagem(P); return { a, ex: $('ex-resumo').textContent, t: t.includes('Faixa 2, Fundo'), mt: M.musica && M.musica.uri, vol: $('mt-vol-musica').value }; });
  conf('clipe/exportar/linha/montagem', r.a && r.ex.includes('6 faixas de áudio') && r.t && r.mt === 'mus.mp3' && r.vol === '40', r);
  // 12. montagem sem música tira a faixa de fundo
  r = await ev(() => { const p = projetos.find(x => x.id === 'a'); porLegado(p, 'musica', null); return { n: p.faixas.length, m: musicaDe(p) }; });
  conf('tirar fundo', r.n === 5 && r.m === null, r);
  // 13. projeto sem som abre e toca
  await ev(() => abrirProjeto(projetos.find(p => p.id === 'b')));
  await ev(() => $('b-ver-projeto').onclick());
  r = await ev(() => { const j = __tocou.pop(); pararProjetoInteiro(); return { j, fx: P.faixas.length, temM: 'musica' in P }; });
  conf('sem som', r.j.musica === null && r.j.narracao === null && r.j.faixas.length === 0 && r.fx === 0 && !r.temM, r);
  // 14. emenda (clipesParaMontar com objeto solto)
  r = await ev(() => { try { clipesParaMontar({ clipes: P.clipes, musica: null }); return true; } catch (e) { return e.message; } });
  conf('emenda', r === true, r);
  // 15. salvo no aparelho já no formato novo
  r = await ev(() => { salvar(); const l = JSON.parse(localStorage.getItem('cena.projetos')); return l.every(p => !('musica' in p) && !('narracao' in p)); });
  conf('salvo sem musica', r);
  console.log('Faixas: ' + ok + ' passaram, ' + falhas.length + ' falharam' + (erros.length ? ', erros de página: ' + erros.join(' | ') : '') + '.');
  for (const f of falhas) console.log('FALHOU: ' + f);
  await b.close();
  process.exit(falhas.length || erros.length ? 1 : 0);
})().catch(e => { console.log('Faixas: o teste quebrou: ' + e.stack); process.exit(1); });

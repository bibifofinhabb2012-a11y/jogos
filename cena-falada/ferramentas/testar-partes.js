#!/usr/bin/env node
// Partes (5.2): ir entre cenas, juntar, duplicar, ajustar o corte com passo, tempo da foto, dividir e ajustar trechos de áudio,
// e as frases de retorno. node cena-falada/ferramentas/testar-partes.js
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
    window.chamadas = [];
    window.Android = new Proxy({}, { get: (o, k) => (...a) => { window.chamadas.push([k, ...a]); return ''; } });
    const c = (id, uri, ini, fim, dur, extra) => Object.assign({ id, uri, origem: 'gravado', ini, fim, fonteDur: dur, textos: [], volume: 100 }, extra || {});
    localStorage.setItem('cena.projetos', JSON.stringify([{ id: 'a', nome: 'Proj',
      clipes: [c('c1', 'v1', 0, 4000, 10000, { textos: [{ id: 'x1', texto: 'oi', ini: 1000, dur: 0, posicao: 'base' }] }), c('c2', 'v1', 4000, 10000, 10000, { textos: [{ id: 'x2', texto: 'tchau', ini: 500, dur: 1000, posicao: 'base' }] }),
               c('c3', 'v2', 0, 6000, 6000), c('c4', 'f.jpg', 0, 3000, 3000, { imagem: true, origem: 'foto', temAudio: false })],
      musica: null, fontes: [{ id: 's1', uri: 'x.m4a', nome: 'x', duracao: 20000 }],
      faixas: [{ id: 'f1', nome: '', volume: 100, trechos: [{ id: 't1', fonte: 's1', ini: 2000, fim: 8000, entra: 1000, repetir: false }] }] }]));
  });
  await pg.goto(URL);
  const ev = f => pg.evaluate(f);
  const fala = () => ev(() => $('status').textContent);
  const foco = () => ev(() => document.activeElement.id);
  const clicar = async id => { await pg.locator('#' + id).click(); await pg.waitForTimeout(700); };
  const cenas = () => ev(() => P.clipes.map(c => c.id + ':' + c.ini + '-' + c.fim).join(' '));
  await ev(() => abrirProjeto(projetos[0])); await pg.waitForTimeout(200);
  await ev(() => abrirClipe(0)); await pg.waitForTimeout(200);

  conf('resumo da cena', /Cena 1 de 4, vídeo, de 0:00 a 0:04, 4 segundos/.test(await ev(() => $('cl-partes').textContent)), await ev(() => $('cl-partes').textContent));
  conf('anterior diz que é a primeira', /esta é a primeira/.test(await ev(() => $('b-cena-ant').textContent)));
  await clicar('b-cena-ant'); conf('sem anterior fala o motivo', /primeira cena, não há anterior/.test(await fala()), await fala());

  // ir para a próxima
  await clicar('b-cena-prox');
  conf('foi para a cena 2', await ev(() => iClipe) === 1 && await foco() === 'b-cena-prox', [await ev(() => iClipe), await foco()]);
  conf('fala a cena nova', /Cena 2 de 4, vídeo, de 0:04 a 0:10, 6 segundos/.test(await fala()), await fala());

  // juntar com a anterior (c1 e c2 encostam)
  conf('juntar diz que volta a ser uma só', /volta a ser uma só/.test(await ev(() => $('b-juntar-ant').textContent)));
  await clicar('b-juntar-ant');
  conf('juntou', await cenas() === 'c1:0-10000 c3:0-6000 c4:0-3000', await cenas());
  conf('textos foram junto', await ev(() => P.clipes[0].textos.map(t => t.ini + '/' + t.dur).join()) === '1000/3000,4500/1000', await ev(() => P.clipes[0].textos.map(t => t.ini + '/' + t.dur).join()));
  conf('fala juntou e foco ficou', /Juntei as cenas 1 e 2/.test(await fala()) && await foco() === 'b-juntar-ant', [await fala(), await foco()]);
  await ev(() => desfazer()); await pg.waitForTimeout(100);
  conf('desfazer diz o quê e que acabou', /Desfeito: juntar as cenas 1 e 2\. Não há mais nada para desfazer\./.test(await fala()), await fala());
  conf('separou', await cenas() === 'c1:0-4000 c2:4000-10000 c3:0-6000 c4:0-3000', await cenas());
  await ev(() => abrirClipe(1)); await pg.waitForTimeout(200);

  // não encostam
  await ev(() => abrirClipe(2)); await pg.waitForTimeout(200);
  await clicar('b-juntar-ant');
  conf('recusa diz o motivo e nada muda', /gravações diferentes/.test(await fala()) && await cenas() === 'c1:0-4000 c2:4000-10000 c3:0-6000 c4:0-3000', await fala());
  await ev(() => abrirClipe(3)); await pg.waitForTimeout(200);
  await clicar('b-juntar-ant'); conf('foto não junta', /foto não se junta/.test(await fala()), await fala());

  // ajustar corte com passo: c1 fim, 1 s mais tarde, c2 acompanha
  await ev(() => abrirClipe(0)); await pg.waitForTimeout(200);
  await ev(() => { window.chamadas.length = 0; });
  await clicar('b-fim-mais');
  conf('fim andou 1 s e a vizinha acompanhou', await cenas() === 'c1:0-5000 c2:5000-10000 c3:0-6000 c4:0-3000', await cenas());
  conf('fala o que mudou', /Fim 1 segundo mais tarde\. A cena 1 agora tem 5 segundos\. A cena 2 acompanhou e ficou com 5 segundos/.test(await fala()), await fala());
  conf('toca o pedaço novo', await ev(() => window.chamadas.some(x => x[0] === 'tocarTrecho' || x[0] === 'trecho')), await ev(() => window.chamadas.map(x => x[0]).join()));
  conf('foco continua no botão', await foco() === 'b-fim-mais', await foco());
  // passo fino
  await clicar('b-passo-corte'); conf('passo 10 segundos', /10 segundos/.test(await ev(() => $('b-passo-corte').textContent)));
  await clicar('b-passo-corte'); await clicar('b-passo-corte'); await clicar('b-passo-corte');
  conf('passo deu a volta para 100 milésimos', /100 milésimos/.test(await ev(() => $('b-passo-corte').textContent)), await ev(() => $('b-passo-corte').textContent));
  await clicar('b-ini-mais');
  conf('começo 100 ms mais tarde', await cenas() === 'c1:100-5000 c2:5000-10000 c3:0-6000 c4:0-3000', await cenas());
  conf('fala décimos', /Começo 0,1 segundo mais tarde/.test(await fala()), await fala());
  // textos andam com o começo: o texto "oi" estava em 1000 e agora em 900
  conf('texto acompanha', await ev(() => P.clipes[0].textos[0].ini) === 900, await ev(() => P.clipes[0].textos[0].ini));
  // limites: começo mais cedo em c1 duas vezes (100 -> 0 e depois recusa)
  await clicar('b-ini-menos'); await clicar('b-ini-menos');
  conf('recusa no começo do original', /Não mexi: chegou ao começo do vídeo original/.test(await fala()), await fala());
  // fim mais tarde na c2 (já no fim do arquivo)
  await ev(() => abrirClipe(1)); await pg.waitForTimeout(200);
  await clicar('b-fim-mais'); conf('recusa no fim do original', /Não mexi: chegou ao fim do vídeo original/.test(await fala()), await fala());
  // sem encostar: c3 fim mais cedo com passo de 100 ms mexe só nela
  await ev(() => abrirClipe(2)); await pg.waitForTimeout(200);
  await clicar('b-fim-menos'); conf('c3 sem vizinha encostada', await cenas() === 'c1:0-5000 c2:5000-10000 c3:0-5900 c4:0-3000'.replace('c1:0-5000', 'c1:0-5000'), await cenas());

  // duplicar
  await clicar('b-duplicar-cena');
  conf('duplicou e está na cópia', await ev(() => P.clipes.length) === 5 && await ev(() => iClipe) === 3 && /Cena duplicada/.test(await fala()), [await ev(() => P.clipes.length), await fala()]);

  // foto
  await ev(() => abrirClipe(4)); await pg.waitForTimeout(200);
  await clicar('b-foto-mais'); conf('foto de 3 para 4 s', await ev(() => duracaoClipe(P.clipes[4])) === 4000 && /agora fica 4 segundos na tela, 1 segundo a mais/.test(await fala()), await fala());
  await ev(() => { P.clipes[4].fim = 15000; P.clipes[4].fonteDur = 15000; desenharClipe(); });
  await clicar('b-foto-mais'); conf('foto no máximo recusa', /máximo, 15 segundos\. Nada foi alterado/.test(await fala()), await fala());

  // trechos de áudio
  await ev(() => { passoCorte = 1000; atualizarPartes(); });
  await ev(() => { mostrar('projeto'); selecionarAba('faixa-0', false); abrirTrecho('t1'); }); await pg.waitForTimeout(300);
  await clicar('b-tr-fim-mais');
  conf('trecho terminando 1 s depois', await ev(() => P.faixas[0].trechos[0].fim) === 9000, await ev(() => P.faixas[0].trechos[0].fim));
  conf('fala trecho e diz que entra igual', /Fim 1 segundo mais tarde\. O trecho vai de 2 segundos a 9 segundos do áudio e dura 7 segundos\. Entra no vídeo aos 1 segundo, sem mudar/.test(await fala()), await fala());
  await clicar('b-tr-ini-menos'); await clicar('b-tr-ini-menos'); await clicar('b-tr-ini-menos');
  conf('começo parou no 0 e disse o motivo', await ev(() => P.faixas[0].trechos[0].ini) === 0 && /chegou ao começo do áudio/.test(await fala()), [await ev(() => P.faixas[0].trechos[0].ini), await fala()]);
  // dividir
  await ev(() => { $('ft-trecho').hidden = false; }); await pg.locator('#b-tr-dividir').click(); await pg.waitForTimeout(300);
  await pg.locator('#pg-valor').fill('4'); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(900);
  conf('dividiu em dois', await ev(() => P.faixas[0].trechos.map(t => t.ini + '-' + t.fim + '@' + t.entra).join()) === '0-4000@1000,4000-9000@5000', await ev(() => P.faixas[0].trechos.map(t => t.ini + '-' + t.fim + '@' + t.entra).join()));
  conf('fala a divisão', /Dividi o trecho em dois: o primeiro com 4 segundos e o segundo com 5 segundos, que entra aos 5 segundos/.test(await fala()), await fala());
  await pg.locator('#b-tr-duplicar').click(); await pg.waitForTimeout(900);
  conf('duplicou o trecho', await ev(() => P.faixas[0].trechos.length) === 3 && /Trecho duplicado/.test(await fala()), await fala());
  await ev(() => desfazer()); await pg.waitForTimeout(100);
  conf('desfazer do trecho diz o quê', /Desfeito: duplicar o trecho/.test(await fala()), await fala());

  console.log('Partes: ' + ok + ' passaram, ' + falhas.length + ' falharam' + (erros.length ? ', erros de página: ' + erros.join(' | ') : '') + '.');
  falhas.forEach(f => console.log('FALHOU: ' + f));
  await b.close();
  process.exit(falhas.length || erros.length ? 1 : 0);
})().catch(e => { console.log('Partes: o teste quebrou: ' + e.stack); process.exit(1); });

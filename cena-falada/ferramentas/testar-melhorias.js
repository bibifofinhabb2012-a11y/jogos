#!/usr/bin/env node
// 5.0: desfazer que diz o quê, dica de gesto uma vez, onde estou, ouvir só uma faixa, música que abaixa, várias cenas de uma vez,
// pontos marcados e teste de 8 segundos no estúdio. node cena-falada/ferramentas/testar-melhorias.js
'use strict';
const path = require('path');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/opt/node22/lib/node_modules/playwright')); }
const URL = 'file://' + path.join(__dirname, '..', 'web', 'index.html');
(async () => {
  const b = await chromium.launch(); const pg = await b.newPage();
  const erros = []; pg.on('pageerror', e => erros.push(e.message));
  let ok = 0, falhas = [];
  process.on('exit', () => { if (falhas.length) console.log('Falhas até aqui:\n' + falhas.join('\n')); });
  const conf = (n, c, x) => { if (c) ok++; else falhas.push(n + (x !== undefined ? ' => ' + JSON.stringify(x) : '')); };
  await pg.addInitScript(() => {
    window.chamadas = [];
    window.Android = new Proxy({}, { get: (o, k) => (...a) => { window.chamadas.push([k, ...a]); return k === 'posicaoAudio' ? 12400 : k === 'tocandoAudio' ? true : ''; } });
    const c = (id, uri, ini, fim, dur, extra) => Object.assign({ id, uri, origem: 'gravado', ini, fim, fonteDur: dur, textos: [], volume: 100 }, extra || {});
    localStorage.setItem('cena.projetos', JSON.stringify([{ id: 'a', nome: 'Proj',
      clipes: [c('c1', 'v1', 0, 4000, 10000), c('c2', 'v1', 4000, 10000, 10000), c('c3', 'v2', 0, 6000, 6000),
               c('c4', 'f.jpg', 0, 3000, 3000, { imagem: true, origem: 'foto', temAudio: false }), c('c5', 'f2.jpg', 0, 3000, 3000, { imagem: true, origem: 'foto', temAudio: false })],
      musica: null, fontes: [{ id: 's1', uri: 'x.m4a', nome: 'x', duracao: 20000 }],
      faixas: [{ id: 'f1', nome: '', volume: 100, abaixar: true, trechos: [{ id: 't1', fonte: 's1', ini: 2000, fim: 8000, entra: 1000, repetir: false }] }] }]));
  });
  await pg.goto(URL);
  const ev = (f, a) => pg.evaluate(f, a);
  const fala = () => ev(() => $('status').textContent);
  const foco = () => ev(() => document.activeElement.id);
  const clicar = async id => { await pg.locator('#' + id).click({ timeout: 3000 }); await pg.waitForTimeout(500); };
  const chamadas = nome => ev(n => window.chamadas.filter(c => c[0] === n), nome);
  await ev(() => abrirProjeto(projetos[0])); await pg.waitForTimeout(200);

  // desfazer: o nome do botão diz o quê
  conf('desfazer sem histórico', /não há nada para desfazer/.test(await ev(() => $('b-desfazer').getAttribute('aria-label'))), await ev(() => $('b-desfazer').getAttribute('aria-label')));
  await ev(() => { lembrar('mudar o teste'); P.nome = 'Proj'; });
  conf('desfazer diz o quê', /^Desfazer: mudar o teste\. Ainda dá para desfazer 1 mudança\./.test(await ev(() => $('b-desfazer').getAttribute('aria-label'))), await ev(() => $('b-desfazer').getAttribute('aria-label')));
  await ev(() => desfazer());
  conf('desfazer volta ao vazio', /não há nada/.test(await ev(() => $('b-desfazer').getAttribute('aria-label'))));

  // dica de gesto: só na primeira vez
  await ev(() => localStorage.removeItem('dicaAcoes'));
  await ev(() => janelaAcoes('Teste', [['A', () => {}], ['B', () => {}]], () => {}));
  await pg.waitForTimeout(2600);
  conf('dica falada na primeira vez', /Dica, dita só desta vez: são 2 ações/.test(await fala()), await fala());
  await ev(() => $('ap-cancelar').click()); await pg.waitForTimeout(100);
  await ev(() => anunciar('limpo'));
  await ev(() => janelaAcoes('Teste', [['A', () => {}]], () => {}));
  await pg.waitForTimeout(2600);
  conf('dica não repete', !/Dica/.test(await fala()), await fala());
  await ev(() => $('ap-cancelar').click());

  // onde estou
  await ev(() => ondeEstou()); await pg.waitForTimeout(150);
  conf('onde estou no projeto', /Projeto Proj, aba Linha do tempo\. 5 cenas, .* no total\. não há nada para desfazer\./.test(await fala()), await fala());
  await ev(() => abrirClipe(1)); await pg.waitForTimeout(200);
  await pg.keyboard.press('Alt+o'); await pg.waitForTimeout(150);
  conf('Alt+O na cena', /Projeto Proj\. Cena 2 de 5, vídeo, de 0:04 a 0:10/.test(await fala()), await fala());
  await ev(() => mostrar('projeto'));

  // música que abaixa
  await ev(() => { selecionarAba('faixa-0', false); }); await pg.waitForTimeout(200);
  conf('campos de abaixar aparecem', await ev(() => !$('fx-suave').hidden && !$('fx-nivel').hidden));
  await pg.selectOption('#fx-suave', '2000'); await pg.waitForTimeout(100);
  conf('suave 2 s', await ev(() => P.abaixarSuave) === 2000 && /2 segundos para abaixar/.test(await fala()), await fala());
  await pg.selectOption('#fx-nivel', '40'); await pg.waitForTimeout(100);
  conf('nível 40', await ev(() => P.abaixarNivel) === 40 && /40 por cento/.test(await fala()), await fala());
  conf('envio leva rampa', await ev(() => P_abaixarSuave(P) === 2000 && P_abaixarNivel(P) === 40));
  await pg.selectOption('#fx-abaixar', 'nao'); await pg.waitForTimeout(100);
  conf('sem abaixar esconde os campos', await ev(() => $('fx-suave').hidden && $('fx-nivel').hidden));
  await pg.selectOption('#fx-abaixar', 'sim'); await pg.waitForTimeout(100);
  conf('abaixar diz tempo e nível', /Música abaixando sob esta faixa: ela leva 2 segundos .* 40 por cento/.test(await fala()), await fala());

  // solo
  await clicar('b-fx-solo');
  const tp = await chamadas('tocarProjeto');
  const env = tp.length ? JSON.parse(tp[tp.length - 1][1]) : null;
  conf('solo manda só a faixa e cenas mudas', !!env && env.faixas.length === 1 && env.clipes.every(c => c.volume === 0) && env.musica === null && env.fundo === null, env && [env.faixas.length, env.musica]);
  conf('solo diz o que está mudo', /Ouvindo só a faixa 1\. .* mudos\./.test(await fala()), await fala());
  conf('botão vira parar', /^Parar de ouvir só/.test(await ev(() => $('b-fx-solo').textContent)));
  await clicar('b-fx-solo');
  conf('parar volta ao normal', /Voltou ao normal/.test(await fala()) && /^Ouvir só esta faixa/.test(await ev(() => $('b-fx-solo').textContent)), await fala());

  // várias cenas de uma vez
  await ev(() => selecionarAba('linha', false)); await pg.waitForTimeout(100);
  await clicar('b-multi-cenas');
  conf('janela abre com 5 cenas', await ev(() => $('multi').open && $('mu-lista').querySelectorAll('input').length === 5));
  await clicar('mu-volume');
  conf('sem marcar não faz', /Nenhuma cena marcada/.test(await fala()), await fala());
  await clicar('mu-fotos');
  conf('marcou as 2 fotos', /2 cenas marcadas de 5, .* \(0 vídeos e 2 fotos/.test(await ev(() => $('mu-resumo').textContent)), await ev(() => $('mu-resumo').textContent));
  await clicar('mu-velocidade');
  conf('só fotos: velocidade recusa', /só fotos/.test(await fala()), await fala());
  await clicar('mu-tempo');
  await pg.locator('#ap-lista button', { hasText: '7 segundos' }).click(); await pg.waitForTimeout(300);
  conf('tempo das fotos', await ev(() => P.clipes.filter(c => c.imagem).map(c => c.fim - c.ini).join()) === '7000,7000' && /2 fotos ficam 7 segundos na tela/.test(await fala()), await fala());
  await clicar('mu-videos');
  await clicar('mu-velocidade');
  await pg.locator('#ap-lista button', { hasText: 'O dobro' }).click(); await pg.waitForTimeout(300);
  conf('velocidade dos vídeos', await ev(() => P.clipes.filter(c => !c.imagem).every(c => c.efeitos.velocidade === 2)) && /Velocidade de 3 vídeos: o dobro/.test(await fala()) && /2 fotos|Desfazer volta/.test(await fala()), await fala());
  await clicar('mu-nenhuma'); await pg.locator('#mu-lista input').nth(2).check();
  await clicar('mu-volume');
  await pg.fill('#pg-valor', '60'); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(300);
  conf('volume de uma cena', await ev(() => P.clipes.map(c => c.volume).join()) === '100,100,60,100,100' && /Volume de 1 cena: agora 60 por cento\. As outras 4/.test(await fala()), await fala());
  await clicar('mu-duplicar');
  conf('duplicou', await ev(() => P.clipes.length) === 6 && /1 cena duplicada.* 6 cenas/.test(await fala()), await fala());
  await clicar('mu-todas'); await clicar('mu-apagar');
  conf('apagou todas e fechou', await ev(() => P.clipes.length) === 0 && !(await ev(() => $('multi').open)), await ev(() => P.clipes.length));
  await ev(() => desfazer()); await pg.waitForTimeout(100);
  conf('desfazer traz de volta', await ev(() => P.clipes.length) === 6, await ev(() => P.clipes.length));
  await ev(() => abrirProjeto(projetos[0])); await clicar('b-multi-cenas');
  await clicar('mu-todas'); await clicar('mu-apagar');
  conf('apagar diz como voltar', /6 cenas apagadas\. O projeto ficou sem cenas/.test(await fala()) || /apagadas/.test(await fala()), await fala());
  await ev(() => { const d = $('multi'); if (d.open) d.close(); });
  await ev(() => desfazer());

  // estúdio: pontos marcados e teste
  await ev(() => { estudioUsarFonte({ uri: 'a.m4a', nome: 'a', duracao: 30000, ini: 0, fim: 30000, volume: 100 }); }); await pg.waitForTimeout(200);
  await ev(() => { audioOuvindo = 'original'; });
  await clicar('b-au-marcar');
  conf('marca ouvindo (posição menos 0,3 s)', await ev(() => audioMarcas.map(m => m.ms).join()) === '12100' && /Ponto 1 marcado em 12,1 segundos\. Ao todo, 1 ponto\./.test(await fala()), await fala());
  await ev(() => { audioOuvindo = ''; });
  await clicar('b-au-marcar');
  await pg.fill('#pg-valor', '3'); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(300);
  conf('marca digitando e ordena', await ev(() => audioMarcas.map(m => m.ms).join()) === '3000,12100', await ev(() => audioMarcas.map(m => m.ms).join()));
  await ev(() => acoesMarca(audioMarcas[0]));
  await pg.locator('#ap-lista button', { hasText: 'O ruído começa aqui' }).click(); await pg.waitForTimeout(200);
  conf('ruído começa no ponto', await ev(() => $('au-perfil-ini').value) === '3' && await ev(() => $('au-ruido-perfil').checked), await fala());
  await ev(() => acoesMarca(audioMarcas[1]));
  await pg.locator('#ap-lista button', { hasText: 'O ruído termina aqui' }).click(); await pg.waitForTimeout(200);
  conf('ruído termina no ponto', await ev(() => $('au-perfil-fim').value) === '12.1', await fala());
  await ev(() => { $('au-perfil-fim').value = '14.5'; });
  await clicar('b-au-tratar');
  conf('perfil longo demais recusa', /ruído tem 11,5 segundos, demais/.test(await fala()), await fala());
  await ev(() => { $('au-perfil-fim').value = '3.2'; });
  await clicar('b-au-tratar');
  conf('perfil curto demais recusa', /só 0,2 segundo\. Precisa de pelo menos meio segundo/.test(await fala()), await fala());
  await ev(() => { $('au-perfil-fim').value = '6'; });
  await ev(() => acoesMarca(audioMarcas[0]));
  await pg.locator('#ap-lista button', { hasText: 'Terminar o corte aqui' }).click(); await pg.waitForTimeout(200);
  conf('corte antes do começo? fim 3 s com começo 0 vale', await ev(() => $('au-fim').value) === '3', await fala());
  await ev(() => { $('au-fim').value = '30'; });
  await clicar('b-au-previa');
  const pa = await chamadas('processarAudio');
  const op = pa.length ? JSON.parse(pa[pa.length - 1][4]) : null;
  conf('teste manda previa e perfil', !!op && op.previa === true && op.ruidoPerfilIni === 3000 && op.ruidoPerfilFim === 6000, op);
  const idp = pa.length ? pa[pa.length - 1][1] : '';
  await ev(i => audioProcessado(i, JSON.stringify({ caminho: '/c/previa.m4a', nome: 'previa', duracao: 8000 }), ''), idp); await pg.waitForTimeout(100);
  conf('teste pronto mostra antes e depois', await ev(() => !$('b-au-previa-antes').hidden && !$('b-au-previa-depois').hidden) && await foco() === 'b-au-previa-antes' && /Teste pronto, com 8 segundos/.test(await fala()), await fala());
  conf('teste não vira resultado guardado', await ev(() => audioResultado === null));
  await clicar('b-au-previa-antes');
  let ta = await chamadas('tocarAudio');
  conf('antes toca o original do começo', ta[ta.length - 1][1] === 'a.m4a' && ta[ta.length - 1][2] === 0, ta[ta.length - 1]);
  await clicar('b-au-previa-depois');
  ta = await chamadas('tocarAudio');
  conf('depois toca o arquivo do teste', ta[ta.length - 1][1] === '/c/previa.m4a', ta[ta.length - 1]);
  conf('botão vira parar e o outro volta', /^Parar/.test(await ev(() => $('b-au-previa-depois').textContent)) && /^Ouvir o teste, antes/.test(await ev(() => $('b-au-previa-antes').textContent)));
  await clicar('b-au-previa-depois'); conf('parar fala', /Parado/.test(await fala()), await fala());

  conf('sem erro de página', erros.length === 0, erros);
  console.log('Melhorias: ' + ok + ' passaram, ' + falhas.length + ' falharam.');
  if (falhas.length) console.log(falhas.join('\n'));
  await b.close(); process.exit(falhas.length ? 1 : 0);
})();

#!/usr/bin/env node
// 4.3: listas longas uma por vez (cenas e fotos), Ir para o número e Selecionar várias.
'use strict';
const { rodar } = require('./ajuda-teste.js');
const foto = i => ({ id: 'f' + i, uri: 'u' + i, nome: 'foto ' + i, origem: 'foto', imagem: true, ini: 0, fim: 3000, fonteDur: 3000, textos: [], volume: 100, movimento: 'aproximar' });
rodar('Listas longas', async t => {
  const clipes = []; for (let i = 1; i <= 30; i++) clipes.push(foto(i));
  const pg = await t.abrir([{ id: 'p', nome: 'Trinta', clipes, musica: null }], () => ({ copiar: () => {} }));
  const ev = (f, a) => pg.evaluate(f, a);
  const foco = () => ev(() => document.activeElement.id);
  const pos = id => ev(i => $(i).textContent, id);
  const itens = () => pg.locator('#ap-lista button').allTextContents();
  await ev(() => abrirProjeto(projetos[0])); await pg.waitForTimeout(200);

  // Linha do tempo: uma cena, cinco botões
  t.conferir('cenas: 5 botões com 30 cenas', await pg.locator('#lista-clipes button').count() === 5, await pg.locator('#lista-clipes button').count());
  t.conferir('começa na cena 1', /Cena 1 de 30/.test(await pos('nav-cenas-pos')));
  await pg.locator('#nav-cenas-prox').click(); await pg.locator('#nav-cenas-prox').click(); await pg.waitForTimeout(100);
  t.conferir('Próxima x2 vai para a 3', /Cena 3 de 30/.test(await pos('nav-cenas-pos')) && await foco() === 'nav-cenas-prox', await foco());
  t.conferir('fala a cena nova', /Cena 3 de 30: Cena 3/.test(await ev(() => $('status').textContent)), await ev(() => $('status').textContent));
  await pg.locator('#nav-cenas-ant').click(); await pg.waitForTimeout(100);
  t.conferir('Anterior volta para a 2', /Cena 2 de 30/.test(await pos('nav-cenas-pos')));
  await pg.locator('#nav-cenas-ant').click(); await pg.locator('#nav-cenas-ant').click(); await pg.waitForTimeout(100);
  t.conferir('na primeira diz que já é a primeira', /primeira cena/.test(await ev(() => $('status').textContent)) && /Cena 1 de 30/.test(await pos('nav-cenas-pos')));
  // Ir para o número
  await pg.locator('#nav-cenas-ir').click(); await pg.fill('#pg-valor', '17'); await pg.locator('#pg-ok').click().catch(async () => { await ev(() => { $('pergunta').returnValue = 'ok'; $('pergunta').close(); }); });
  await pg.waitForTimeout(300);
  t.conferir('Ir para 17', /Cena 17 de 30/.test(await pos('nav-cenas-pos')) && await foco() === 'clipe-f17', [await pos('nav-cenas-pos'), await foco()]);
  await pg.locator('#nav-cenas-ir').click(); await pg.fill('#pg-valor', '99'); await ev(() => { $('pergunta').returnValue = 'ok'; $('pergunta').close(); }); await pg.waitForTimeout(300);
  t.conferir('número fora do limite é recusado', /vai de 1 a 30/.test(await ev(() => $('status').textContent)) && /Cena 17 de 30/.test(await pos('nav-cenas-pos')));

  // Selecionar várias cenas
  await pg.locator('#clipe-f17-acoes').click(); let r = await itens();
  t.conferir('Ações da cena trazem Selecionar várias', r.some(x => /Selecionar várias cenas/.test(x)), r);
  await pg.locator('#ap-lista button', { hasText: 'Selecionar várias' }).click(); await pg.waitForTimeout(250);
  t.conferir('modo seleção: 30 caixas, a atual já marcada', await pg.locator('#lista-clipes input[type=checkbox]').count() === 30 && await ev(() => $('nav-cenas-chk-f17').checked), await foco());
  t.conferir('foco na caixa da cena', await foco() === 'nav-cenas-chk-f17', await foco());
  await pg.locator('#nav-cenas-chk-f3').check(); await pg.locator('#nav-cenas-chk-f4').check();
  t.conferir('conta 3 marcadas', /3 de 30 marcadas/.test(await pos('nav-cenas-selstatus')), await pos('nav-cenas-selstatus'));
  await pg.locator('#nav-cenas-acoes-grupo').click(); r = await itens();
  t.conferir('ações em grupo de cenas fotos', r.length === 5 && /Mover para o começo/.test(r[0]) && /Mover para o fim/.test(r[1]) && /Duplicar/.test(r[2]) && /duração/.test(r[3]) && /Tirar do vídeo/.test(r[4]), r);
  await pg.locator('#ap-lista button', { hasText: 'Mover para o começo' }).click(); await pg.waitForTimeout(400);
  t.conferir('mandou as 3 para o começo, na ordem', await ev(() => P.clipes.slice(0, 4).map(c => c.id).join()) === 'f3,f4,f17,f1', await ev(() => P.clipes.slice(0, 4).map(c => c.id).join()));
  t.conferir('saiu da seleção sozinho', await pg.locator('#lista-clipes input[type=checkbox]').count() === 0);
  await pg.locator('#b-desfazer').click(); await pg.waitForTimeout(200);
  t.conferir('desfazer devolve a ordem', await ev(() => P.clipes.slice(0, 4).map(c => c.id).join()) === 'f1,f2,f3,f4');

  // seleção: marcar todas, duração, cancelar duração mantém seleção
  await pg.locator('#clipe-f17-acoes, #lista-clipes .proj-acoes').first().click(); await pg.locator('#ap-lista button', { hasText: 'Selecionar várias' }).click(); await pg.waitForTimeout(200);
  await pg.locator('#nav-cenas-todas').click(); await pg.waitForTimeout(100);
  t.conferir('marcar todas', /30 de 30/.test(await pos('nav-cenas-selstatus')));
  await pg.locator('#nav-cenas-acoes-grupo').click(); await pg.locator('#ap-lista button', { hasText: 'duração' }).click(); await pg.waitForTimeout(200);
  await ev(() => { $('pergunta').returnValue = ''; $('pergunta').close(); }); await pg.waitForTimeout(300);
  t.conferir('cancelar a duração mantém a seleção', await pg.locator('#lista-clipes input[type=checkbox]').count() === 30 && /30 de 30/.test(await pos('nav-cenas-selstatus')));
  await pg.locator('#nav-cenas-acoes-grupo').click(); await pg.locator('#ap-lista button', { hasText: 'duração' }).click(); await pg.waitForTimeout(200);
  await pg.fill('#pg-valor', '5'); await ev(() => { $('pergunta').returnValue = 'ok'; $('pergunta').close(); }); await pg.waitForTimeout(400);
  t.conferir('duração de todas virou 5 s', await ev(() => P.clipes.every(c => c.fim - c.ini === 5000)), await ev(() => P.clipes[0].fim));
  // apagar 2 marcadas
  await pg.locator('#clipe-f1-acoes, #lista-clipes .proj-acoes').first().click(); await pg.locator('#ap-lista button', { hasText: 'Selecionar várias' }).click(); await pg.waitForTimeout(200);
  await pg.locator('#nav-cenas-chk-f2').check();
  await pg.locator('#nav-cenas-acoes-grupo').click(); await pg.locator('#ap-lista button', { hasText: 'Tirar do vídeo' }).click(); await pg.waitForTimeout(400);
  t.conferir('apagou 2 de 30', await ev(() => P.clipes.length) === 28, await ev(() => P.clipes.length));
  await pg.locator('#b-desfazer').click(); await pg.waitForTimeout(200);
  t.conferir('desfazer traz as 2 de volta', await ev(() => P.clipes.length) === 30);
  // nenhuma marcada
  await pg.locator('#lista-clipes .proj-acoes').first().click(); await pg.locator('#ap-lista button', { hasText: 'Selecionar várias' }).click(); await pg.waitForTimeout(200);
  await pg.locator('#nav-cenas-nenhuma').click(); await pg.locator('#nav-cenas-acoes-grupo').click(); await pg.waitForTimeout(100);
  t.conferir('sem marcadas avisa', /Nenhuma marcada/.test(await ev(() => $('status').textContent)) && !(await ev(() => $('acoes-projeto').open)));
  await pg.locator('#nav-cenas-sair').click(); await pg.waitForTimeout(200);
  t.conferir('sair volta ao modo uma por vez', await pg.locator('#lista-clipes input[type=checkbox]').count() === 0 && await pg.locator('#lista-clipes button').count() === 5);

  // Fotos: mesma lista, 5 botões
  await ev(() => selecionarAba('fotos', false)); await pg.waitForTimeout(150);
  t.conferir('fotos: 5 botões com 30 fotos', await pg.locator('#lista-fotos-projeto button').count() === 5, await pg.locator('#lista-fotos-projeto button').count());
  await pg.locator('#nav-fotos-ir').click(); await pg.fill('#pg-valor', '30'); await ev(() => { $('pergunta').returnValue = 'ok'; $('pergunta').close(); }); await pg.waitForTimeout(300);
  t.conferir('Ir para a foto 30', /Foto 30 de 30/.test(await pos('nav-fotos-pos')), await pos('nav-fotos-pos'));
  await pg.locator('#nav-fotos-prox').click(); await pg.waitForTimeout(100);
  t.conferir('na última diz que já é a última', /última foto/.test(await ev(() => $('status').textContent)));
  await t.fim();
});

#!/usr/bin/env node
// Guia de criação (4.2): projeto novo sem pergunta, "O que falta?", Exportar na barra, Continuar, Fazer um vídeo e dicas.
'use strict';
const { rodar } = require('./ajuda-teste.js');
const cena = (id, extra) => Object.assign({ id, uri: 'u' + id, origem: 'gravado', ini: 0, fim: 4000, fonteDur: 4000, textos: [], volume: 100 }, extra || {});
rodar('Guia de criação', async t => {
  const pg = await t.abrir([
    { id: 'a', nome: 'Meu projeto', clipes: [cena('c1'), cena('c2'), cena('c3')], musica: null },
    { id: 'v', nome: 'Vazio', clipes: [], musica: null }
  ], () => ({ tocarProjeto: j => { window.__tocou = JSON.parse(j); }, pararProjeto: () => { window.__parou = true; } }));
  const ev = f => pg.evaluate(f);
  const foco = () => ev(() => document.activeElement.id);
  const fala = async () => { await pg.waitForTimeout(150); return ev(() => $('status').textContent); };
  const rotulos = () => pg.locator('#ap-lista button').allTextContents();

  // Continuar: sem último projeto fica escondido; com último, mostra o nome
  t.conferir('Continuar escondido sem último projeto', await ev(() => $('b-porta-continuar').hidden));
  await ev(() => { CFG.ultimoProjeto = 'a'; desenharInicio(); });
  t.conferir('Continuar mostra o nome', await ev(() => !$('b-porta-continuar').hidden && /^Continuar: Meu projeto/.test($('b-porta-continuar').textContent)), await ev(() => $('b-porta-continuar').textContent));
  await ev(() => { abasGuardadas.a = 'audio'; });
  await pg.locator('#b-porta-continuar').click();
  t.conferir('Continuar abre na aba onde parou', await ev(() => telaAtual === 'projeto' && P.id === 'a' && abaAtual === 'audio'), await ev(() => abaAtual));

  // O que falta? com projeto sem música e sem texto
  await pg.locator('#b-pr-faltando').click();
  let r = await rotulos();
  t.conferir('janela diz o estado', await ev(() => /3 cenas.*sem áudio nenhum.*sem texto/.test($('ap-titulo').textContent)), await ev(() => $('ap-titulo').textContent));
  t.conferir('sugere música, texto, ouvir e exportar', /Colocar uma música/.test(r[0]) && r.some(x => /texto/.test(x)) && r.some(x => /Ouvir/.test(x)) && /Exportar/.test(r[r.length - 1]), r);
  await pg.locator('#ap-lista button', { hasText: 'Colocar uma música' }).click(); await pg.waitForTimeout(300);
  t.conferir('o passo leva ao botão certo', await foco() === 'b-aud-adicionar', await foco());

  // Exportar na barra
  await pg.locator('#b-pr-exportar').click();
  t.conferir('Exportar da barra abre a tela de exportar', await ev(() => telaAtual === 'exportar'), await ev(() => telaAtual));
  await ev(() => abrirProjeto(projetos.find(p => p.id === 'a')));

  // projeto vazio: O que falta? e Exportar recusam com motivo
  await ev(() => abrirProjeto(projetos.find(p => p.id === 'v')));
  await pg.locator('#b-pr-exportar').click();
  t.conferir('Exportar vazio fala o motivo', /vazio/.test(await fala()), await fala());
  await pg.locator('#b-pr-faltando').click();
  r = await rotulos();
  t.conferir('vazio: sugere trazer, gravar, montagem', /Trazer/.test(r[0]) && /Gravar/.test(r[1]) && /Montagem/.test(r[2]), r);
  await pg.locator('#ap-cancelar').click(); await pg.waitForTimeout(200);
  t.conferir('cancelar devolve o foco', await foco() === 'b-pr-faltando', await foco());

  // projeto novo sem pergunta, na aba Mídia
  await ev(() => { desenharInicio(); mostrar('projetos'); });
  const antes = await ev(() => projetos.length);
  await pg.locator('#b-projeto-criar').click(); await pg.waitForTimeout(300);
  t.conferir('criou sem janela de nome', await ev(() => projetos.length) === antes + 1 && !(await ev(() => $('pergunta').open)));
  t.conferir('abre na aba Vídeo no primeiro botão', await ev(() => abaAtual) === 'video' && await foco() === 'b-pr-importar', [await ev(() => abaAtual), await foco()]);
  t.conferir('nome automático', await ev(() => /^Vídeo de \d+\/\d+ às \d+h\d\d$/.test(P.nome)), await ev(() => P.nome));

  // Fazer um vídeo
  await ev(() => { mostrar('inicio'); });
  await pg.locator('#b-porta-fazer').click();
  r = await rotulos();
  t.conferir('Fazer um vídeo: 4 caminhos', r.length === 4 && /Fotos e vídeos/.test(r[0]) && /Gravar/.test(r[1]) && /IA/.test(r[2]) && /exemplo/.test(r[3]), r);
  await pg.locator('#ap-lista button').nth(0).click(); await pg.waitForTimeout(500);
  t.conferir('abre a montagem em projeto novo', await ev(() => telaAtual) === 'montagem' && await foco() === 'b-mt-escolher', [await ev(() => telaAtual), await foco()]);

  // Dicas: uma vez por aba, desligáveis
  await ev(() => { CFG.dicasVistas = {}; CFG.dicas = 'sim'; abrirProjeto(projetos.find(p => p.id === 'a')); selecionarAba('audio', true); });
  await pg.waitForTimeout(1500);
  t.conferir('dica da aba Áudio falada', /Áudio: até seis faixas/.test(await ev(() => $('status').textContent)), await ev(() => $('status').textContent));
  await ev(() => { $('status').textContent = ''; selecionarAba('linha', false); selecionarAba('audio', false); });
  await pg.waitForTimeout(1500);
  t.conferir('dica não repete', !/Áudio: até seis/.test(await ev(() => $('status').textContent)));
  await ev(() => { CFG.dicas = 'nao'; CFG.dicasVistas = {}; $('status').textContent = ''; selecionarAba('video', false); });
  await pg.waitForTimeout(1500);
  t.conferir('dicas desligadas', !/Vídeo: grave/.test(await ev(() => $('status').textContent)));

  // Ouvir só as emendas, todas em fila
  await ev(() => { abrirProjeto(projetos.find(p => p.id === 'a')); selecionarAba('video', false); });
  await pg.locator('#b-emendas').click(); await pg.waitForTimeout(200);
  const m = await ev(() => ({ n: __tocou.clipes.length, ini2: __tocou.clipes[1].ini, fim2: __tocou.clipes[1].fim, ini1: __tocou.clipes[0].ini, fim1: __tocou.clipes[0].fim, rot: $('b-emendas').textContent, tocando: projetoTocandoAgora }));
  t.conferir('2 emendas viram 4 pedaços de 2 s', m.n === 4 && m.ini1 === 2000 && m.fim1 === 4000 && m.ini2 === 0 && m.fim2 === 2000 && m.tocando && /Parar/.test(m.rot), m);
  await ev(() => window.projetoPosicao(500)); await pg.waitForTimeout(150);
  t.conferir('fala a emenda 1', /Emenda 1 de 2, entre a cena 1 e a 2/.test(await ev(() => $('status').textContent)), await ev(() => $('status').textContent));
  await ev(() => window.projetoPosicao(4500)); await pg.waitForTimeout(150);
  t.conferir('fala a emenda 2', /Emenda 2 de 2, entre a cena 2 e a 3/.test(await ev(() => $('status').textContent)), await ev(() => $('status').textContent));
  await pg.locator('#b-emendas').click(); await pg.waitForTimeout(200);
  t.conferir('parar volta o rótulo', await ev(() => !projetoTocandoAgora && /Ouvir só as emendas/.test($('b-emendas').textContent) && __parou === true));
  // Continuar no último item
  await ev(() => { abrirClipe(1); mostrar('inicio'); CFG.ultimoProjeto = 'a'; desenharInicio(); });
  await pg.locator('#b-porta-continuar').click(); await pg.waitForTimeout(300);
  t.conferir('Continuar volta ao último item mexido', await foco() === 'clipe-c2', await foco());
});

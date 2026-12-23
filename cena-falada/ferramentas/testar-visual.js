#!/usr/bin/env node
// Prévia fixa, linha do tempo desenhada, ferramentas da cena, peças do leitor de tela e Tela limpa (web/js/visual.js).
// Duas páginas: "app" (ponte falsa, com as peças nativas) e "navegador" (sem ponte, teclado e ARIA).
'use strict';
const { rodar, URL } = require('./ajuda-teste.js');
const { projetos } = require('./fixtures.js');

// Na página: tudo que o leitor de tela encontra dentro da parte visual (prévia, linha do tempo e quadro).
function itensDoLeitor() {
  const r = [];
  const anda = e => {
    if (e.getAttribute('aria-hidden') === 'true' || e.hidden || getComputedStyle(e).display === 'none' || getComputedStyle(e).visibility === 'hidden') return;
    if (e.matches('button, input, select, a, [tabindex], [role=button], [role=slider], img')) { r.push(e.id || e.className); return; }
    if ([...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim())) r.push('texto: ' + e.textContent.trim());
    [...e.children].forEach(anda);
  };
  ['palco', 'vp'].forEach(id => anda(document.getElementById(id)));
  return r;
}
const tabulaveis = () => [...document.querySelectorAll('#palco *, #vp *')].filter(e => e.tabIndex >= 0 && e.getClientRects().length).map(e => e.id);

rodar('Parte visual', async t => {
  const pg = await t.abrir(projetos(), () => {
    window.__c = {};
    const g = n => (...a) => { (window.__c[n] = window.__c[n] || []).push(a); return ''; };
    const o = { miniaturas: (id, uri, a, b, n) => setTimeout(() => window.miniaturas(id, Array(n).fill('')), 5) };
    for (const n of ['pecasAtualizar', 'cenaPrevia', 'tocarProjeto', 'pausarProjeto', 'pararProjeto', 'projetoIrPara', 'palco', 'fecharTocador', 'abrirCursorProjeto', 'rodaAtualizar']) o[n] = g(n);
    return o;
  });
  await pg.setViewportSize({ width: 393, height: 830 });
  const ev = (f, a) => pg.evaluate(f, a), espera = ms => pg.waitForTimeout(ms);
  const est = () => ev(() => Visual.estado());
  const ultimo = n => ev(n => { const l = window.__c[n] || []; return l.length ? l[l.length - 1] : null; }, n);
  const cenaPrevia = async () => JSON.parse((await ultimo('cenaPrevia'))[0]);
  const fala = () => ev(() => document.getElementById('aviso-visivel').textContent);
  const caixa = sel => pg.locator(sel).first().boundingBox();

  await ev(() => abrirProjeto(projetos.find(p => p.id === 'rico'))); await espera(200);
  // rico: c1 5 s, c2 foto 3 s, c3 8 s a 2x = 4 s, c4 4 s; total 16 s
  // 1. prévia fixa
  t.conferir('prévia no alto da tela', (await caixa('#palco')).y === 0 && (await caixa('#palco')).height >= 150);
  const antesRolar = await caixa('#vp-faixa');
  await ev(() => { document.getElementById('tela-projeto').scrollTop = 300; });
  t.conferir('a prévia e a linha não rolam com a tela', (await caixa('#vp-faixa')).y === antesRolar.y);
  await ev(() => { document.getElementById('tela-projeto').scrollTop = 0; });
  t.conferir('o Android recebe a área da prévia', (await ultimo('palco'))[0] === 'video', await ultimo('palco'));

  // 2 e 3. desenho
  const larg = await pg.locator('.vp-cena').evaluateAll(l => l.map(e => parseFloat(e.style.width)));
  t.conferir('largura pela duração', larg.length === 4 && Math.abs(larg[0] / larg[1] - 5 / 3) < 0.05 && Math.abs(larg[2] - larg[3]) < 0.5, larg);
  t.conferir('marcador na régua', (await pg.locator('.vp-marca').count()) === 1);
  t.conferir('barras de música, voz e texto', (await pg.locator('.vp-narracao .vp-barra').count()) === 2 && (await pg.locator('.vp-sons .vp-barra').count()) === 1 && (await pg.locator('.vp-textos .vp-barra').count()) === 1);
  const barraVoz = await ev(() => { const b = document.querySelector('.vp-narracao .vp-barra'), c = document.getElementById('vp-conteudo'); return parseFloat(b.style.left) / c.clientWidth; });
  t.conferir('a voz começa em 1 de 16 segundos', Math.abs(barraVoz - 1 / 16) < 0.005, barraVoz);

  // 6. leitor de tela no app: a página não mostra nada, as peças nativas são duas
  t.conferir('no app, a página não dá nenhum item ao TalkBack na parte visual', (await ev(itensDoLeitor)).length === 0, await ev(itensDoLeitor));
  t.conferir('no app, nada tabulável no desenho', (await ev(tabulaveis)).length === 0, await ev(tabulaveis));
  let pecas = (await est()).pecas;
  t.conferir('duas peças nativas', pecas && Object.keys(pecas).join() === 'previa,linha', pecas);
  t.conferir('nome da prévia', /^Prévia, cena 1 de 4, 0 segundos$/.test(pecas.previa.nome), pecas.previa.nome);
  t.conferir('ações da prévia', pecas.previa.acoes.map(a => a.nome).join() === 'Tocar,Cena anterior,Próxima cena,Dividir aqui,Pôr marcador,Onde estou', pecas.previa.acoes);
  t.conferir('a linha é ajustável', pecas.linha.max === 16000 && pecas.linha.pos === 0 && /0 segundos de 16 segundos/.test(pecas.linha.estado), pecas.linha);
  t.conferir('peças em cima do desenho, sem sobrepor', pecas.previa.y === 0 && pecas.linha.y === Math.round(antesRolar.y) && pecas.previa.h <= pecas.linha.y + 1, pecas);

  await ev(() => Visual.passo(1)); await espera(80);
  let c = await cenaPrevia();
  t.conferir('deslizar anda um passo e toca o pedacinho', (await est()).agulha === 1000 && c.tocar === true && c.q === 1000, c);
  t.conferir('o pedacinho leva a voz e a música', c.sons.length === 2 && c.sons.some(s => s.uri.includes('voz') && s.ms === 0), c.sons);
  t.conferir('fala o tempo', /^1 segundo/.test(await fala()), await fala());
  await ev(() => Visual.fazer('cena-prox')); await espera(80);
  t.conferir('próxima cena', (await est()).agulha === 5000 && (await est()).cena === 1);
  c = await cenaPrevia();
  t.conferir('foto na prévia, sem abrir vídeo', c.foto === true && await pg.locator('#vp-foto').isVisible(), c);
  await ev(() => Visual.ir(9000)); c = await cenaPrevia();
  t.conferir('cena a 2 vezes: ponto certo da gravação', c.q === 2000 && c.vel === 2, c);
  t.conferir('a lista mostra a cena da agulha', await ev(() => navCenas.atualId) === 'c3');
  await ev(() => document.getElementById('nav-cenas-ant').click()); await espera(60);
  t.conferir('Cena anterior na lista leva a agulha', (await est()).agulha === 5000);
  await ev(() => Visual.fazer('onde')); await espera(80);
  t.conferir('Onde estou diz agulha, cena e som', /Agulha aos 5 segundos.*Cena 2 de 4.*não tem som.*2 faixas/.test(await fala()), await fala());
  await ev(() => { Visual.ir(9000); Visual.fazer('marcar'); }); await espera(60);
  t.conferir('pôr marcador', await ev(() => P.marcadores.some(m => m.pos === 9000)) && (await pg.locator('.vp-marca').count()) === 2);
  await ev(() => { Visual.ir(2000); Visual.fazer('dividir'); }); await espera(80);
  t.conferir('dividir aqui, e a agulha fica na segunda parte', await ev(() => P.clipes.length === 5 && P.clipes[0].fim === 2000 && P.clipes[1].ini === 2000) && (await est()).cena === 1, await est());
  await ev(() => { desfazer(); desenharProjeto(); }); await espera(60);
  t.conferir('desfazer volta o desenho', (await pg.locator('.vp-cena').count()) === 4);
  await ev(() => janelaAcoes('Teste', [['a', () => {}]])); await espera(60);
  t.conferir('com janela aberta, as peças somem', (await est()).pecas === null);
  await ev(() => document.getElementById('ap-cancelar').click()); await espera(60);
  t.conferir('fechou a janela, as peças voltam', !!(await est()).pecas);

  // tocar a partir da agulha
  await ev(() => { Visual.ir(6000); Visual.tocar(); }); await espera(80);
  t.conferir('toca a partir da agulha', JSON.parse((await ultimo('tocarProjeto'))[0]).inicio === 6000);
  t.conferir('a prévia vira Pausar', (await est()).pecas.previa.acoes[0].nome === 'Pausar');
  await ev(() => window.projetoPosicao(8500)); await espera(30);
  t.conferir('tocando, a agulha anda', (await est()).agulha === 8500 && (await est()).cena === 2);
  await ev(() => Visual.passo(1)); await espera(30);
  t.conferir('mover tocando pula sem parar', (await ultimo('projetoIrPara'))[0] === 9500 && await ev(() => projetoTocandoAgora));
  await ev(() => Visual.tocar()); await espera(30);
  t.conferir('pausa', (await ultimo('pausarProjeto'))[0] === true && (await est()).pecas.previa.acoes[0].nome === 'Continuar');
  await ev(() => document.getElementById('b-mini-parar').click()); await espera(80);
  t.conferir('parar deixa a agulha onde estava', (await est()).agulha === 9500, await est());
  await ev(() => { Visual.tocar(); window.projetoAcabou(); });
  t.conferir('no fim, o próximo Tocar recomeça', (await est()).agulha === 16000 && await ev(() => Visual.inicioParaTocar()) === 0);
  await ev(() => { Visual.ir(3000); document.getElementById('b-cursor-projeto').click(); });
  t.conferir('o cursor nativo abre no ponto da agulha', JSON.parse((await ultimo('abrirCursorProjeto'))[0]).pos === 3000);

  // 2. dedo na linha
  const rol = await caixa('#vp-rolagem'), yCena = rol.y + 45, x = ms => rol.x + rol.width * ms / 16000;
  await pg.mouse.click(x(6500), yCena); await espera(60);
  t.conferir('tocar seleciona a cena', (await est()).cena === 1 && Math.abs((await est()).agulha - 6500) < 60, await est());
  await pg.mouse.move(x(6500), yCena); await pg.mouse.down(); await pg.mouse.move(x(9000), yCena, { steps: 4 }); await pg.mouse.move(x(14000), yCena, { steps: 4 }); await pg.mouse.up(); await espera(60);
  t.conferir('arrastar move a agulha', Math.abs((await est()).agulha - 14000) < 60 && (await est()).cena === 3, await est());
  // 5. borda
  const borda = async (qual, d) => { const b = await caixa('.vp-cena.sel .vp-borda.' + qual); const bx = qual === 'fim' ? b.x + b.width - 4 : b.x + 4; await pg.mouse.move(bx, yCena); await pg.mouse.down(); await pg.mouse.move(bx + d / 2, yCena); await pg.mouse.move(bx + d, yCena); await pg.mouse.up(); await espera(80); };
  await borda('fim', -rol.width / 16);
  t.conferir('arrastar a borda corta 1 segundo do fim', Math.abs(await ev(() => P.clipes[3].fim) - 3000) < 60, await ev(() => P.clipes[3].fim));
  await ev(() => { desfazer(); desenharProjeto(); Visual.ir(100); }); await espera(60);
  await borda('ini', rol.width / 16);
  t.conferir('borda do começo corta e puxa o marcador', Math.abs(await ev(() => P.clipes[0].ini) - 1000) < 60 && Math.abs(await ev(() => P.marcadores[0].pos) - 1500) < 60, await ev(() => [P.clipes[0].ini, P.marcadores]));
  await ev(() => { desfazer(); desenharProjeto(); Visual.ir(13000); }); await espera(60);
  await borda('fim', 200);
  t.conferir('a borda não passa do fim da gravação', await ev(() => P.clipes[3].fim) === 4000);
  // pinça
  await ev(() => { const r = document.getElementById('vp-rolagem'), b = r.getBoundingClientRect(), e = (tipo, id, x) => r.dispatchEvent(new PointerEvent(tipo, { pointerId: id, clientX: b.left + x, clientY: b.top + 40, pointerType: 'touch', bubbles: true }));
    window.__antes = Visual.posicao(); e('pointerdown', 11, 150); e('pointerdown', 12, 200); e('pointermove', 12, 250); e('pointerup', 12, 250); e('pointerup', 11, 150); });
  t.conferir('pinça dá zoom e não mexe na agulha', Math.abs((await est()).zoom - 2) < 0.01 && await ev(() => Visual.posicao() === window.__antes), await est());
  t.conferir('o zoom não alarga a página', await ev(() => document.documentElement.scrollWidth <= innerWidth));
  await ev(() => { Visual.fazer('zoom-menos'); Visual.fazer('zoom-menos'); });
  t.conferir('afastar por ação volta à linha inteira', (await est()).zoom === 1);
  await ev(() => { Visual.fazer('passo-mais'); });
  t.conferir('passo maior', (await est()).passo === 5000); await ev(() => Visual.fazer('passo-menos'));

  // 4. ferramentas
  const nomes = await pg.locator('#vp-ferramentas button:visible').allTextContents();
  t.conferir('seis ferramentas com nome escrito', nomes.map(s => s.trim()).join() === 'Cortar,Dividir,Volume,Velocidade,Texto,Efeito', nomes);
  await ev(() => Visual.ir(2000)); await pg.click('#vp-cortar'); await espera(100);
  t.conferir('Cortar abre as escolhas', /Começar a cena aqui \(tira 2 segundos/.test((await pg.locator('#ap-lista button').allTextContents())[0]));
  await pg.locator('#ap-lista button').nth(1).click(); await espera(80);
  t.conferir('terminar aqui corta na agulha', await ev(() => P.clipes[0].fim) === 2000);
  t.conferir('e a cena cortada continua escolhida', (await est()).cena === 0, await est());
  await ev(() => { desfazer(); desenharProjeto(); });
  for (const [id, foco] of [['volume', 'cl-volume'], ['velocidade', 'cl-velocidade'], ['efeito', 'cl-filtro']]) {
    await ev(() => Visual.ir(9000)); await pg.click('#vp-' + id); await espera(150);
    t.conferir('ferramenta ' + id + ' abre a cena certa no controle', await ev(() => telaAtual + iClipe + document.activeElement.id) === 'clipe2' + foco, await ev(() => telaAtual + iClipe + document.activeElement.id));
    t.conferir('fora do projeto, as peças somem (' + id + ')', (await est()).pecas === null);
    await ev(() => document.getElementById('b-voltar-clipe').click()); await espera(100);
    t.conferir('voltar mantém a agulha (' + id + ')', (await est()).agulha === 9000, await est());
  }
  await pg.click('#vp-texto'); await espera(120);
  t.conferir('Texto começa na agulha', await ev(() => telaAtual === 'texto' && textoEm) === 2000);
  await ev(() => { mostrar('clipe'); document.getElementById('b-voltar-clipe').click(); }); await espera(80);
  await ev(() => Visual.ir(5500)); await pg.click('#vp-volume'); await espera(80);
  t.conferir('foto não tem volume: avisa e fica', await ev(() => telaAtual) === 'projeto' && /é uma foto/.test(await fala()), await fala());

  // 7. Tela limpa
  const visiveis = () => pg.locator('#tela-projeto button:visible').evaluateAll(l => l.map(e => e.id));
  await ev(() => { selecionarAba('linha', false); const c = document.getElementById('cf-limpa'); c.checked = true; c.onchange(); }); await espera(60);
  let v = await visiveis();
  t.conferir('Tela limpa tira o ocasional', !v.some(i => ['b-multi-cenas', 'b-lista-falada'].includes(i) || i.startsWith('vp-')), v);
  t.conferir('Tela limpa deixa o de toda hora', ['b-mini-tocar', 'b-cursor-projeto', 'b-pr-exportar', 'clipe-c2', 'nav-cenas-prox'].every(i => v.includes(i)), v);
  let roda = (await ev(() => Roda.acoes())).map(a => a.nome);
  for (const n of ['Cortar a cena', 'Dividir a cena na agulha', 'Volume da cena', 'Velocidade da cena', 'Colocar um texto na agulha', 'Efeitos da cena', 'Marcar várias cenas e mexer nelas de uma vez', 'Ler a linha do tempo inteira', 'Ouvir só as emendas, uma depois da outra', 'Ferramentas de áudio']) t.conferir('na roda: ' + n, roda.includes(n), roda);
  await ev(() => document.getElementById('clipe-c2').focus());
  roda = await ev(() => Roda.acoes());
  t.conferir('a roda cabe no botão nativo (32)', roda.length <= 32, roda.length);
  t.conferir('sem ação repetida na roda', new Set(roda.map(a => a.id)).size === roda.length && new Set(roda.map(a => a.nome)).size === roda.length);
  await ev(() => { selecionarAba('audio', false); }); v = await visiveis();
  t.conferir('Adicionar áudio fica, ferramentas saem', v.includes('b-aud-adicionar') && !v.includes('b-aud-ferramentas'), v);
  await ev(() => Roda.fazer('oc-b-aud-ferramentas')); await espera(80);
  await ev(() => document.getElementById('ap-cancelar').click()); await espera(150);
  t.conferir('cancelar não perde o foco num botão recolhido', await ev(() => document.activeElement.id) === 'h-audio', await ev(() => document.activeElement.id));
  await ev(() => { const c = document.getElementById('cf-roda'); c.checked = false; c.onchange(); }); v = await visiveis();
  t.conferir('sem a roda, os botões voltam', v.includes('b-aud-ferramentas') && v.includes('vp-cortar'), v);
  await ev(() => { const c = document.getElementById('cf-roda'); c.checked = true; c.onchange(); const d = document.getElementById('cf-limpa'); d.checked = false; d.onchange(); selecionarAba('linha', false); });

  // tudo apagado e imagem desligada
  await ev(() => { document.getElementById('cf-imagem').value = 'nao'; document.getElementById('cf-imagem').onchange(); }); await espera(60);
  t.conferir('Imagem na tela desligada volta ao layout de antes', !(await pg.locator('#vp').isVisible()) && !(await pg.locator('#palco').isVisible()) && !(await pg.locator('#vp-cortar').isVisible()) && await ev(() => getComputedStyle(document.getElementById('tela-projeto')).position) === 'static');
  t.conferir('e as peças nativas somem', (await est()).pecas === null);
  await ev(() => { document.getElementById('b-cursor-projeto').click(); });
  t.conferir('e o cursor abre do começo, como antes', JSON.parse((await ultimo('abrirCursorProjeto'))[0]).pos === 0);
  await ev(() => { document.getElementById('cf-imagem').value = 'sim'; document.getElementById('cf-imagem').onchange(); }); await espera(60);
  await ev(() => { for (const c of P.clipes.slice()) apagarCena(c.id); }); await espera(100);
  t.conferir('sem cenas, a prévia sai', !(await pg.locator('#vp').isVisible()) && (await est()).pecas === null);
  await ev(() => abrirProjeto(projetos.find(p => p.id === 'antigo'))); await espera(100);
  t.conferir('projeto antigo: música numa faixa própria', (await pg.locator('.vp-musica .vp-barra').count()) === 1);

  // navegador, teclado e NVDA
  await pg.context().close();
  const nav = await t.abrir(projetos());
  await nav.addInitScript(() => { delete window.Android; }); await nav.goto(URL);
  await nav.setViewportSize({ width: 900, height: 700 });
  const en = (f, a) => nav.evaluate(f, a);
  await en(() => abrirProjeto(projetos.find(p => p.id === 'rico'))); await nav.waitForTimeout(150);
  t.conferir('navegador: só a prévia e a agulha', (await en(itensDoLeitor)).join() === 'vp-previa,vp-agulha', await en(itensDoLeitor));
  t.conferir('navegador: prévia com nome', await nav.locator('#vp-previa').getAttribute('aria-label') === 'Prévia, cena 1 de 4, 0 segundos');
  await nav.focus('#vp-agulha'); await nav.keyboard.press('ArrowRight'); await nav.keyboard.press('ArrowUp');
  t.conferir('setas movem a agulha', await en(() => Visual.posicao()) === 2000 && /^2 segundos, cena 1 de 4$/.test(await nav.locator('#vp-agulha').getAttribute('aria-valuetext')));
  await nav.keyboard.press('PageUp');
  t.conferir('Page Up vai para a próxima cena', await en(() => Visual.posicao()) === 5000);
  await nav.keyboard.press('End'); t.conferir('End vai ao fim', await en(() => Visual.posicao()) === 16000);
  t.conferir('o foco fica na agulha', await en(() => document.activeElement.id) === 'vp-agulha');
  await nav.keyboard.press('Home');
  await nav.dispatchEvent('#vp-previa', 'contextmenu'); await nav.waitForTimeout(120);
  t.conferir('tecla de menu abre as ações da prévia', (await nav.locator('#ap-lista button').allTextContents()).join() === 'Tocar,Cena anterior,Próxima cena,Dividir aqui,Pôr marcador,Onde estou');
  await nav.locator('#ap-cancelar').click(); await nav.waitForTimeout(150);
  t.conferir('fechar devolve o foco à prévia', await en(() => document.activeElement.id) === 'vp-previa');
  const pal = await nav.locator('#palco').boundingBox(), tela = await nav.locator('#tela-projeto').boundingBox();
  t.conferir('deitado: imagem à esquerda, resto à direita', pal.x + pal.width <= tela.x + 1 && tela.y === 0 && tela.height === 700, { pal, tela });
});

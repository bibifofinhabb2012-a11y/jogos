#!/usr/bin/env node
// Modo enxuto (web/js/enxuto.js): tela do projeto em 9 itens, linha do tempo falante com a imagem desligada, menus,
// Adicionar no ponto da agulha, Ações com desfazer e repetir, e desligado sem rastro.
// Com --capturas <pasta>, guarda uma imagem por tela (393 x 830, escala 1).
'use strict';
const { rodar } = require('./ajuda-teste.js');
const { projetos } = require('./fixtures.js');
const iCap = process.argv.indexOf('--capturas'), PASTA = iCap > 0 ? process.argv[iCap + 1] : '';

const ponte = () => {
  window.__c = {};
  const g = n => (...a) => { (window.__c[n] = window.__c[n] || []).push(a); return ''; };
  const o = {};
  for (const n of ['pecasAtualizar', 'pecasFocar', 'cenaPrevia', 'tocarProjeto', 'pausarProjeto', 'pararProjeto', 'palco', 'rodaAtualizar', 'escolherVideo', 'escolherVideos', 'escolherMusica', 'escolherAudio', 'abrirCursorProjeto']) o[n] = g(n);
  return o;
};
// Na página: o que o leitor de tela encontra na tela aberta, na ordem.
function itens() {
  const r = [];
  const anda = e => {
    const s = getComputedStyle(e);
    if (e.getAttribute('aria-hidden') === 'true' || e.hidden || s.display === 'none' || s.visibility === 'hidden') return;
    if (e.matches('button, input, select, a, h1, h2, h3, [role=button], [role=slider]')) { r.push(e.id || e.tagName); return; }
    if ([...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim())) r.push('texto: ' + e.textContent.trim().slice(0, 40));
    [...e.children].forEach(anda);
  };
  ['palco', 'vp', 'tela-projeto', 'roda-pagina'].forEach(i => { const e = document.getElementById(i); if (e) anda(e); });
  return r;
}
const NOVE = ['t-projeto', 'en-barra', 'en-item', 'en-voltar', 'en-avancar', 'en-tocar', 'en-adicionar', 'en-exportar', 'en-acoes'];

rodar('Modo enxuto', async t => {
  const ferramentas = pg => {
    const ev = (f, a) => pg.evaluate(f, a), espera = ms => pg.waitForTimeout(ms);
    return {
      ev, espera,
      fala: () => ev(() => document.getElementById('aviso-visivel').textContent),
      calar: () => ev(() => { document.getElementById('aviso-visivel').textContent = ''; }),
      ultimo: n => ev(n => { const l = window.__c[n] || []; return l.length ? l[l.length - 1] : null; }, n),
      pecas: () => ev(() => { const l = window.__c.pecasAtualizar || []; const x = l.length ? l[l.length - 1][0] : ''; return x ? JSON.parse(x) : null; }),
      menu: () => ev(() => { const d = document.querySelector('dialog[open]'); return d ? [...d.querySelectorAll('button')].filter(b => b.getClientRects().length).map(b => b.textContent.trim()) : null; }),
      escolher: async re => {
        const achou = await ev(r => { const d = document.querySelector('dialog[open]'); const b = d && [...d.querySelectorAll('button')].find(b => new RegExp(r).test(b.textContent.trim())); if (b) b.click(); return !!b; }, re.source);
        t.conferir('opção ' + re.source, achou); await espera(60);
      },
      abrir: async (id, imagem) => { await ev(([id, im]) => { if (im) CFG.imagem = im; abrirProjeto(projetos.find(p => p.id === id)); }, [id, imagem]); await espera(250); },
      ir: ms => ev(ms => Visual.ir(ms), ms),
      cenas: () => ev(() => P.clipes.map(c => c.id)),
      foto: async nome => { if (PASTA) await pg.screenshot({ path: PASTA + '/' + nome + '.png' }); }
    };
  };

  // ---------- desligado: nada muda ----------
  {
    const pg = await t.abrir(projetos(), ponte), f = ferramentas(pg);
    await pg.setViewportSize({ width: 393, height: 830 });
    await f.abrir('rico', 'nao');
    const rastro = () => f.ev(() => ({ en: !!document.querySelector('[id^="en-"], #en'), classe: document.body.classList.contains('enxuto'), titulo: $('t-projeto').textContent, h1: $('t-projeto').getAttribute('aria-hidden') }));
    t.conferir('vem desligado', !(await f.ev(() => Enxuto.ligado())) && !(await f.ev(() => $('cf-enxuto').checked)));
    const r = await rastro();
    t.conferir('desligado, nada do modo na página', !r.en && !r.classe && r.h1 === null, r);
    t.conferir('desligado, título só com o nome', r.titulo === await f.ev(() => P.nome), r.titulo);
    await f.ev(() => { selecionarAba('audio', false); desenharProjeto(); selecionarAba('linha', false); });
    const antes = await f.ev(itens), html = await f.ev(() => $('tela-projeto').innerHTML);
    t.conferir('desligado, as abas estão lá', antes.length > 20, antes.length);
    t.conferir('desligado e sem imagem, sem peças nativas', !(await f.pecas()));
    // liga, usa e desliga: volta tudo
    await f.ev(() => Enxuto.ligar(true)); await f.espera(150);
    await f.ev(() => { Visual.passo(1); Enxuto.abrirPainel('audio'); }); await f.espera(100);
    await f.ev(() => { selecionarAba('linha', false); Visual.ir(0); Enxuto.ligar(false); }); await f.espera(600);
    t.conferir('ligar e desligar devolve os mesmos itens', JSON.stringify(await f.ev(itens)) === JSON.stringify(antes), (await f.ev(itens)).filter(x => !antes.includes(x)));
    const limpo = s => s.replace(/ (class|style|tabindex)="[^"]*"/g, '');
    const html2 = await f.ev(() => $('tela-projeto').innerHTML);
    t.conferir('ligar e desligar devolve a mesma página', limpo(html2) === limpo(html), (() => { const a = limpo(html), b = limpo(html2); let i = 0; while (i < a.length && a[i] === b[i]) i++; return [a.slice(i - 80, i + 80), b.slice(i - 80, i + 80)]; })());
    t.conferir('ligar e desligar não muda o projeto', await f.ev(() => JSON.stringify(P.clipes.map(c => c.id)) === '["c1","c2","c3","c4"]'));
    await f.ev(() => { CFG.imagem = 'sim'; abrirProjeto(P); }); await f.espera(200);
    const p = await f.pecas();
    t.conferir('desligado com imagem, as peças são prévia e linha', p && p.previa && p.linha && !p.titulo, p && Object.keys(p));
    await pg.close();
  }

  // ---------- app: peças nativas ----------
  for (const imagem of ['nao', 'sim']) {
    const pg = await t.abrir(projetos(), ponte), f = ferramentas(pg), n = ' (imagem ' + imagem + ')';
    await pg.setViewportSize({ width: 393, height: 830 });
    await f.ev(() => { CFG.enxuto = true; }); await f.abrir('rico', imagem); await f.espera(500);
    let p = await f.pecas();
    t.conferir('peças: título e linha, sem prévia' + n, p && p.titulo && p.linha && !p.previa, p);
    if (!p) { await pg.close(); continue; }
    t.conferir('título com nome, duração e cenas' + n, /, 16 segundos, 4 cenas$/.test(p.titulo.nome), p.titulo.nome);
    t.conferir('linha diz cena, tipo, tempo e o que toca junto' + n, /^Cena 1 de 4, vídeo, 5 segundos, .* juntos?$/.test(p.linha.estado), p.linha.estado);
    t.conferir('quatro ações na linha' + n, p.linha.acoes.map(a => a.nome).join('|') === 'Avançar|Voltar|Aumentar o passo, agora cena|Diminuir o passo', p.linha.acoes);
    const itensPagina = await f.ev(itens);
    t.conferir('app: 7 itens da página mais 2 nativos, 9 ao todo' + n, JSON.stringify(itensPagina) === JSON.stringify(NOVE.slice(2)), itensPagina);
    const cx = await pg.locator('#en-linha').boundingBox();
    t.conferir('a peça está sobre a linha' + n, Math.abs(p.linha.x - cx.x) < 2 && Math.abs(p.linha.y - cx.y) < 2 && p.linha.w > 80 && p.linha.h > 40, [p.linha, cx]);
    t.conferir('sem rolar de lado' + n, await f.ev(() => document.documentElement.scrollWidth <= innerWidth));
    t.conferir('os botões fixos cabem na tela' + n, await f.ev(() => { const r = $('en-fixos').getBoundingClientRect(); return r.top > 0 && r.bottom <= innerHeight + 1; }));
    t.conferir('alvos de toque grandes' + n, await f.ev(() => [...document.querySelectorAll('#en button, #en-fixos button')].every(b => { const r = b.getBoundingClientRect(); return r.width >= 48 && r.height >= 48; })));
    t.conferir('a prévia aparece só com a imagem' + n, (await f.ev(() => Visual.ligado())) === (imagem === 'sim'));
    t.conferir('sem roda nem recolhimento' + n, await f.ev(() => !document.body.classList.contains('tela-limpa') && !($('roda-pagina') && $('roda-pagina').getClientRects().length)));
    await f.foto('enxuto-imagem-' + imagem);

    // andar
    await f.ev(() => { window.__c.cenaPrevia = []; });
    await f.ev(() => Visual.passo(1)); await f.espera(150);
    t.conferir('um passo leva à cena 2' + n, (await f.pecas()).linha.pos === 5000 && /^Cena 2 de 4, foto, 3 segundos/.test((await f.pecas()).linha.estado), (await f.pecas()).linha);
    const som = await f.ultimo('cenaPrevia');
    t.conferir('toca o pedacinho com os sons do projeto' + n, !!som && Array.isArray(JSON.parse(som[0]).sons || JSON.parse(som[0]).faixas || null), som && Object.keys(JSON.parse(som[0])));
    t.conferir('fala a cena nova' + n, /Cena 2 de 4, foto/.test(await f.fala()), await f.fala());
    await f.ev(() => { Visual.passo(1); Visual.passo(1); Visual.passo(1); }); await f.espera(100);
    t.conferir('depois da última, o fim' + n, /^Fim do vídeo/.test((await f.pecas()).linha.estado), (await f.pecas()).linha.estado);
    await f.ev(() => Visual.passo(-1));
    t.conferir('voltar do fim: começo da última' + n, (await f.ev(() => Visual.posicao())) === 12000, await f.ev(() => Visual.posicao()));
    await f.ev(() => Visual.fazer('en-passo-menos')); await f.espera(100);
    t.conferir('diminuir o passo: 1 minuto' + n, /1 minuto/.test(await f.fala()), await f.fala());
    await f.ev(() => { for (let i = 0; i < 4; i++) Visual.fazer('en-passo-menos'); });
    t.conferir('chega em 1 segundo' + n, (await f.ev(() => Enxuto.estado().passo)) === 1000);
    await f.ir(2000); await f.ev(() => Visual.passo(1));
    t.conferir('passo de 1 segundo' + n, (await f.ev(() => Visual.posicao())) === 3000);
    await f.ev(() => { Visual.fazer('en-passo-menos'); Visual.fazer('en-passo-menos'); }); await f.espera(80);
    t.conferir('limite da escada falado' + n, /menor passo/.test(await f.fala()), await f.fala());
    await f.ev(() => { for (let i = 0; i < 9; i++) Visual.fazer('en-passo-mais'); });
    await f.ir(0); await f.ev(() => Visual.passo(1));
    t.conferir('passo por marcador' + n, (await f.ev(() => [Enxuto.estado().passo, Visual.posicao()])).join() === 'marcador,2500', await f.ev(() => Visual.posicao()));

    // menus: no máximo 6, mais o Cancelar
    await f.ir(1000); await f.ev(() => Visual.acoesDaCena()); await f.espera(80);
    let m = await f.menu();
    t.conferir('menu do vídeo, até 6' + n, m && m.length <= 7 && /^Dividir/.test(m[0]) && /começo/.test(m[1]) && /fim/.test(m[2]) && m.some(x => /Volume/.test(x)) && m.some(x => /elocidade/.test(x)) && m.some(x => /Sons aqui/.test(x)) && m.some(x => /^Apagar/.test(x)), m);
    if (imagem === 'nao') await f.foto('enxuto-menu-item');
    await f.escolher(/^Dividir/); await f.espera(150);
    t.conferir('dividiu na agulha' + n, (await f.cenas()).length === 5);
    t.conferir('foco volta para a linha' + n, ((await f.ultimo('pecasFocar')) || [])[0] === 'linha', await f.ultimo('pecasFocar'));
    await f.espera(500);
    t.conferir('fala o que fez depois do foco' + n, /ivid/.test(await f.fala()), await f.fala());
    // Ações: desfazer dizendo o quê, repetir
    await f.ev(() => $('en-acoes').click()); await f.espera(80);
    m = await f.menu();
    t.conferir('Ações: desfazer no topo dizendo o quê' + n, /^Desfazer: .*divid/i.test(m[0]), m);
    t.conferir('Ações: repetir e grupos' + n, m[1] === 'Repetir: dividir' && m.slice(2, 7).join('|') === 'Cortar e organizar|Som|Aparência|Projeto|Sair do modo enxuto', m);
    await f.foto('enxuto-acoes-imagem-' + imagem);
    await f.escolher(/^Desfazer/); await f.espera(150);
    t.conferir('desfazer funciona' + n, (await f.cenas()).join() === 'c1,c2,c3,c4', await f.cenas());
    await f.ir(9000);
    await f.ev(() => $('en-acoes').click()); await f.escolher(/^Repetir/); await f.espera(150);
    t.conferir('repetir vale na cena da agulha' + n, (await f.cenas()).slice(0, 3).join() === 'c1,c2,c3' && (await f.cenas()).length === 5, await f.cenas());
    await f.ev(() => { desfazer(); desenharProjeto(); });
    // foto
    await f.ir(6000); await f.ev(() => $('en-item').click()); await f.espera(80);
    m = await f.menu();
    t.conferir('menu da foto, até 6' + n, m && m.length <= 7 && ['Tempo na tela', 'Descrever', 'Mover', 'Texto', 'Sons aqui', 'Apagar'].every(x => m.some(y => y.startsWith(x))), m);
    await f.escolher(/^Tempo na tela/); await f.escolher(/^5 segundos/); await f.espera(700);
    t.conferir('tempo da foto mudou' + n, (await f.ev(() => duracaoFinal(P.clipes[1]))) === 5000 && /5 segundos na tela/.test(await f.fala()), await f.fala());
    // sons aqui
    await f.ir(1000); await f.ev(() => $('en-item').click()); await f.escolher(/^Sons aqui/);
    m = await f.menu();
    if (m && !/^Volume/.test(m[0])) { await f.escolher(/^Fundo|^música|trilha/i); m = await f.menu(); }
    t.conferir('som junto: volume, mover, tirar' + n, m && /^Volume/.test(m[0]) && /^Mover/.test(m[1]) && /^Tirar/.test(m[2]), m);
    await f.ev(() => document.querySelector('dialog[open]').close()); await f.espera(80);

    // painéis de antes, um por vez
    await f.ev(() => Enxuto.abrirPainel('linha')); await f.espera(150);
    let v = await f.ev(itens);
    t.conferir('painel: voltar à linha, sem abas nem botões fixos' + n, v.includes('en-fechar') && !v.includes('en-barra') && !v.includes('aba-linha') && !v.includes('en-tocar'), v.slice(0, 6));
    t.conferir('painel: sem peças nativas' + n, !(await f.pecas()));
    t.conferir('voltar do Android fecha o painel' + n, await f.ev(() => voltarAndroid() && !Enxuto.estado().painel));
    await f.espera(150);
    t.conferir('as peças voltam' + n, !!(await f.pecas()));
    for (const nome of ['Cortar e organizar', 'Som', 'Aparência', 'Projeto']) {
      await f.ev(() => $('en-acoes').click()); await f.escolher(new RegExp('^' + nome + '$'));
      m = await f.menu(); t.conferir('grupo ' + nome + n, m && m.length > 3, m);
      await f.ev(() => document.querySelector('dialog[open]').close()); await f.espera(40);
    }
    // sair
    await f.ev(() => $('en-acoes').click()); await f.escolher(/^Sair do modo/); await f.espera(500);
    t.conferir('sair do modo pelas Ações' + n, !(await f.ev(() => Enxuto.ligado())) && await f.ev(() => $('pr-abas').getClientRects().length > 0));
    await pg.close();
  }

  // ---------- adicionar no ponto da agulha ----------
  {
    const pg = await t.abrir(projetos(), ponte), f = ferramentas(pg);
    await pg.setViewportSize({ width: 393, height: 830 });
    await f.ev(() => { CFG.enxuto = true; }); await f.abrir('rico', 'nao');
    await f.ir(2000); await f.ev(() => $('en-adicionar').click()); await f.espera(80);
    let m = await f.menu();
    t.conferir('adicionar: seis tipos', m && ['Vídeo', 'Foto', 'Música', 'Gravar', 'Texto', 'Som'].every((x, i) => m[i].startsWith(x)), m);
    await f.foto('enxuto-adicionar');
    await f.escolher(/^Vídeo/); await f.escolher(/^Da galeria/);
    await f.ev(() => arquivosEscolhidos('video', JSON.stringify([{ uri: 'content://v/1', nome: 'novo', duracao: 2000, largura: 720, altura: 1280, temVideo: true }]))); await f.espera(600);
    let l = await f.ev(() => P.clipes.map(c => c.nome || c.id));
    t.conferir('vídeo entra no meio, dividindo a cena', l.length === 6 && l[1] === 'novo', l);
    t.conferir('marcador de depois anda junto', (await f.ev(() => P.marcadores[0].pos)) === 4500, await f.ev(() => P.marcadores));
    t.conferir('fala onde entrou', /na agulha: é a cena 2 de 6/.test(await f.fala()), await f.fala());
    await f.ev(() => { desfazer(); desenharProjeto(); });
    t.conferir('um desfazer só', (await f.cenas()).join() === 'c1,c2,c3,c4' && (await f.ev(() => P.marcadores[0].pos)) === 2500, await f.cenas());
    // foto
    await f.ir(5000); await f.ev(() => $('en-adicionar').click()); await f.escolher(/^Foto/); await f.escolher(/^Uma foto da galeria/);
    await f.ev(() => { fotoClipePedido = { id: 'z', projeto: 'rico', nome: 'ftnova', desc: '' }; fotoClipe('z', JSON.stringify({ caminho: '/f/9.jpg', nome: 'ftnova', largura: 720, altura: 1280 }), ''); }); await f.espera(600);
    l = await f.cenas();
    t.conferir('foto entra antes da cena 2', l.length === 5 && l[0] === 'c1' && l[2] === 'c2', [l, await f.fala()]);
    t.conferir('a foto nova está inteira', await f.ev(() => ehFotoClipe(P.clipes[1])));
    t.conferir('foto: fala o lugar certo', /na agulha: é a cena 2 de 5/.test(await f.fala()), await f.fala());
    await f.ev(() => { desfazer(); desenharProjeto(); });
    // álbum do projeto: também na agulha, uma depois da outra
    await f.ir(5000); await f.ev(() => $('en-adicionar').click()); await f.escolher(/^Foto/); await f.escolher(/^Do álbum/); await f.espera(100);
    for (const x of ['a1', 'a2']) { await f.ev(x => { fotoClipePedido = { id: x, projeto: 'rico', nome: x, desc: '' }; fotoClipe(x, JSON.stringify({ caminho: '/f/' + x, nome: x, largura: 720, altura: 1280 }), ''); }, x); await f.espera(60); }
    l = await f.ev(() => P.clipes.map(c => c.nome || c.id));
    t.conferir('duas fotos do álbum em ordem, na agulha', l.length === 6 && l[1] === 'a1' && l[2] === 'a2', l);
    await f.ev(() => { desfazer(); desfazer(); desenharProjeto(); voltarAndroid(); }); await f.espera(100);
    // som
    await f.ir(8500); await f.ev(() => $('en-adicionar').click()); await f.escolher(/^Som/);
    t.conferir('som abre a escolha de áudio', !!(await f.ultimo('escolherAudio')));
    await f.ev(() => arquivosEscolhidos('audio', JSON.stringify([{ uri: 'content://a/1', nome: 'palmas', duracao: 1500 }]))); await f.espera(600);
    t.conferir('som entra na agulha, uma vez', await f.ev(() => faixasDe(P).some(x => x.trechos.some(y => y.entra === 8500 && !y.repetir && fonteDe(P, y.fonte).nome === 'palmas'))), await f.fala());
    // desistir não muda nada
    const antes = await f.ev(() => JSON.stringify(P));
    await f.ev(() => $('en-adicionar').click()); await f.escolher(/^Som/); await f.ev(() => arquivosEscolhidos('audio', '[]')); await f.espera(100);
    t.conferir('desistir não muda o projeto', antes === await f.ev(() => JSON.stringify(P)));
    // música
    await f.ir(4000); await f.ev(() => $('en-adicionar').click()); await f.escolher(/^Música/);
    await f.ev(() => arquivosEscolhidos('musica', JSON.stringify([{ uri: 'content://m/1', nome: 'valsa', duracao: 60000 }]))); await f.espera(600);
    t.conferir('música entra na agulha', await f.ev(() => faixasDe(P).some(x => x.trechos.some(y => y.entra === 4000 && fonteDe(P, y.fonte).nome === 'valsa'))), await f.fala());
    t.conferir('fala da música', /valsa.*agulha/.test(await f.fala()), await f.fala());
    // voz gravada
    await f.ev(() => { P.faixas = P.faixas.slice(0, 3); desenharProjeto(); }); await f.ir(6000); await f.ev(() => $('en-adicionar').click()); await f.escolher(/^Gravar a minha voz/); await f.espera(100);
    t.conferir('voz: abre a gravação de voz', (await f.ev(() => telaAtual)) !== 'projeto' && (await f.ev(() => vozParaFaixa)) === 'nova', await f.ev(() => telaAtual));
    await f.ev(() => vozNaFaixa(P, { uri: '/v/voz.m4a', nome: 'Voz nova', duracao: 2000 })); await f.espera(800);
    t.conferir('voz entra na agulha', await f.ev(() => telaAtual === 'projeto' && faixasDe(P).some(x => x.trechos.some(y => y.entra === 6000 && fonteDe(P, y.fonte).nome === 'Voz nova'))) && /na agulha/.test(await f.fala()), await f.fala());
    // texto volta para a linha
    await f.ir(1000); await f.ev(() => $('en-adicionar').click()); await f.escolher(/^Texto/); await f.espera(80);
    t.conferir('texto abre a tela de texto', (await f.ev(() => telaAtual)) === 'texto', await f.ev(() => telaAtual));
    await f.ev(() => voltarAndroid()); await f.espera(150);
    t.conferir('sair do texto volta ao projeto', (await f.ev(() => telaAtual)) === 'projeto', await f.ev(() => telaAtual));
    // tocar parte da agulha, e abrir as opções para o vídeo
    await f.ir(5000); await f.ev(() => $('en-tocar').click()); await f.espera(300);
    const tp = await f.ultimo('tocarProjeto');
    t.conferir('tocar começa na agulha', !!tp && JSON.stringify(tp).includes('5000'), tp && JSON.stringify(tp).slice(-200));
    t.conferir('o botão muda enquanto toca', (await f.ev(() => $('en-tocar').textContent)) !== 'Tocar', await f.ev(() => $('en-tocar').textContent));
    await f.ev(() => $('en-acoes').click()); await f.escolher(/^Parar de tocar/); await f.espera(200);
    t.conferir('parar pelas Ações', !(await f.ev(() => projetoTocandoAgora)) && !!(await f.ultimo('pararProjeto')));
    // projeto vazio
    await f.abrir('vazio');
    t.conferir('projeto vazio: linha e título continuam', /vazio/.test(((await f.pecas()) || { titulo: { nome: '' } }).titulo.nome), await f.pecas());
    t.conferir('projeto vazio: os mesmos itens', JSON.stringify(await f.ev(itens)) === JSON.stringify(NOVE.slice(2)), await f.ev(itens));
    await f.foto('enxuto-vazio');
    for (const id of ['en-tocar', 'en-avancar', 'en-item']) { await f.ev(id => $(id).click(), id); await f.espera(60); await f.ev(() => { const d = document.querySelector('dialog[open]'); if (d) d.close(); }); }
    await f.ev(() => { Visual.passo(1); Visual.acoesDaCena(); }); await f.escolher(/^Vídeo/); await f.escolher(/^Da galeria/);
    await f.ev(() => arquivosEscolhidos('video', JSON.stringify([{ uri: 'content://v/2', nome: 'primeiro', duracao: 2000, largura: 720, altura: 1280, temVideo: true }]))); await f.espera(200);
    t.conferir('primeira cena entra', (await f.cenas()).length === 1 && /1 cena$/.test((await f.pecas()).titulo.nome));
    for (const id of ['antigo', 'quebrado']) if (await f.ev(id => projetos.some(p => p.id === id), id)) { await f.abrir(id); t.conferir('abre o projeto ' + id, !!(await f.pecas())); }
    await pg.close();
  }

  // ---------- nada fica sem caminho ----------
  {
    const pg = await t.abrir(projetos(), ponte), f = ferramentas(pg);
    await f.ev(() => { CFG.enxuto = true; }); await f.abrir('rico', 'nao');
    const nomes = await f.ev(async () => {
      const r = [], abrir = janelaAcoes, fn = [];
      janelaAcoes = (t, l) => { l.forEach(a => { r.push(a[0]); if (/^(Cortar e organizar|Som|Aparência|Projeto|Vídeo|Foto|Mover|Juntar)$/.test(a[0])) a[1](); }); };
      Visual.ir(6000); $('en-acoes').click(); $('en-adicionar').click(); Visual.ir(1000); $('en-acoes').click(); $('en-item').click();
      janelaAcoes = abrir; return r;
    });
    for (const x of [/galeria/, /Gravar agora/, /YouTube/, /IA/, /[Mm]ontagem/, /ouvindo a descrição/, /Minhas fotos/, /álbum do projeto/, /Várias cenas/, /Lista de cenas/, /todos os controles/, /Cursor em tela/, /Juntar/, /Faixas de áudio/, /Tirar o som/, /Estúdio de áudio/, /Filtro/, /Movimento/, /Transição/, /Descrever/, /[Ff]undo/, /falta/, /Onde estou/, /marcador/, /linha do tempo inteira/, /emendas/, /Renomear/, /Duplicar o projeto/, /Diagnóstico/, /Como usar/, /Voltar aos projetos/, /Apagar o projeto/])
      t.conferir('caminho para ' + x.source, nomes.some(n => x.test(n)), nomes.length);
    await f.ev(() => $('en-acoes').click()); await f.escolher(/^Projeto$/); await f.escolher(/^Onde estou/); await f.espera(600);
    t.conferir('onde estou fala', (await f.fala()).length > 10 && !/ aba /.test(await f.fala()), await f.fala());
    await f.ev(() => $('en-acoes').click()); await f.escolher(/^Projeto$/); await f.escolher(/^Como usar/); await f.espera(150);
    t.conferir('como usar abre na parte do modo', (await f.ev(() => telaAtual + document.activeElement.id)) === 'ajudah-enxuto');
    await f.ev(() => $('b-voltar-ajuda').click()); await f.espera(100);
    t.conferir('e volta ao projeto', (await f.ev(() => telaAtual)) === 'projeto');
    await f.ev(() => $('en-exportar').click()); await f.espera(150);
    t.conferir('exportar abre', (await f.ev(() => telaAtual)) === 'exportar', await f.ev(() => telaAtual));
    await pg.close();
  }

  // ---------- navegador, sem ponte: barra com teclado ----------
  {
    const pg = await t.abrir(projetos()), f = ferramentas(pg);
    await pg.addInitScript(() => { window.Android = undefined; }); await pg.reload();
    await f.ev(() => { CFG.enxuto = true; }); await f.abrir('rico', 'sim');
    t.conferir('navegador: exatamente 9 itens', JSON.stringify(await f.ev(itens)) === JSON.stringify(NOVE), await f.ev(itens));
    const tab = await f.ev(() => [...document.querySelectorAll('#palco *, #vp *, #vp-ferramentas *')].filter(e => e.tabIndex >= 0 && e.matches('button, [tabindex]') && e.getClientRects().length).map(e => e.id || e.textContent));
    t.conferir('navegador: o desenho não prende o Tab', tab.length === 0, tab);
    await pg.focus('#en-barra'); await pg.keyboard.press('ArrowRight'); await f.espera(80);
    const val = () => f.ev(() => $('en-barra').getAttribute('aria-valuetext'));
    t.conferir('seta anda uma cena', /^Cena 2 de 4, foto/.test(await val()), await val());
    await pg.keyboard.press('Minus'); await pg.keyboard.press('Minus'); await pg.keyboard.press('Minus'); await pg.keyboard.press('Minus'); await pg.keyboard.press('Minus'); await pg.keyboard.press('ArrowLeft');
    t.conferir('menos diminui o passo', (await f.ev(() => Visual.posicao())) === 4000, await f.ev(() => Enxuto.estado()));
    await pg.keyboard.press('End'); t.conferir('End vai ao fim', /^Fim do vídeo/.test(await val()), await val());
    await pg.keyboard.press('Home'); t.conferir('Home vai ao começo', (await f.ev(() => Visual.posicao())) === 0);
    await pg.keyboard.press('Enter'); await f.espera(80);
    t.conferir('Enter abre as opções', !!(await f.menu()));
    await pg.keyboard.press('Escape'); await f.espera(120);
    t.conferir('Esc devolve o foco à linha', (await f.ev(() => document.activeElement.id)) === 'en-barra', await f.ev(() => document.activeElement.id));
    // a agulha é uma só
    await f.ev(() => Visual.ir(9000)); await f.espera(80);
    t.conferir('mexer no desenho mexe na linha falante', /^Cena 3 de 4/.test(await val()), await val());
    await pg.close();
  }
});

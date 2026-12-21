#!/usr/bin/env node
// 4.3: projeto em quatro abas, janelas "Adicionar", ações das fotos, erro de tocar explicado e relatório de diagnóstico.
'use strict';
const { rodar } = require('./ajuda-teste.js');
const cena = (id, extra) => Object.assign({ id, uri: 'u' + id, origem: 'gravado', ini: 0, fim: 4000, fonteDur: 4000, textos: [], volume: 100 }, extra || {});
rodar('Quatro abas e diagnóstico', async t => {
  const pg = await t.abrir([
    { id: 'a', nome: 'Meu projeto', clipes: [cena('c1'), cena('c2', { imagem: true, origem: 'foto' }), cena('c3')], musica: null, album: [{ id: 'f1', uri: 'x', nome: 'foto de fora', desc: '' }] }
  ], () => ({
    versao: () => '4.3', versaoNumero: () => 29, relatorioAparelho: () => 'Aparelho: Teste 1, Android 15',
    sondarArquivo: u => 'abre, 10 KB',
    copiar: x => { window.__copiado = x; },
    tocarProjeto: j => { window.__modo = window.__modo || 'ok'; setTimeout(() => { if (window.__modo === 'ok') window.projetoTocando(true); else window.projetoErro('ERROR_CODE_DECODING_FAILED (4001) | MediaCodecDecoderException: x'); }, 30); },
    pararProjeto: () => {}
  }));
  const ev = (f, a) => pg.evaluate(f, a);
  await ev(() => abrirProjeto(projetos[0])); await pg.waitForTimeout(150);

  // quatro abas
  const abas = await pg.locator('#pr-abas [role=tab]').evaluateAll(l => l.map(e => e.id));
  t.conferir('quatro abas, nesta ordem', JSON.stringify(abas) === JSON.stringify(['aba-linha', 'aba-audio', 'aba-fotos', 'aba-video']), abas);
  t.conferir('nomes antigos levam à aba nova', await ev(() => { const r = []; for (const n of ['midia', 'texto', 'criar', 'resultado']) { selecionarAba(n, false); r.push(abaAtual); } return r.join(); }) === 'fotos,video,video,linha');
  for (const aba of ['linha', 'audio', 'fotos', 'video']) {
    await ev(a => selecionarAba(a, true), aba); await pg.waitForTimeout(120);
    const n = await pg.locator('#painel-' + aba + ' button:visible').count();
    t.conferir('aba ' + aba + ' com poucos botões visíveis (' + n + ')', n <= 12, n);
    t.conferir('foco no título da aba ' + aba, await ev(() => document.activeElement.id) === 'h-' + aba, await ev(() => document.activeElement.id));
  }
  t.conferir('nenhum botão de origem aparece', (await pg.locator('#origem-audio button:visible, #origem-fotos button:visible, #origem-video button:visible, #origem-projeto button:visible').count()) === 0);

  // janelas Adicionar
  const itens = async () => pg.locator('#ap-lista button').allTextContents();
  await ev(() => selecionarAba('audio', false));
  await pg.locator('#b-aud-adicionar').click(); let r = await itens();
  t.conferir('Adicionar áudio: música, voz, faixa vazia', r.length === 3 && /música/i.test(r[0]) && /voz/i.test(r[1]) && /faixa vazia/.test(r[2]), r);
  await pg.locator('#ap-cancelar').click(); await pg.waitForTimeout(200);
  t.conferir('cancelar devolve o foco', await ev(() => document.activeElement.id) === 'b-aud-adicionar');
  await pg.locator('#b-aud-ferramentas').click(); r = await itens();
  t.conferir('Ferramentas de áudio: 2', r.length === 2, r); await pg.locator('#ap-cancelar').click(); await pg.waitForTimeout(150);
  await ev(() => { for (let i = 0; i < 6; i++) P.faixas.push({ id: 'z' + i, nome: '', volume: 100, trechos: [] }); P.faixas.length = 6; desenharAbas(); });
  await pg.locator('#b-aud-adicionar').click(); await pg.waitForTimeout(100);
  t.conferir('com 6 faixas diz que está cheio', /6 faixas já estão em uso/.test(await ev(() => $('status').textContent)), await ev(() => $('status').textContent));
  await ev(() => { P.faixas = []; desenharAbas(); });
  await ev(() => selecionarAba('fotos', false));
  await pg.locator('#b-fo-adicionar').click(); r = await itens();
  t.conferir('Adicionar fotos: 4', r.length === 4, r); await pg.locator('#ap-cancelar').click(); await pg.waitForTimeout(150);
  await ev(() => selecionarAba('video', false));
  await pg.locator('#b-vd-criar').click(); r = await itens();
  t.conferir('Criar com ajuda: montagem e IA', r.length === 2 && /Montagem/.test(r[0]) && /IA/.test(r[1]), r); await pg.locator('#ap-cancelar').click(); await pg.waitForTimeout(150);
  t.conferir('resumo do vídeo fala só das cenas de vídeo', /2 cenas de vídeo/.test(await ev(() => $('pr-video-resumo').textContent)), await ev(() => $('pr-video-resumo').textContent));

  // fotos com ações: uma por vez
  await ev(() => selecionarAba('fotos', false));
  t.conferir('fotos: 5 botões na lista', await pg.locator('#lista-fotos-projeto button').count() === 5, await pg.locator('#lista-fotos-projeto button').count());
  await pg.locator('#foto-video-c2-acoes').click(); r = await itens();
  t.conferir('ações da foto no vídeo: 6', r.length === 6 && /Abrir a cena/.test(r[0]) && r.some(x => /Selecionar várias/.test(x)), r);
  await pg.locator('#ap-lista button', { hasText: 'Duplicar' }).click(); await pg.waitForTimeout(500);
  t.conferir('duplicou a foto', await ev(() => P.clipes.filter(c => c.imagem).length) === 2);
  t.conferir('o foco volta para a lista de fotos', await ev(() => !!document.activeElement.closest('#painel-fotos')), await ev(() => document.activeElement.id));
  await pg.locator('#nav-fotos-prox').click(); await pg.locator('#nav-fotos-prox').click(); await pg.waitForTimeout(150);
  t.conferir('terceira foto é a do álbum', /Foto 3 de 3/.test(await ev(() => $('nav-fotos-pos').textContent)));
  await pg.locator('#album-f1-acoes').click(); r = await itens();
  t.conferir('ações da foto do álbum: colocar no fim, selecionar, tirar', r.length === 3 && /Colocar no fim/.test(r[0]) && /Selecionar/.test(r[1]) && /Tirar do álbum/.test(r[2]), r);
  await pg.locator('#ap-lista button', { hasText: 'Tirar do álbum' }).click(); await pg.waitForTimeout(300);
  t.conferir('tirou do álbum', await ev(() => P.album.length) === 0);
  await pg.locator('#b-desfazer').click(); await pg.waitForTimeout(150);
  t.conferir('desfazer traz a foto de volta', await ev(() => P.album.length) === 1);

  // erro de tocar
  t.conferir('explica erro de codec', await ev(() => /não conseguiu abrir uma das imagens/.test(explicarErroTocar('ERROR_CODE_DECODING_FAILED (4001) | MediaCodecDecoderException'))));
  t.conferir('explica arquivo sumido', await ev(() => /arquivo do projeto sumiu/.test(explicarErroTocar('FileNotFoundException: /x'))));
  t.conferir('explica memória', await ev(() => /Faltou memória/.test(explicarErroTocar('java.lang.OutOfMemoryError'))));
  t.conferir('erro desconhecido ainda diz algo', await ev(() => /não reconheceu/.test(explicarErroTocar('123 456'))));
  await ev(() => { window.__modo = 'erro'; $('b-mini-tocar').click(); }); await pg.waitForTimeout(250);
  t.conferir('aviso aparece, sem números crus', await ev(() => !$('pr-erro-tocar').hidden && /Não deu para tocar|não conseguiu abrir/.test($('pr-ver-aviso').textContent) && !/4001/.test($('pr-ver-aviso').textContent)), await ev(() => $('pr-ver-aviso').textContent));
  await pg.locator('#b-erro-copiar').click();
  t.conferir('detalhes copiados com o código', /Erro ao tocar o projeto: ERROR_CODE_DECODING_FAILED \(4001\)/.test(await ev(() => window.__copiado || '')), await ev(() => window.__copiado));
  await pg.locator('#b-erro-fechar').click(); await pg.waitForTimeout(150);
  t.conferir('fechar esconde e devolve o foco', await ev(() => $('pr-erro-tocar').hidden && document.activeElement.id === 'b-mini-tocar'), await ev(() => document.activeElement.id));

  // relatório
  await ev(() => { window.__modo = 'ok'; });
  await pg.locator('#b-pr-acoes').click();
  t.conferir('Ações do projeto tem Diagnóstico, Tocar e Exportar', await pg.locator('#ap-lista button', { hasText: 'Diagnóstico' }).count() === 1 && await pg.locator('#ap-lista button', { hasText: 'Exportar' }).count() === 1);
  await pg.locator('#ap-lista button', { hasText: 'Diagnóstico' }).click(); await pg.waitForTimeout(900);
  const rel = await ev(() => window.__copiado || '');
  t.conferir('relatório tem versão, aparelho, projeto e teste', /RELATÓRIO DO LINEAR VIDEO/.test(rel) && /Versão: 4\.3 \(código 29\)/.test(rel) && /Aparelho: Teste 1/.test(rel) && /PROJETO Meu projeto: 4 cenas/.test(rel) && /Teste de tocar o projeto: tocou/.test(rel), rel.slice(0, 400));
  t.conferir('relatório confere cada arquivo', (rel.match(/Arquivo: abre, 10 KB/g) || []).length >= 4, rel);
  t.conferir('relatório aparece na tela do projeto', await ev(() => !$('pr-relatorio').hidden && $('pr-relatorio').textContent === window.__copiado));
  await ev(() => { window.__modo = 'erro'; });
  await pg.locator('#b-pr-acoes').click(); await pg.locator('#ap-lista button', { hasText: 'Diagnóstico' }).click(); await pg.waitForTimeout(900);
  const rel2 = await ev(() => window.__copiado || '');
  t.conferir('relatório de teste que falha traz o motivo e o erro recente', /Teste de tocar o projeto: FALHOU/.test(rel2) && /ERROR_CODE_DECODING_FAILED/.test(rel2) && /ERROS RECENTES \(\d+\)/.test(rel2), rel2.slice(-500));
  // a partir de Configurações, sem projeto aberto
  await ev(() => { P = null; desenharInicio(); mostrar('config'); });
  await pg.locator('#b-relatorio').click(); await pg.waitForTimeout(300);
  t.conferir('relatório de Configurações aparece e copia', await ev(() => !$('cf-relatorio').hidden && /Nenhum projeto aberto/.test($('cf-relatorio').textContent) && /Nenhum projeto aberto/.test(window.__copiado)));
  await t.fim();
});

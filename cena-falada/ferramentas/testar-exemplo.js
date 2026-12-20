#!/usr/bin/env node
// Projeto de exemplo (4.2): entra sozinho na primeira vez, fica por último, não vira o "último projeto", restaura,
// apaga de propósito (não volta sozinho), volta pelas Configurações, e o que ele manda para montar o vídeo está certo.
'use strict';
const { rodar } = require('./ajuda-teste.js');
rodar('Projeto de exemplo', async t => {
  const ponte = () => { window.__copias = []; return {
    copiarExemplo: (n, r) => { window.__copias.push(n + (r ? '!' : '')); return '/data/exemplo/' + n; },
    info: u => JSON.stringify({ duracao: u.endsWith('.m4a') ? 27210 : 3000, largura: 1280, altura: 720, temAudio: true })
  }; };
  const outro = { id: 'x', nome: 'Meu vídeo', clipes: [], musica: null };
  const pg = await t.abrir([outro], ponte);
  const ev = f => pg.evaluate(f);
  const nomes = () => ev(() => projetos.map(p => p.nome).join('|'));
  t.conferir('criou o exemplo, por último', await nomes() === 'Meu vídeo|Exemplo: Malecón de Havana', await nomes());
  t.conferir('copiou 4 arquivos', await ev(() => __copias.length) === 4, await ev(() => __copias));
  const r = await ev(() => { const p = projetos.find(ehExemplo); return { cenas: p.clipes.length, total: duracaoProjeto(p), faixas: faixasParaMontar(p), marc: p.marcadores.length, uris: p.clipes.every(c => c.uri.startsWith('/data/exemplo/')), trans: p.clipes.filter(c => c.transicao).length, textos: p.clipes.reduce((n, c) => n + c.textos.length, 0) }; });
  t.conferir('5 cenas, 27 s', r.cenas === 5 && r.total === 27000, r);
  t.conferir('faixa da música monta inteira', r.faixas.length === 1 && r.faixas[0].trechos.length === 1 && r.faixas[0].trechos[0].ocupa === 27000 && r.faixas[0].trechos[0].uri === '/data/exemplo/musica.m4a', r.faixas);
  t.conferir('transições, textos e marcador', r.trans === 4 && r.textos === 4 && r.marc === 1, r);
  t.conferir('arquivos na memória do app', r.uris);
  // segunda abertura não cria de novo
  await ev(() => { garantirExemplo(); });
  t.conferir('não duplica', (await nomes()).split('|').length === 2);
  // lista: rótulo e ações
  await ev(() => { desenharInicio(); mostrar('projetos'); });
  const rot = await ev(() => document.querySelectorAll('.proj-abrir')[1].textContent);
  t.conferir('rótulo diz que é exemplo', /projeto de exemplo, mexa à vontade/.test(rot), rot);
  await pg.locator('.proj-acoes').nth(1).click();
  const ac = await pg.locator('#ap-lista button').allTextContents();
  t.conferir('ação Restaurar só no exemplo', ac.length === 5 && /^Restaurar o exemplo/.test(ac[4]), ac);
  // não é o último projeto para receber gravações
  await pg.locator('#ap-cancelar').click();
  await ev(() => { abrirProjeto(projetos.find(ehExemplo)); CFG.destino = 'ultimo'; });
  const dest = await ev(() => escolherDestino().then(v => v === null ? 'novo' : v.nome));
  t.conferir('exemplo não recebe gravação', dest === 'novo', dest);
  // restaurar volta ao original
  await ev(() => { projetos.find(ehExemplo).clipes.pop(); salvar(); });
  await ev(() => { restaurarExemplo(true); });
  t.conferir('restaurou 5 cenas, um só', await ev(() => projetos.filter(ehExemplo).length === 1 && projetos.find(ehExemplo).clipes.length === 5));
  t.conferir('restaurar refaz a cópia', (await ev(() => __copias)).filter(x => x.endsWith('!')).length === 4);
  // duplicar o exemplo não gera outro "exemplo"
  await ev(() => { desenharInicio(); mostrar('projetos'); });
  await ev(() => duplicarProjeto(projetos.find(ehExemplo)));
  t.conferir('cópia não é exemplo', await ev(() => projetos.filter(ehExemplo).length === 1 && projetos.length === 3));
  // apagar o exemplo de propósito: não volta sozinho; Configurações traz de volta
  await ev(() => apagarProjeto(projetos.find(ehExemplo)));
  t.conferir('apagou', await ev(() => !projetos.some(ehExemplo) && CFG.exemploOculto === true));
  await ev(() => garantirExemplo());
  t.conferir('não volta sozinho', await ev(() => !projetos.some(ehExemplo)));
  await pg.locator('#b-restaurar-projeto').click();
  t.conferir('desfazer traz o exemplo', await ev(() => projetos.some(ehExemplo) && CFG.exemploOculto === false));
  await ev(() => apagarProjeto(projetos.find(ehExemplo)));
  await ev(() => { fecharLixeira(); });
  await pg.locator('#b-cf-exemplo').evaluate(b => b.click());
  t.conferir('Configurações traz de volta', await ev(() => projetos.filter(ehExemplo).length === 1 && projetos[projetos.length - 1].exemplo === 1));
  await pg.locator('#b-cf-exemplo').evaluate(b => b.click());
  t.conferir('Configurações não sobrescreve', await ev(() => projetos.filter(ehExemplo).length === 1));
  // abrir o exemplo e ler a linha do tempo não quebra
  const lt = await ev(() => { abrirProjeto(projetos.find(ehExemplo)); return textoLinhaDoTempo(P); });
  t.conferir('linha do tempo fala as cenas', /5 cenas/.test(lt), lt.slice(0, 120));
});

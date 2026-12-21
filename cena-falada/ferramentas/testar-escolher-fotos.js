#!/usr/bin/env node
// 4.5: escolher fotos da galeria ouvindo a descrição (Android falso: lista a galeria e descreve em lotes).
'use strict';
const { rodar } = require('./ajuda-teste.js');
rodar('Escolher fotos com descrição', async t => {
  const pg = await t.abrir([{ id: 'p', nome: 'Meu vídeo', clipes: [{ id: 'c1', uri: 'v', nome: 'v', ini: 0, fim: 3000, fonteDur: 3000, textos: [], volume: 100 }], musica: null, album: [] }], () => {
    const galeria = []; for (let i = 1; i <= 20; i++) galeria.push({ uri: 'content://g/' + i, nome: 'IMG_' + i + '.jpg', quando: 1766000000000 - i * 3600000, mod: i, largura: 4000, altura: 3000, imagem: true });
    window.__lotes = [];
    return {
      listarGaleria: () => setTimeout(() => window.galeriaListada(JSON.stringify(galeria), ''), 20),
      miniaturaGaleria: () => 'data:image/jpeg;base64,/9j/4AAQ',
      descreverLote: (id, uris) => { const l = JSON.parse(uris); window.__lotes.push(l); setTimeout(() => window.descricaoLote(id, JSON.stringify(l.map(u => ({ uri: u, desc: Number(u.split('/').pop()) % 2 ? 'Praia com uma pessoa de camisa azul.' : 'Cachorro no sofá.' }))), ''), 30); }
    };
  });
  const ev = (f, a) => pg.evaluate(f, a);
  const fala = () => ev(() => $('status').textContent);
  await ev(() => { CFG.descricao = 'ia'; CFG.chave = 'x'; abrirProjeto(projetos[0]); selecionarAba('fotos', false); }); await pg.waitForTimeout(250);

  // a janela Adicionar fotos oferece o seletor com descrição em primeiro lugar
  await pg.locator('#b-fo-adicionar').click(); await pg.waitForTimeout(150);
  const itens = await pg.locator('#ap-lista button').allTextContents();
  t.conferir('Adicionar fotos: seletor com descrição em primeiro', /ouvindo a descrição/.test(itens[0]), itens);
  await pg.locator('#ap-lista button').first().click(); await pg.waitForTimeout(500);
  t.conferir('abre a tela', await ev(() => telaAtual) === 'escolher');
  t.conferir('Foto 1 de 20 com número e data', /Foto 1 de 20, .*Não escolhida\./.test(await pg.locator('#ef-item').textContent()), await pg.locator('#ef-item').textContent());
  await pg.waitForTimeout(500);
  t.conferir('descrição chegou na foto atual', /Praia com uma pessoa/.test(await pg.locator('#ef-item').textContent()), await pg.locator('#ef-item').textContent());
  t.conferir('lote de 8 fotos por chamada', (await ev(() => window.__lotes.map(l => l.length)))[0] === 8, await ev(() => window.__lotes.map(l => l.length)));
  await pg.waitForTimeout(2800);
  t.conferir('as 20 ficam descritas', await ev(() => EF.fotos.every(f => EF.desc[f.uri])), await ev(() => EF.fotos.filter(f => !EF.desc[f.uri]).length));
  t.conferir('descrições guardadas no cache', Object.keys(await ev(() => JSON.parse(localStorage.getItem('cena.descricoes')))).length === 20);

  // escolher e navegar
  await pg.locator('#ef-item').click(); await pg.waitForTimeout(120);
  t.conferir('foto 1 escolhida', /Escolhida\./.test(await pg.locator('#ef-item').textContent()) && /1 escolhida no total/.test(await fala()), await fala());
  await pg.locator('#ef-prox').click(); await pg.waitForTimeout(80);
  t.conferir('Próxima: foto 2, foco na Próxima', /Foto 2 de 20/.test(await pg.locator('#ef-pos').textContent()) && await ev(() => document.activeElement.id) === 'ef-prox');
  t.conferir('fala a descrição da foto nova', /Cachorro no sofá/.test(await fala()), await fala());
  await pg.locator('#ef-ant').click(); await pg.locator('#ef-ant').click(); await pg.waitForTimeout(80);
  t.conferir('na primeira diz que já é a primeira', /primeira foto/.test(await fala()));

  // busca por palavras
  await pg.locator('#b-ef-buscar').click(); await pg.fill('#pg-valor', 'cachorro'); await ev(() => { $('pergunta').returnValue = 'ok'; $('pergunta').close(); }); await pg.waitForTimeout(250);
  t.conferir('busca "cachorro": 10 fotos', await ev(() => EF.vis.length) === 10 && /10 fotos com "cachorro"/.test(await fala()), await fala());
  await pg.locator('#b-ef-todas').click();
  t.conferir('escolher todas da busca: 10 + a foto 1 = 11', await ev(() => EF.esc.size) === 11, await ev(() => EF.esc.size));
  await pg.locator('#b-ef-buscar').click(); await pg.fill('#pg-valor', 'girafa'); await ev(() => { $('pergunta').returnValue = 'ok'; $('pergunta').close(); }); await pg.waitForTimeout(250);
  t.conferir('busca sem resultado fala isso', /Nenhuma foto descrita tem "girafa"/.test(await fala()), await fala());
  await pg.locator('#b-ef-buscar').click(); await pg.fill('#pg-valor', ''); await ev(() => { $('pergunta').returnValue = 'ok'; $('pergunta').close(); }); await pg.waitForTimeout(250);
  t.conferir('busca vazia volta as 20', await ev(() => EF.vis.length) === 20);

  // terminar: colocar no álbum
  await pg.locator('#b-ef-pronto').click(); await pg.waitForTimeout(150);
  const fim = await pg.locator('#ap-lista button').allTextContents();
  t.conferir('Terminar oferece álbum, álbum e vídeo, continuar', fim.length === 3 && /álbum do projeto/.test(fim[0]) && /fim do vídeo/.test(fim[1]), fim);
  await pg.locator('#ap-lista button').first().click(); await pg.waitForTimeout(400);
  t.conferir('voltou ao projeto, aba Fotos', await ev(() => telaAtual) === 'projeto');
  t.conferir('11 fotos no álbum com a descrição', await ev(() => P.album.length === 11 && P.album.every(f => f.desc)), await ev(() => P.album.length));
  t.conferir('fala quantas entraram no álbum', /11 fotos no álbum/.test(await fala()), await fala());

  // Cancelar com escolhidas pergunta antes
  await ev(() => abrirEscolherFotos()); await pg.waitForTimeout(300);
  t.conferir('segunda vez usa o cache: nenhum lote novo', (await ev(() => window.__lotes.length)) === 3, await ev(() => window.__lotes.length));
  await pg.locator('#ef-item').click(); await pg.locator('#b-voltar-escolher').click(); await pg.waitForTimeout(150);
  const sair = await pg.locator('#ap-lista button').allTextContents();
  t.conferir('Cancelar com escolha pergunta', sair.length === 2 && /Sair e esquecer/.test(sair[0]), sair);
  await pg.locator('#ap-lista button').last().click(); await pg.waitForTimeout(100);
  t.conferir('Continuar escolhendo fica na tela', await ev(() => telaAtual) === 'escolher');
  t.conferir('Voltar do Android funciona na tela', await ev(() => voltarAndroid()) === true);
  await pg.waitForTimeout(150);
  t.conferir('Voltar do Android pede confirmação', await pg.locator('#ap-lista button').count() === 2);
  await pg.locator('#ap-lista button').first().click(); await pg.waitForTimeout(150);
  t.conferir('sair volta ao projeto', await ev(() => telaAtual) === 'projeto' && await ev(() => EF) === null);
});

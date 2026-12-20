#!/usr/bin/env node
// Lista de projetos com ações (4.1, passo 0): janela, duplicar, apagar, desfazer, apagar de vez, renomear, cancelar e foco.
// node cena-falada/ferramentas/testar-lista-projetos.js   (leva uns 12 s: espera o desfazer encurtado uma vez)
'use strict';
const { rodar } = require('./ajuda-teste.js');
const cena = (id, uri) => ({ id, uri, origem: 'gravado', ini: 0, fim: 1000, fonteDur: 1000, textos: [], volume: 100 });

rodar('Lista de projetos', async t => {
  const pg = await t.abrir([
    { id: 'a', nome: 'Um', clipes: [cena('c1', 'u1')] },
    { id: 'b', nome: 'Dois', clipes: [cena('c2', 'u2')] },
    { id: 'c', nome: 'Três', clipes: [] }
  ], () => { window.__apagadas = []; return { apagarGravacao: u => window.__apagadas.push(u) }; });
  const ev = f => pg.evaluate(f);
  const foco = () => ev(() => document.activeElement.id);
  const nomes = () => ev(() => projetos.map(p => p.nome).join(','));
  const acao = async txt => { await pg.locator('#ap-lista button', { hasText: txt }).click(); await pg.waitForTimeout(200); };
  await ev(() => { desenharInicio(); mostrar('projetos'); });

  t.conferir('3 itens', await pg.locator('.item-projeto').count() === 3);
  await pg.locator('#proj-a').dispatchEvent('contextmenu');
  t.conferir('toque longo abre a janela', await ev(() => $('acoes-projeto').open));
  const rotulos = await pg.locator('#ap-lista button').allTextContents();
  t.conferir('ordem fixa das ações', rotulos.join('|') === 'Abrir o projeto|Renomear|Duplicar|Apagar (dá para desfazer por 45 segundos)', rotulos);
  await acao('Duplicar');
  t.conferir('duplicou logo abaixo', await nomes() === 'Um,Um (cópia),Dois,Três', await nomes());
  const idCopia = await ev(() => projetos[1].id);
  t.conferir('foco na cópia', await foco() === 'proj-' + idCopia, await foco());
  t.conferir('cópia com cenas de id novo', await ev(() => projetos[1].clipes[0].id !== projetos[0].clipes[0].id));

  // apagar e desfazer
  await pg.locator('#proj-acoes-b').click(); await acao('Apagar');
  t.conferir('apagou o Dois', await nomes() === 'Um,Um (cópia),Três', await nomes());
  t.conferir('foco no vizinho', await foco() === 'proj-c', await foco());
  t.conferir('Desfazer aparece', await pg.locator('#b-restaurar-projeto').isVisible());
  t.conferir('gravação ainda não saiu', await ev(() => __apagadas.length) === 0);
  await pg.locator('#b-restaurar-projeto').click(); await pg.waitForTimeout(200);
  t.conferir('Dois de volta no lugar', await nomes() === 'Um,Um (cópia),Dois,Três', await nomes());
  t.conferir('foco no restaurado', await foco() === 'proj-b', await foco());
  t.conferir('Desfazer some', !(await pg.locator('#b-restaurar-projeto').isVisible()));

  await ev(() => { ESPERA_RESTAURAR = 3000; });   // encurta a espera só aqui
  // apagar de vez: o segundo apagar fecha o primeiro; gravação usada por outro projeto fica
  await pg.locator('#proj-acoes-b').click(); await acao('Apagar');
  await pg.locator('#proj-acoes-a').click(); await acao('Apagar');
  t.conferir('Dois apagado de vez ao apagar outro', JSON.stringify(await ev(() => __apagadas)) === '["u2"]', await ev(() => __apagadas));
  await pg.locator('#proj-acoes-' + idCopia).click(); await acao('Apagar');
  t.conferir('u1 fica: a cópia ainda usava', JSON.stringify(await ev(() => __apagadas)) === '["u2"]', await ev(() => __apagadas));
  await pg.waitForTimeout(3400);
  t.conferir('depois da espera a cópia sai e leva u1', JSON.stringify(await ev(() => __apagadas)) === '["u2","u1"]', await ev(() => __apagadas));
  t.conferir('Desfazer escondido', !(await pg.locator('#b-restaurar-projeto').isVisible()));
  t.conferir('sobrou o Três', await nomes() === 'Três', await nomes());

  // renomear e cancelar
  await pg.locator('#proj-acoes-c').click(); await pg.getByRole('button', { name: 'Renomear', exact: true }).click();
  await pg.locator('#pg-valor').fill('  Terceiro  '); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(200);
  t.conferir('renomeou sem espaços', await nomes() === 'Terceiro', await nomes());
  t.conferir('foco no item renomeado', await foco() === 'proj-c', await foco());
  await pg.locator('#proj-acoes-c').click(); await pg.getByRole('button', { name: 'Renomear', exact: true }).click();
  await pg.locator('#pg-valor').fill('   '); await pg.locator('#pg-ok').click(); await pg.waitForTimeout(200);
  t.conferir('nome vazio não troca', await nomes() === 'Terceiro', await nomes());
  await pg.locator('#proj-acoes-c').click(); await pg.locator('#ap-cancelar').click(); await pg.waitForTimeout(200);
  t.conferir('cancelar devolve o foco', await foco() === 'proj-c', await foco());
  await pg.locator('#proj-acoes-c').click(); await pg.keyboard.press('Escape'); await pg.waitForTimeout(200);
  t.conferir('Esc devolve o foco', await foco() === 'proj-c', await foco());
  // apagar o último: foco vai para Criar projeto
  await pg.locator('#proj-acoes-c').click(); await acao('Apagar');
  t.conferir('sem projetos: foco em Criar', await foco() === 'b-projeto-criar', await foco());
  t.conferir('aviso de lista vazia', await pg.locator('#sem-projetos').isVisible());
});

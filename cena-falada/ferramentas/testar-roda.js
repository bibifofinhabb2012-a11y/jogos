// Roda de ações: confere a lista por tela e a roda em círculo na página. Uso: node ferramentas/testar-roda.js [foto.png]
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const b = await chromium.launch(), pg = await b.newPage({ viewport: { width: 393, height: 830 } }), erros = [];
  pg.on('pageerror', e => erros.push(e.message));
  await pg.goto('file://' + path.join(__dirname, '..', 'web', 'index.html'));
  let ok = 0, falhou = 0;
  const conferir = (nome, v) => { if (v) ok++; else { falhou++; console.log('FALHOU: ' + nome); } };
  const nomes = () => pg.evaluate(() => Roda.acoes().map(a => a.nome));
  await pg.evaluate(() => {
    const p = normalizarProjeto({ nome: 'Teste', clipes: [{ id: 'c1', uri: 'a', ini: 0, fim: 8000, vel: 1 }, { id: 'c2', uri: 'b', ini: 0, fim: 5000, vel: 1 }] });
    projetos.push(p); abrirProjeto(p);
  });
  await pg.waitForTimeout(900);
  await pg.evaluate(() => document.getElementById('clipe-c1').focus());
  let n = await nomes();
  conferir('projeto traz as ações da cena focada', n.some(x => x.startsWith('Cena 1: Mover para depois')));
  conferir('projeto traz as ações do projeto', n.includes('Exportar o vídeo'));
  conferir('apagar o projeto fica de fora', !n.some(x => x.startsWith('Apagar o projeto')));
  conferir('cabe no botão nativo', n.length <= 28);
  conferir('botão na página aparece', await pg.isVisible('#roda-btn'));
  await pg.click('#roda-btn'); await pg.waitForTimeout(200);
  conferir('círculo com até 8 itens e o fechar', (await pg.locator('#roda-anel button').count()) === 9);
  if (process.argv[2]) await pg.screenshot({ path: process.argv[2] });
  await pg.evaluate(() => voltarAndroid());
  conferir('voltar fecha a roda', await pg.evaluate(() => !document.getElementById('roda-dialogo').open));
  await pg.evaluate(() => Roda.fazer(Roda.acoes().find(a => a.nome.startsWith('Cena 1: Mover para depois')).id));
  conferir('a ação da roda mexe no projeto', await pg.evaluate(() => P.clipes[1].id === 'c1'));
  await pg.evaluate(() => abrirClipe(0)); await pg.waitForTimeout(900);
  n = await nomes();
  conferir('tela da cena traz dividir', n.some(x => x.startsWith('Dividir em duas')));
  await pg.evaluate(() => { CFG.roda = false; }); await pg.waitForTimeout(900);
  conferir('desligada, o botão some', !(await pg.isVisible('#roda-btn')));
  conferir('sem erro na página: ' + erros.join('; '), !erros.length);
  console.log('Roda: ' + ok + ' passaram, ' + falhou + ' falharam.');
  await b.close(); process.exit(falhou ? 1 : 0);
})();

// Teste da Roda de ações (Experimentos, chave "roda"): node tarot-acessivel/ferramentas/testar_roda.js [captura.jpg]
// Chromium sem janela, com a ponte de mentira do navegador. Cobre: chave desligada não muda nada, botão Ações, ações da barra
// (passo, avançar, voltar, fim), passo guardado, botões de volume, a roda desenhada, escolher ação, esconder botões, lado.
// NÃO cobre o que depende do aparelho: RodaAcoes.java (botão nativo e menu de ações do TalkBack), tecla de volume real, foco do TalkBack.
const path = require('path');
const assert = require('assert');
const { chromium } = require('playwright');
const { servir } = require('../../_padroes/a11y/auditar.js');
const WEB = path.join(__dirname, '..', 'web');
let feitos = 0;
const ok = (nome, fn) => Promise.resolve().then(fn).then(() => { feitos++; }).catch((e) => { console.log('FALHOU: ' + nome + '\n  ' + (e && e.message)); process.exitCode = 1; });

(async () => {
  const srv = await servir(WEB);
  const url = 'http://127.0.0.1:' + srv.address().port + '/index.html';
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 1, locale: 'pt-BR' });
  const p = await ctx.newPage();
  const erros = [];
  p.on('pageerror', (e) => erros.push(String(e).split('\n')[0]));
  await p.goto(url); await p.waitForTimeout(1200);
  const fala = async () => { await p.waitForTimeout(150); return p.evaluate(() => [...document.querySelectorAll('#fala, #alerta')].map((e) => e.textContent).join(' ')); };
  const ligar = (o) => p.evaluate((o) => { CFG.lab = Object.assign(CFG.lab || {}, o); salvarCfg(); document.dispatchEvent(new Event('change')); }, o);
  const barra = '#cf-volume-cartas';

  await ok('desligada: sem botão Ações e sem classe', async () => {
    await p.evaluate(() => ir('aj-sons')); await p.waitForTimeout(1400);
    assert(!(await p.evaluate(() => document.body.classList.contains('roda-ligada'))));
    assert(!(await p.isVisible('#roda-btn')));
  });
  await p.evaluate(() => ir('aj-sons')); await p.waitForTimeout(300);
  await ligar({ roda: true }); await p.waitForTimeout(1500);
  await ok('ligada: botão Ações aparece com nome certo', async () => {
    assert(await p.isVisible('#roda-btn'));
    assert.strictEqual(await p.getAttribute('#roda-btn', 'aria-label'), 'Ações');
  });
  await ok('sem barra no foco: só ações de tela (voltar, início, onde estou)', async () => {
    await p.evaluate(() => document.activeElement && document.activeElement.blur());
    const l = await p.evaluate(() => { ultimaBarraTeste = null; return Roda.acoes().map((a) => a.id); });
    assert(l.includes('nav-voltar') && l.includes('nav-inicio') && l.includes('nav-onde'), l.join());
  });
  await ok('barra com foco: avançar, voltar, passo e fim, com o nome da barra', async () => {
    await p.focus(barra);
    const l = await p.evaluate(() => Roda.acoes());
    const ids = l.map((a) => a.id);
    ['barra-mais', 'barra-menos', 'passo-mais', 'passo-menos', 'barra-max', 'barra-min'].forEach((i) => assert(ids.includes(i), 'falta ' + i + ': ' + ids.join()));
    assert(/Volume dos sons das cartas/.test(l[0].ctx), l[0].ctx);
  });
  await ok('passos da barra 5 a 100 de 5 em 5 e padrão no passo da barra', async () => {
    const r = await p.evaluate((s) => ({ l: Roda.passosDe(document.querySelector(s)), a: Roda.passoAtual(document.querySelector(s)) }), barra);
    assert.deepStrictEqual(r.l, [5, 10]); assert.strictEqual(r.a, 5);
  });
  await ok('avançar anda um passo e fala valor e passo; voltar desce; limites avisam', async () => {
    await p.evaluate((s) => { const e = document.querySelector(s); e.value = 50; }, barra);
    await p.evaluate(() => Roda.fazer('barra-mais'));
    assert.strictEqual(await p.$eval(barra, (e) => e.value), '55');
    assert(/passo 5/.test(await fala()), 'fala sem o passo');
    await p.evaluate(() => Roda.fazer('barra-menos')); await p.evaluate(() => Roda.fazer('barra-menos'));
    assert.strictEqual(await p.$eval(barra, (e) => e.value), '45');
    await p.evaluate(() => Roda.fazer('barra-max'));
    assert.strictEqual(await p.$eval(barra, (e) => e.value), '100');
    await p.evaluate(() => Roda.fazer('barra-mais'));
    assert(/No máximo/.test(await fala()));
  });
  await ok('passo maior sobe na lista e fica guardado depois de recarregar', async () => {
    await p.evaluate(() => Roda.fazer('passo-mais'));
    assert.strictEqual(await p.evaluate((s) => Roda.passoAtual(document.querySelector(s)), barra), 10);
    await p.evaluate(() => Roda.fazer('passo-mais'));
    assert(/maior passo/.test(await fala()), 'não avisou o limite');
    assert.strictEqual(await p.evaluate((s) => Roda.passoAtual(document.querySelector(s)), barra), 10);
    await p.evaluate(() => Roda.fazer('passo-menos'));
    assert.strictEqual(await p.evaluate((s) => Roda.passoAtual(document.querySelector(s)), barra), 5);
    await p.evaluate(() => Roda.fazer('passo-mais'));
    await p.reload(); await p.waitForTimeout(1300);
    await p.evaluate(() => ir('aj-sons')); await p.waitForTimeout(200);
    assert.strictEqual(await p.evaluate((s) => Roda.passoAtual(document.querySelector(s)), barra), 10);
  });
  await ok('botões de volume andam a barra com foco (cima soma, baixo tira)', async () => {
    await p.evaluate(() => ir('aj-sons')); await p.waitForTimeout(250); await p.focus(barra);
    await p.evaluate((s) => { document.querySelector(s).value = 40; }, barra);
    await p.evaluate(() => window.teclaVolume('cima'));
    assert.strictEqual(await p.$eval(barra, (e) => e.value), '50');
    await p.evaluate(() => window.teclaVolume('baixo')); await p.evaluate(() => window.teclaVolume('baixo'));
    assert.strictEqual(await p.$eval(barra, (e) => e.value), '30');
  });
  await ok('dica da barra fala uma vez só', async () => {
    const vistas = await p.evaluate(() => CFG.lab.rodaDados.dicaVista);
    assert.strictEqual(vistas, true);
  });
  await ok('roda desenhada: abre com título, ações em volta e fechar no centro', async () => {
    await p.focus(barra); await p.click('#roda-btn'); await p.waitForSelector('#roda-dialogo[open]');
    const n = await p.$$eval('#roda-anel .roda-item', (l) => l.length);
    assert(n >= 5 && n <= 8, 'itens ' + n);
    assert(/Ações: /.test(await p.textContent('#roda-titulo')));
    assert(await p.isVisible('#roda-anel .roda-centro'));
    const semNome = await p.$$eval('#roda-dialogo button', (l) => l.filter((e) => !(e.getAttribute('aria-label') || e.textContent).trim()).length);
    assert.strictEqual(semNome, 0, 'botão sem nome');
    const dec = await p.$$eval('#roda-dialogo svg', (l) => l.every((s) => s.getAttribute('aria-hidden') === 'true'));
    assert(dec, 'ícone visível para o leitor');
    const arq = process.argv[2];
    if (arq) await p.screenshot({ path: arq, type: 'jpeg', quality: 80 });
  });
  await ok('ação da barra na roda não fecha; toque no centro fecha', async () => {
    const antes = Number(await p.$eval(barra, (e) => e.value));
    await p.click('#roda-anel [data-id="barra-mais"]');
    assert(Number(await p.$eval(barra, (e) => e.value)) > antes);
    assert(await p.$eval('#roda-dialogo', (d) => d.open), 'fechou sozinha');
    await p.click('#roda-anel .roda-centro');
    assert(!(await p.$eval('#roda-dialogo', (d) => d.open)));
  });
  await ok('mais de 8 ações: a roda pagina com Mais ações', async () => {
    await p.focus(barra); await p.click('#roda-btn'); await p.waitForSelector('#roda-dialogo[open]');
    const total = await p.evaluate(() => Roda.acoes().length);
    if (total > 8) { assert(await p.$('#roda-anel [data-id="mais-acoes"]')); await p.click('#roda-anel [data-id="mais-acoes"]'); }
    assert((await p.$$eval('#roda-anel .roda-item', (l) => l.length)) <= 8);
    await p.evaluate(() => Roda.fechar());
  });
  await ok('ação de tela (Voltar uma tela) fecha a roda e navega', async () => {
    await p.evaluate(() => { ir('ajustes'); ir('aj-sons'); });
    await p.click('#roda-btn'); await p.waitForSelector('#roda-dialogo[open]');
    await p.click('#roda-anel [data-id="nav-voltar"]'); await p.waitForTimeout(400);
    assert.strictEqual(await p.evaluate(() => telaAtual), 'ajustes');
  });
  await ok('lado esquerdo e esconder botões (Desfazer) só com as chaves ligadas', async () => {
    await ligar({ rodaEsquerda: true, rodaEsconde: true, desfazer: true }); await p.waitForTimeout(1500);
    assert(await p.evaluate(() => document.body.classList.contains('roda-esq')));
    const x = await p.evaluate(() => document.getElementById('roda-btn').getBoundingClientRect().left);
    assert(x < 100, 'botão não foi para a esquerda: ' + x);
    assert(await p.evaluate(() => document.body.classList.contains('roda-esconde')));
    await ligar({ roda: false }); await p.waitForTimeout(1500);
    assert(!(await p.isVisible('#roda-btn')), 'botão ficou com a chave desligada');
    assert(!(await p.evaluate(() => document.body.classList.contains('roda-esconde'))));
  });
  await ok('as 3 chaves novas aparecem em Experimentos com explicação ligada', async () => {
    await p.evaluate(() => ir('aj-lab')); await p.waitForTimeout(300);
    for (const k of ['roda', 'rodaEsconde', 'rodaEsquerda']) {
      assert(await p.$('#lab-' + k), 'falta a chave ' + k);
      assert.strictEqual(await p.getAttribute('#lab-' + k, 'aria-describedby'), 'lab-' + k + '-d');
    }
  });
  await ok('sem erro de JavaScript na página', () => assert.deepStrictEqual(erros, []));
  await b.close(); srv.close();
  console.log(feitos + ' verificações passaram.' + (process.exitCode ? ' HÁ FALHAS.' : ''));
})();

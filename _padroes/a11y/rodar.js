// Teste de acessibilidade dos apps em WebView: node _padroes/a11y/rodar.js [app ...]   (sem nome: todos de apps.js)
// O Ânima tem teste próprio, com cenários de estado: node tarot-acessivel/ferramentas/testar_acessibilidade.js
// Código de saída: 1 se algum app com `rigido: true` tiver falha; 2 se o teste quebrar. A11Y_VERBOSO=1 lista cada tela.
const path = require('path');
const { chromium } = require('playwright');
const { servir, auditar, auditarDocumento } = require('./auditar.js');
const APPS = require('./apps.js');
const RAIZ = path.join(__dirname, '..', '..');

async function rodarApp(browser, chave, cfg) {
  const arquivo = path.join(RAIZ, cfg.entrada);
  const srv = await servir(path.dirname(arquivo));
  const ctx = await browser.newContext({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 1, locale: 'pt-BR' });
  const p = await ctx.newPage();
  const errosJs = [];
  p.on('pageerror', (e) => errosJs.push(String(e).split('\n')[0]));
  const out = []; let falhas = 0, avisos = 0, abertas = 0; const naoAbriu = [];
  try {
    await p.goto('http://127.0.0.1:' + srv.address().port + '/' + path.basename(arquivo));
    await p.waitForTimeout(1500);
    await p.addScriptTag({ content: auditar.toString() + '\n' + auditarDocumento.toString() });
    if (cfg.preparo) { const e = await p.evaluate((c) => { try { (0, eval)(c); return ''; } catch (x) { return x.message; } }, cfg.preparo); if (e) out.push('AVISO: o preparo falhou (' + e + '); telas que dependem dele podem dar falha falsa.'); }
    const doc = await p.evaluate(() => auditarDocumento());
    if (doc.length) { out.push('DOCUMENTO'); doc.forEach((f) => out.push('  FALHA: ' + f)); falhas += doc.length; }
    const registrar = (rotulo, r) => {
      falhas += r.falhas.length; avisos += r.avisos.length; abertas++;
      if (process.env.A11Y_VERBOSO) out.push('conferida: ' + rotulo + ', ' + r.controles + ' controles');
      if (r.falhas.length || r.avisos.length) {
        out.push('TELA ' + rotulo + ' (' + r.controles + ' controles)');
        r.falhas.forEach((f) => out.push('  FALHA: ' + f));
        r.avisos.forEach((f) => out.push('  aviso: ' + f));
      }
    };
    if (cfg.modo === 'secoes') {
      const ids = await p.evaluate((sel) => [...document.querySelectorAll(sel)].map((e) => e.id).filter(Boolean), cfg.seletor);
      for (const id of ids) {
        const nome = id.slice(cfg.prefixo.length);
        const erro = await p.evaluate(({ id, nome, sel, nav }) => {
          try {
            if (nav && typeof window[nav] === 'function') window[nav](nome);
            else document.querySelectorAll(sel).forEach((s) => { s.hidden = s.id !== id; });
            const e = document.getElementById(id);
            return e.hidden ? 'a tela continuou escondida depois de abrir' : '';
          } catch (e) { return 'falhou ao abrir: ' + e.message; }
        }, { id, nome, sel: cfg.seletor, nav: cfg.nav });
        if (erro) { naoAbriu.push(id + ': ' + erro); continue; }
        await p.waitForTimeout(150);
        registrar(id, await p.evaluate((i) => auditar(i), id));
      }
    } else {
      const nomes = await p.evaluate((e) => (0, eval)(e), cfg.nomes);
      for (const nome of nomes) {
        const erro = await p.evaluate(async ({ nome, nav }) => {
          try { await window[nav](nome, true); return ''; } catch (e) { return 'falhou ao abrir: ' + e.message; }
        }, { nome, nav: cfg.nav });
        if (erro) { naoAbriu.push(nome + ': ' + erro); continue; }
        await p.waitForTimeout(200);
        const vazia = await p.evaluate((r) => !document.getElementById(r).children.length, cfg.raiz);
        if (vazia) { naoAbriu.push(nome + ': a tela abriu vazia (provavelmente espera resposta do app Android)'); continue; }
        // audita a página inteira (menu de navegação incluído), não só a área que o app refaz
        registrar(nome, await p.evaluate(() => { document.body.id = document.body.id || 'a11y-corpo'; return auditar(document.body.id); }));
      }
    }
  } catch (e) { out.push('O teste quebrou neste app: ' + e.message); falhas = -1; }
  await ctx.close(); srv.close();
  const cab = [cfg.nome + ' (' + chave + '): telas conferidas ' + abertas + ', falhas ' + (falhas < 0 ? '?' : falhas) + ', avisos ' + avisos + '.'];
  if (naoAbriu.length) { out.push('NÃO ABRIRAM (sem teste):'); naoAbriu.forEach((m) => out.push('  ' + m)); }
  const unicos = [...new Set(errosJs)];
  if (unicos.length) { out.push('ERROS DE JAVASCRIPT DURANTE O TESTE:'); unicos.slice(0, 5).forEach((m) => out.push('  ' + m)); }
  return { chave, falhas, avisos, rigido: !!cfg.rigido, texto: cab.concat(out).join('\n') };
}

(async () => {
  const pedidos = process.argv.slice(2);
  const chaves = pedidos.length ? pedidos : Object.keys(APPS);
  const desconhecidos = chaves.filter((c) => !APPS[c]);
  if (desconhecidos.length) { console.log('App sem configuração em _padroes/a11y/apps.js: ' + desconhecidos.join(', ')); process.exit(2); }
  const b = await chromium.launch();
  const t0 = Date.now(); let derruba = false, quebrou = false; const textos = [];
  for (const c of chaves) {
    const r = await rodarApp(b, c, APPS[c]);
    textos.push(r.texto + (r.falhas > 0 && !r.rigido ? '\n(modo só relatar: este app ainda não derruba o fluxo)' : ''));
    if (r.falhas < 0) quebrou = true; else if (r.falhas > 0 && r.rigido) derruba = true;
  }
  await b.close();
  console.log(textos.join('\n\n') + '\n\nTempo: ' + ((Date.now() - t0) / 1000).toFixed(1) + ' s.');
  process.exit(quebrou ? 2 : derruba ? 1 : 0);
})().catch((e) => { console.log('O teste quebrou: ' + e.message); process.exit(2); });

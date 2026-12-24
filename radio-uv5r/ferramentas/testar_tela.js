// Usa a página de ponta a ponta com o rádio de mentira, pelos dois caminhos do cabo (computador e Android).
// Uso: node radio-uv5r/ferramentas/testar_tela.js [foto.jpg]   (precisa do Playwright)
const assert = require('assert');
const path = require('path');
const { chromium } = require('playwright');
const { novoRadio } = require('./radio_falso.js');
const pagina = 'file://' + path.join(__dirname, '..', 'web', 'index.html');

(async () => {
  const nav = await chromium.launch();
  for (const [caminho, tipo] of [['pc', 'classico'], ['pc', 'rm'], ['android', 'mini']]) {
    const p = await nav.newPage({ viewport: { width: 412, height: 900 }, acceptDownloads: true });
    const erros = [], salvos = [];
    p.on('pageerror', (e) => erros.push(e.message));
    p.on('download', (d) => salvos.push(d.suggestedFilename()));
    const radio = novoRadio(tipo);
    let baud = 0;
    await p.exposeFunction('falsoAbrir', (b) => { baud = b; radio.reiniciar(); });
    await p.exposeFunction('falsoEscrever', (d) => radio.receber(d, baud));
    await p.exposeFunction('falsoSalvar', (n) => { salvos.push(n); });
    await p.addInitScript((caminho) => {
      if (caminho === 'pc') {
        let ctrl = null;
        const porta = {
          open: async (o) => {
            await falsoAbrir(o.baudRate);
            porta.readable = new ReadableStream({ start(c) { ctrl = c; } });
            porta.writable = new WritableStream({ write: async (u) => { const r = await falsoEscrever(Array.from(u)); if (r.length) ctrl.enqueue(Uint8Array.from(r)); } });
          },
          setSignals: async () => {}, close: async () => {},
        };
        Object.defineProperty(navigator, 'serial', { value: { getPorts: async () => [], requestPort: async () => porta } });
      } else {
        let fila = [];
        window.Cabo = {
          salvar: (n) => { falsoSalvar(n); return true; }, tema() {}, atualizar() {},
          pedir: async (id, acao, json) => {
            const a = JSON.parse(json);
            let r = '';
            if (acao === 'abrir') { fila = []; await falsoAbrir(a.baud); }
            if (acao === 'escrever') fila.push(...await falsoEscrever(Array.from(atob(a.d), (c) => c.charCodeAt(0))));
            if (acao === 'ler') r = btoa(String.fromCharCode(...fila.splice(0, a.n)));
            if (acao === 'limpar') fila = [];
            caboVolta(id, true, r);
          },
        };
      }
    }, caminho);
    await p.goto(pagina);
    await p.evaluate(() => { Radio.config.pausa = 0; });
    const status = () => p.locator('#status').textContent();
    const esperar = (re) => p.waitForFunction((s) => new RegExp(s).test(document.getElementById('status').textContent), re, { timeout: 60000 });

    await p.selectOption('#modelo', tipo);
    await p.click('#bt-ler');
    await esperar('Li o rádio');
    await p.click('#bt-novo');
    await p.fill('#c-nome', 'Repetidora');
    await p.fill('#c-rx', '146,940');
    await p.selectOption('#c-modo', 'menos');
    await p.fill('#c-desloc', '0,6');
    await p.selectOption('#c-tomtx', '88.5');
    await p.click('#form-canal button[type=submit]');
    await esperar('Canal guardado');
    assert.match(await p.locator('#canais button').first().textContent(), /REPETID|Repetidora.*146,94/i);

    if (tipo === 'classico') {
      assert(await p.locator('#bt-aviao').isHidden());
      await p.click('#bt-limites');
      await p.click('#bt-abrirfaixas');
      await p.click('#form-limites button[type=submit]');
      await esperar('Faixas guardadas');
    } else {
      assert(await p.locator('#bt-limites').isHidden());
      await p.click('#bt-aviao');
      await esperar('só para escuta');
    }
    await p.click('#bt-gravar');
    const lista = await p.locator('#mudancas').textContent();
    assert.match(lista, /Criar/);
    if (tipo === 'classico') assert.match(lista, /Faixas: VHF 130 a 176/);
    await p.click('#bt-sim');
    await esperar('Gravado e conferido|Não deu certo');
    assert.match(await status(), /Gravado e conferido/);
    assert(radio.gravacoes.length > 0);
    assert(salvos.some((n) => /leitura/.test(n)) && salvos.some((n) => /antes-de-gravar/.test(n)), 'backups: ' + salvos);
    assert.deepStrictEqual(erros, []);
    if (process.argv[2] && tipo === 'classico') await p.screenshot({ path: process.argv[2], type: 'jpeg' });
    console.log('ok', caminho, tipo);
    await p.close();
  }
  await nav.close();
})().catch((e) => { console.error(e); process.exit(1); });

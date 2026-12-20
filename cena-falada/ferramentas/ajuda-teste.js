// Ajuda comum aos testes da página do Linear Video (sem aparelho).
// abrir(dados, ponte): página com a ponte Android falsa (Proxy que devolve '' para qualquer método; `ponte` é código
// que roda na página e devolve um objeto com os métodos que o teste quer observar) e os projetos `dados` guardados.
// conferir(nome, condição, extra): conta e guarda a falha com o que veio. fim(): imprime o resumo e sai com 0 ou 1.
'use strict';
const path = require('path');
let chromium;
try { ({ chromium } = require('playwright')); } catch (e) { ({ chromium } = require('/opt/node22/lib/node_modules/playwright')); }
const URL = 'file://' + path.join(__dirname, '..', 'web', 'index.html');

function novoTeste(titulo) {
  let ok = 0; const falhas = [], erros = [];
  let browser = null;
  const t = {
    conferir(nome, cond, extra) { if (cond) ok++; else falhas.push(nome + (extra !== undefined ? ' => ' + JSON.stringify(extra) : '')); },
    async abrir(dados, ponte) {
      if (!browser) browser = await chromium.launch();
      const pg = await browser.newPage();
      pg.on('pageerror', e => erros.push(String(e.message || e).split('\n')[0]));
      pg.on('console', m => { if (m.type() === 'error') erros.push('console.error: ' + m.text()); });
      await pg.addInitScript(({ dados, ponte }) => {
        const extra = ponte ? (0, eval)('(' + ponte + ')')() : {};
        window.Android = new Proxy(extra, { get: (o, k) => (k in o ? o[k] : k === 'then' ? undefined : () => '') });
        localStorage.clear();
        localStorage.setItem('cena.projetos', JSON.stringify(dados));
      }, { dados, ponte: ponte ? ponte.toString() : '' });
      await pg.goto(URL);
      return pg;
    },
    async fim() {
      if (browser) await browser.close();
      const e = [...new Set(erros)];
      const linha = titulo + ': ' + ok + ' passaram, ' + falhas.length + ' falharam' + (e.length ? ', ' + e.length + ' erros de página' : '') + '.';
      console.log(linha);
      falhas.forEach(f => console.log('FALHOU: ' + f));
      e.forEach(f => console.log('ERRO DE PÁGINA: ' + f));
      process.exit(falhas.length || e.length ? 1 : 0);
    }
  };
  return t;
}
const rodar = (titulo, fn) => {
  const t = novoTeste(titulo);
  fn(t).then(() => t.fim(), e => { console.log(titulo + ': o teste quebrou: ' + (e && e.stack || e)); process.exit(1); });
};
module.exports = { rodar, URL };

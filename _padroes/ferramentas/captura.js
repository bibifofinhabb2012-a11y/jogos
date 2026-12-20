// Captura de tela leve (JPEG, qualidade 60) para conferir visual gastando poucos tokens.
// Uso: node _padroes/ferramentas/captura.js <url-ou-arquivo.html> <saida.jpg> [largura=390] [altura=844] [--tudo]
// --tudo = página inteira em vez de só a primeira tela. Uma captura por tela, escala 1.
const path = require('path');
const { chromium } = require('playwright');
(async () => {
  const [alvo, saida, l, a] = process.argv.slice(2).filter(x => !x.startsWith('--'));
  if (!alvo || !saida) { console.error('uso: captura.js <url|arquivo.html> <saida.jpg> [largura] [altura] [--tudo]'); process.exit(1); }
  const url = /^(https?|file):/.test(alvo) ? alvo : 'file://' + path.resolve(alvo);
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: +l || 390, height: +a || 844 }, deviceScaleFactor: 1 });
  await p.goto(url, { waitUntil: 'load' });
  await p.screenshot({ path: saida, type: 'jpeg', quality: 60, fullPage: process.argv.includes('--tudo') });
  await b.close();
  console.log('captura: ' + saida);
})().catch(e => { console.error('captura falhou: ' + e.message); process.exit(1); });

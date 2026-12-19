// Motor de teste de acessibilidade para páginas em WebView (usado pelo Ânima e pelos outros apps).
// Confere o que o TalkBack lê: nome acessível, alt, foco em aria-hidden, <details> nativo, ids repetidos, cabeçalho.
// auditar() e auditarDocumento() rodam DENTRO da página (por isso são autossuficientes); servir() é um servidor local simples.
const http = require('http'), fs = require('fs'), path = require('path');
const TIPOS = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css', '.json': 'application/json', '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml', '.mp3': 'audio/mpeg', '.woff2': 'font/woff2', '.ttf': 'font/ttf', '.txt': 'text/plain; charset=utf-8' };

function servir(WEB) {
  const s = http.createServer((q, r) => {
    const f = path.join(WEB, decodeURIComponent(q.url.split('?')[0]).replace(/^\/+/, '') || 'index.html');
    if (!f.startsWith(WEB) || !fs.existsSync(f) || fs.statSync(f).isDirectory()) { r.writeHead(404); return r.end(); }
    r.writeHead(200, { 'Content-Type': TIPOS[path.extname(f)] || 'application/octet-stream' });
    fs.createReadStream(f).pipe(r);
  });
  return new Promise((ok) => s.listen(0, '127.0.0.1', () => ok(s)));
}

// Roda dentro da página, para a tela atual. Devolve { falhas: [...], avisos: [...] }.
function auditar(id) {
  const tela = document.getElementById(id);
  const falhas = [], avisos = [];
  const visivel = (e) => {
    for (let n = e; n && n.nodeType === 1; n = n.parentElement) {
      if (n.hidden) return false;
      const s = getComputedStyle(n);
      if (s.display === 'none' || s.visibility === 'hidden') return false;
    }
    const r = e.getBoundingClientRect();
    return r.width > 0 && r.height > 0;
  };
  const escondidoDoLeitor = (e) => !!e.closest('[aria-hidden="true"], [inert]');
  const desc = (e) => {
    let d = e.tagName.toLowerCase();
    if (e.id) d += '#' + e.id;
    else if (e.className && typeof e.className === 'string' && e.className.trim()) d += '.' + e.className.trim().split(/\s+/)[0];
    const t = (e.textContent || '').trim().replace(/\s+/g, ' ').slice(0, 30);
    return t ? d + ' "' + t + '"' : d;
  };
  const texto = (e) => (e.textContent || '').replace(/\s+/g, ' ').trim();
  const nomeDe = (e) => {
    const al = e.getAttribute('aria-label');
    if (al && al.trim()) return al.trim();
    const lb = e.getAttribute('aria-labelledby');
    if (lb) {
      const t = lb.split(/\s+/).map((i) => { const x = document.getElementById(i); return x ? texto(x) : ''; }).join(' ').trim();
      if (t) return t;
    }
    if (e.labels && e.labels.length) { const t = [...e.labels].map(texto).join(' ').trim(); if (t) return t; }
    if (e.tagName === 'INPUT' && /^(button|submit|reset)$/.test(e.type) && e.value) return e.value;
    if (e.tagName === 'IMG') return (e.getAttribute('alt') || '').trim();
    const imgs = [...e.querySelectorAll('img[alt]')].map((i) => i.alt.trim()).join(' ').trim();
    const t = texto(e);
    if (t || imgs) return (t + ' ' + imgs).trim();
    return (e.getAttribute('title') || '').trim();
  };
  const interativos = [...tela.querySelectorAll('button, a[href], input:not([type=hidden]), select, textarea, [role=button], [role=link], [role=checkbox], [role=switch], [role=tab], [role=menuitem], [role=radio], [tabindex]:not([tabindex="-1"])')]
    .filter(visivel);

  // 1. Nome acessível
  interativos.forEach((e) => {
    if (escondidoDoLeitor(e)) return;
    const n = nomeDe(e);
    if (!n) falhas.push('sem nome acessível: ' + desc(e));
    else if (!/[\p{L}\p{N}]/u.test(n)) falhas.push('nome só de símbolo (' + JSON.stringify(n) + '): ' + desc(e));
  });
  // 2. Imagem sem alt
  [...tela.querySelectorAll('img')].filter(visivel).forEach((e) => {
    if (escondidoDoLeitor(e) || e.getAttribute('role') === 'presentation' || e.getAttribute('role') === 'none') return;
    if (!e.hasAttribute('alt')) falhas.push('imagem sem alt: ' + desc(e));
  });
  // 3. Foco dentro de área escondida do leitor
  [...tela.querySelectorAll('[aria-hidden="true"] button, [aria-hidden="true"] a[href], [aria-hidden="true"] input, [aria-hidden="true"] select, [aria-hidden="true"] textarea, button[aria-hidden="true"], a[href][aria-hidden="true"]')]
    .filter(visivel).filter((e) => e.tabIndex >= 0 && !e.disabled).forEach((e) => falhas.push('focável dentro de aria-hidden (o TalkBack acha e não lê): ' + desc(e)));
  // 4. <details> nativo (o TalkBack lê "triângulo de divulgação"; o projeto usa botão com aria-expanded)
  [...tela.querySelectorAll('details')].filter(visivel).forEach((e) => falhas.push('<details> nativo visível (trocar por botão com aria-expanded): ' + desc(e)));
  // 5. div/span clicável sem papel e sem foco
  [...tela.querySelectorAll('[onclick]')].filter(visivel).forEach((e) => {
    if (/^(BUTTON|A|INPUT|SELECT|TEXTAREA|SUMMARY)$/.test(e.tagName) || escondidoDoLeitor(e)) return;
    if (!e.getAttribute('role') || e.tabIndex < 0) falhas.push('elemento clicável sem role e sem foco de teclado: ' + desc(e));
  });
  // 6. Referências quebradas
  [...tela.querySelectorAll('[aria-labelledby],[aria-describedby],[aria-controls]')].forEach((e) => {
    ['aria-labelledby', 'aria-describedby', 'aria-controls'].forEach((a) => {
      (e.getAttribute(a) || '').split(/\s+/).filter(Boolean).forEach((i) => { if (!document.getElementById(i)) falhas.push(a + ' aponta para id que não existe (' + i + '): ' + desc(e)); });
    });
  });
  // 7. Botão que recolhe/expande sem aria-expanded (aba usa aria-selected, não conta)
  [...tela.querySelectorAll('button[aria-controls]')].filter(visivel).forEach((e) => { if (e.getAttribute('role') !== 'tab' && !e.hasAttribute('aria-expanded')) falhas.push('aria-controls sem aria-expanded: ' + desc(e)); });
  // 8. Cabeçalho da tela (o ir() leva o foco para h1/h2)
  if (![...tela.querySelectorAll('h1, h2, [role=heading]')].some(visivel)) falhas.push('a tela não tem cabeçalho visível (h1 ou h2): o foco não tem para onde ir');
  // 9. Salto de nível de cabeçalho
  let ant = 0;
  [...tela.querySelectorAll('h1,h2,h3,h4,h5,h6')].filter(visivel).forEach((h) => {
    const n = +h.tagName[1];
    if (ant && n > ant + 1) avisos.push('cabeçalho pula de h' + ant + ' para h' + n + ': ' + desc(h));
    ant = n;
  });
  // 10. Campos sem rótulo
  [...tela.querySelectorAll('input:not([type=hidden]):not([type=button]):not([type=submit]), select, textarea')].filter(visivel).forEach((e) => {
    if (!nomeDe(e) && !escondidoDoLeitor(e)) falhas.push('campo sem rótulo: ' + desc(e));
  });
  // 11. Avisos: nomes repetidos na tela, alvo pequeno
  const cont = {};
  interativos.filter((e) => !escondidoDoLeitor(e)).forEach((e) => { const n = nomeDe(e).toLowerCase(); if (n) (cont[n] = cont[n] || []).push(e); });
  Object.keys(cont).forEach((n) => { if (cont[n].length > 1 && n.length < 40) avisos.push('nome repetido ' + cont[n].length + 'x (o leitor não distingue): "' + n + '"'); });
  interativos.filter((e) => !escondidoDoLeitor(e) && !/^(INPUT)$/.test(e.tagName)).forEach((e) => {
    const r = e.getBoundingClientRect();
    if (r.width < 44 || r.height < 44) avisos.push('alvo de toque pequeno (' + Math.round(r.width) + 'x' + Math.round(r.height) + 'px, o ideal é 44): ' + desc(e));
  });
  return { falhas, avisos, controles: interativos.length };
}

// Roda dentro da página, uma vez: problemas do documento inteiro.
function auditarDocumento() {
  const falhas = [];
  if (!document.documentElement.lang) falhas.push('<html> sem lang');
  if (!document.title.trim()) falhas.push('documento sem <title>');
  const ids = {};
  document.querySelectorAll('[id]').forEach((e) => { ids[e.id] = (ids[e.id] || 0) + 1; });
  Object.keys(ids).filter((i) => ids[i] > 1).forEach((i) => falhas.push('id repetido ' + ids[i] + 'x: #' + i));
  if (!document.querySelector('meta[name=viewport]')) falhas.push('sem meta viewport');
  else if (/user-scalable\s*=\s*(no|0)|maximum-scale\s*=\s*1(\.0)?\b/.test(document.querySelector('meta[name=viewport]').content)) falhas.push('viewport bloqueia o zoom');
  return falhas;
}

module.exports = { servir, auditar, auditarDocumento };

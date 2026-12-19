// Teste de acessibilidade do Ânima (piloto): node tarot-acessivel/ferramentas/testar_acessibilidade.js
// Abre cada tela (função ir() da página) num Chromium sem janela e confere o que o TalkBack lê.
// Com A11Y_VERBOSO=1 lista também cada cenário conferido e quantos controles tinha.
// Saída: relatório em texto (também gravado em RELATORIO_A11Y.txt ao lado deste arquivo) e código 1 se houver falha.
// Não substitui o teste no aparelho: só pega erro estrutural (sem nome, sem alt, foco escondido, id repetido).
const http = require('http'), fs = require('fs'), path = require('path');
const { chromium } = require('playwright');

const WEB = path.join(__dirname, '..', 'web');
const SAIDA = path.join(__dirname, 'RELATORIO_A11Y.txt');
const TIPOS = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css', '.json': 'application/json', '.png': 'image/png', '.jpg': 'image/jpeg', '.svg': 'image/svg+xml', '.mp3': 'audio/mpeg', '.woff2': 'font/woff2', '.ttf': 'font/ttf' };

function servir() {
  const s = http.createServer((q, r) => {
    const f = path.join(WEB, decodeURIComponent(q.url.split('?')[0]).replace(/^\/+/, '') || 'index.html');
    if (!f.startsWith(WEB) || !fs.existsSync(f) || fs.statSync(f).isDirectory()) { r.writeHead(404); return r.end(); }
    r.writeHead(200, { 'Content-Type': TIPOS[path.extname(f)] || 'application/octet-stream' });
    fs.createReadStream(f).pipe(r);
  });
  return new Promise((ok) => s.listen(0, '127.0.0.1', () => ok(s)));
}

// Roda dentro da página, para a tela atual. Devolve { falhas: [...], avisos: [...] }.
function auditar(nome) {
  const tela = document.getElementById('tela-' + nome);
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


// Roda dentro da página, uma vez: cria dados de mentira (baralho próprio, consulente, consultas, tiragem, material)
// para as telas que só abrem com estado. Nada disso é gravado fora do navegador do teste.
function semear() {
  const rws = BARALHOS.find((b) => b.embutido);
  const proprio = { id: 'meu-teste', nome: 'Baralho de teste', embutido: false, criado: 1, proporcao: 350 / 600,
    cartas: [{ id: 'c1', nome: 'Carta um' }, { id: 'c2', nome: 'Carta dois' }, { id: 'c3', nome: 'Carta três' }], fotos: { c1: { w: 350, h: 600, v: 1 } } };
  BARALHOS.push(proprio);
  const tiragem = TIRAGENS.find((t) => t.id === 'tres');
  novaLeitura(rws, tiragem, 'Pessoa Teste', false);
  leitura.cartas = leitura.cartas.map((_, i) => ({ id: rws.cartas[i].id, nome: rws.cartas[i].nome, inv: i === 1 }));
  window.__leitura = JSON.parse(JSON.stringify(leitura));
  consulentes.push({ id: 'c-teste', nome: 'Pessoa Teste', nasc: '1990-03-25', hora: '14:30', lugar: 'São Paulo', notas: 'nota', criado: 1 });
  const hoje = Date.now();
  const itens = [
    { id: 'i1', tipo: 'iching', titulo: 'Hexagrama 1', pergunta: 'Devo seguir?', texto: 'primeira linha\nsegunda linha', data: hoje - 2000, nota: 'minha nota', recado: 'um recado' },
    { id: 'i2', tipo: 'calculos', titulo: 'Numerologia', pergunta: '', texto: 'texto do cálculo', data: hoje - 1000 }
  ];
  consultas.push({ id: 'q1', consulenteId: 'c-teste', data: hoje - 5000, tema: 'Amor', oraculos: ['cartas', 'iching', 'calculos'], itens, encerrada: 0 });
  consultas.push({ id: 'q2', consulenteId: 'c-teste', data: hoje - 90000000, tema: '', oraculos: ['cartas'], itens: [], encerrada: hoje - 80000000 });
  consultas.push({ id: 'q-eu', eu: true, data: hoje, itens: JSON.parse(JSON.stringify(itens)) });
  const h = JSON.parse(JSON.stringify(__leitura)); h.consultaId = 'q1'; h.consulenteId = 'c-teste'; historico.unshift(h);
  const m = novoMaterial('Material de teste', __leitura);
  m.paginas.push({ tipo: 'tiragem', titulo: __leitura.tiragem.nome, texto: 'texto da tiragem', leitura: copiaDaLeitura(__leitura) });
  m.paginas.push({ tipo: 'carta', titulo: '', texto: '', carta: { baralhoId: rws.id, id: rws.cartas[0].id, nome: rws.cartas[0].nome, inv: false, posicao: 1, papel: '' } });
  m.paginas.push({ tipo: 'texto', titulo: 'Um texto', texto: 'palavras do texto' });
  window.__mat = m.id;
  window.__rws = rws.id;
}

// Cenários das telas que só abrem com estado: { rotulo, tela, preparo (roda na página), depois (opcional, roda depois de abrir) }.
const CENARIOS = [
  { rotulo: 'consulente', tela: 'consulente', preparo: "csVendoC = 'c-teste';" },
  { rotulo: 'consulta de consulente em andamento', tela: 'consulta', preparo: "csVendoQ = 'q1'; csDefinirAtiva('q1'); csUltimoItemId = 'i1';" },
  { rotulo: 'consulta encerrada', tela: 'consulta', preparo: "csVendoQ = 'q2'; csDefinirAtiva(null); csUltimoItemId = null;" },
  { rotulo: 'consulta Para mim', tela: 'consulta', preparo: "csVendoQ = 'q-eu'; csDefinirAtiva('q-eu'); csUltimoItemId = '*';" },
  { rotulo: 'embaralhar', tela: 'embaralhar', preparo: "leitura = JSON.parse(JSON.stringify(__leitura)); leitura.cartas = leitura.cartas.map(() => null); embaralhandoClar = null;" },
  { rotulo: 'mesa, tirando', tela: 'mesa', preparo: "leituraNaMesa = JSON.parse(JSON.stringify(__leitura)); mesaSoLeitura = false; baralhoDoMonte = acharBaralho(__rws); monte = monteSemAsDaMesa(baralhoDoMonte, leituraNaMesa);", abas: true },
  { rotulo: 'mesa, só leitura', tela: 'mesa', preparo: "leituraNaMesa = JSON.parse(JSON.stringify(__leitura)); leituraNaMesa.id += 'g'; mesaSoLeitura = true;", abas: true },
  { rotulo: 'material', tela: 'material', preparo: "matAberto = __mat;" },
  { rotulo: 'página, capa', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 0;" },
  { rotulo: 'página, tiragem', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 1;" },
  { rotulo: 'página, carta', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 2;" },
  { rotulo: 'página, texto', tela: 'pagina', preparo: "matAberto = __mat; paginaAberta = 3;" },
  { rotulo: 'baralho embutido', tela: 'baralho', preparo: "baralhoAberto = __rws;" },
  { rotulo: 'baralho próprio', tela: 'baralho', preparo: "baralhoAberto = 'meu-teste';" },
  { rotulo: 'carta de baralho embutido', tela: 'carta', preparo: "baralhoAberto = __rws; cartaAberta = 0; emSequencia = false;" },
  { rotulo: 'carta própria com foto', tela: 'carta', preparo: "baralhoAberto = 'meu-teste'; cartaAberta = 0; emSequencia = false;" },
  { rotulo: 'carta própria sem foto', tela: 'carta', preparo: "baralhoAberto = 'meu-teste'; cartaAberta = 1; emSequencia = false;" },
  { rotulo: 'montagem, tirar foto', tela: 'montagem', preparo: "baralhoAberto = 'meu-teste'; MONTAGEM.comecar(); telaAtual === 'montagem' || ir('montagem', true);" },
  { rotulo: 'montagem, editor da foto', tela: 'montagem', preparo: "baralhoAberto = 'meu-teste'; MONTAGEM.editar('c1');" }
];

(async () => {
  const srv = await servir();
  const url = 'http://127.0.0.1:' + srv.address().port + '/index.html';
  const t0 = Date.now();
  const b = await chromium.launch();
  const ctx = await b.newContext({ viewport: { width: 412, height: 915 }, deviceScaleFactor: 1, locale: 'pt-BR' });
  const p = await ctx.newPage();
  const errosJs = [];
  p.on('pageerror', (e) => errosJs.push(String(e).split('\n')[0]));
  await p.goto(url);
  await p.waitForTimeout(1200);
  await p.addScriptTag({ content: auditar.toString() + '\n' + auditarDocumento.toString() + '\n' + semear.toString() });
  await p.evaluate(() => semear());

  const out = [];
  let totalFalhas = 0, totalAvisos = 0;
  const doc = await p.evaluate(() => auditarDocumento());
  if (doc.length) { out.push('DOCUMENTO'); doc.forEach((f) => out.push('  FALHA: ' + f)); totalFalhas += doc.length; }

  const cobertas = new Set(CENARIOS.map((c) => c.tela));
  const todas = await p.evaluate(() => [...document.querySelectorAll('section.tela')].map((t) => t.id.replace(/^tela-/, '')));
  const telas = todas.filter((n) => !cobertas.has(n));
  const naoAbriu = [];
  for (const nome of telas) {
    const abriu = await p.evaluate((n) => {
      try { ir(n, true); return document.getElementById('tela-' + n).hidden ? 'a tela continuou escondida depois de ir()' : ''; }
      catch (e) { return 'ir() lançou: ' + e.message; }
    }, nome);
    if (abriu) { naoAbriu.push(nome + ': ' + abriu); continue; }
    await p.waitForTimeout(120);
    const r = await p.evaluate((n) => auditar(n), nome);
    totalFalhas += r.falhas.length; totalAvisos += r.avisos.length;
    if (r.falhas.length || r.avisos.length) {
      out.push('TELA ' + nome + ' (' + r.controles + ' controles)');
      r.falhas.forEach((f) => out.push('  FALHA: ' + f));
      r.avisos.forEach((f) => out.push('  aviso: ' + f));
    }
  }
  // telas com estado: cada cenário prepara os dados e abre a tela; a mesa é conferida em todas as abas
  let cenariosOk = 0;
  const registrar = (rotulo, r, cont) => {
    totalFalhas += r.falhas.length; totalAvisos += r.avisos.length;
    if (process.env.A11Y_VERBOSO) out.push('conferida: ' + rotulo + ', ' + cont + ' controles');
    if (r.falhas.length || r.avisos.length) {
      out.push('TELA ' + rotulo + ' (' + cont + ' controles)');
      r.falhas.forEach((f) => out.push('  FALHA: ' + f));
      r.avisos.forEach((f) => out.push('  aviso: ' + f));
    }
  };
  for (const c of CENARIOS) {
    const abriu = await p.evaluate(({ preparo, tela }) => {
      try {
        (0, eval)(preparo);
        ir(tela, true);
        return document.getElementById('tela-' + tela).hidden ? 'a tela continuou escondida (o app voltou para outra tela)' : '';
      } catch (e) { return 'falhou: ' + e.message; }
    }, c);
    if (abriu) { naoAbriu.push(c.rotulo + ': ' + abriu); continue; }
    cenariosOk++;
    await p.waitForTimeout(150);
    if (c.abas) {
      const abas = await p.evaluate(() => ABAS_MESA.slice());
      for (const a of abas) {
        await p.evaluate((n) => mostrarAba(n), a);
        const r = await p.evaluate((n) => auditar(n), c.tela);
        registrar(c.rotulo + ', aba ' + a, r, r.controles);
      }
    } else {
      const r = await p.evaluate((n) => auditar(n), c.tela);
      registrar(c.rotulo, r, r.controles);
    }
  }
  await b.close(); srv.close();

  const cab = [
    'Teste de acessibilidade do Ânima (piloto), ' + new Date().toISOString().slice(0, 16).replace('T', ' ') + ' UTC',
    'Telas abertas: ' + (todas.length - naoAbriu.filter((m) => !CENARIOS.some((c) => m.startsWith(c.rotulo + ':'))).length) + ' de ' + todas.length + ', mais ' + cenariosOk + ' de ' + CENARIOS.length + ' cenários com estado. Falhas: ' + totalFalhas + '. Avisos: ' + totalAvisos + '. Tempo: ' + ((Date.now() - t0) / 1000).toFixed(1) + ' s.',
    'Falha = o TalkBack lê errado ou não lê. Aviso = vale olhar, mas pode ser intencional.',
    ''
  ];
  if (naoAbriu.length) { out.push('TELAS OU CENÁRIOS QUE NÃO ABRIRAM (ficaram sem teste):'); naoAbriu.forEach((m) => out.push('  ' + m)); }
  if (errosJs.length) { out.push('ERROS DE JAVASCRIPT DURANTE O TESTE:'); [...new Set(errosJs)].slice(0, 10).forEach((m) => out.push('  ' + m)); }
  const rel = cab.concat(out).join('\n') + '\n';
  fs.writeFileSync(SAIDA, rel);
  console.log(rel);
  process.exit(totalFalhas ? 1 : 0);
})().catch((e) => { console.log('O teste quebrou: ' + e.message); process.exit(2); });

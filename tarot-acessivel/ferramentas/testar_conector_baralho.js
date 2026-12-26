// Teste do baralho próprio no conector do Claude: node tarot-acessivel/ferramentas/testar_conector_baralho.js
// Roda conector/conector.js no Node, com um armazenamento de mentira no lugar do Durable Object e uma mesa de mentira,
// e o app no Chromium mandando um baralho de verdade pelo botão. Não substitui o teste na Cloudflare nem no aparelho.
const fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), assert = require('assert');
const { execFileSync } = require('child_process');
const { chromium } = require('playwright');
const { servir } = require('../../_padroes/a11y/auditar.js');
const CON = path.join(__dirname, '..', 'conector'), WEB = path.join(__dirname, '..', 'web');

class Guarda {
  constructor() { this.m = new Map(); }
  async get(k) { return structuredClone(this.m.get(k)); }
  async put(k, v) { for (const [a, b] of typeof k === 'string' ? [[k, v]] : Object.entries(k)) this.m.set(a, structuredClone(b)); }
  async delete(k) { for (const a of [].concat(k)) this.m.delete(a); }
  async list({ prefix }) { return new Map([...this.m].filter(([k]) => k.startsWith(prefix)).sort()); }
  async getAlarm() { return 1; }
  async setAlarm() {}
}

(async () => {
  const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'conector-'));
  const gerado = path.join(CON, 'dados-gerados.mjs'), jaHavia = fs.existsSync(gerado);
  execFileSync('node', [path.join(CON, 'preparar.js')]);
  fs.copyFileSync(gerado, path.join(tmp, 'dados-gerados.mjs'));
  if (!jaHavia) fs.unlinkSync(gerado);
  fs.copyFileSync(path.join(CON, 'conector.js'), path.join(tmp, 'conector.mjs'));
  const { default: worker, Caixa } = await import(path.join(tmp, 'conector.mjs'));

  const mesa = { arquivos: {}, estado: null };
  const env = { MESA_SVC: { fetch: async (r) => {
    const p = new URL(r.url).pathname;
    if (p === '/api/mesa') return Response.json({ id: 'mesa1', segredo: 's', expira: Date.now() + 864e5 });
    if (/^\/api\/mesa\/mesa1\/arquivo\/[a-z0-9-]{1,60}$/.test(p)) { mesa.arquivos[p] = (await r.arrayBuffer()).byteLength; return Response.json({ ok: true }); }
    if (p.endsWith('/estado')) { mesa.estado = await r.json(); return Response.json({ versao: 1 }); }
    return new Response('', { status: 404 });
  } } };
  const caixas = {};
  env.CAIXA = { idFromName: (n) => n, get: (n) => (caixas[n] = caixas[n] || new Caixa({ storage: new Guarda() }, env)) };
  let fotosRecebidas = 0, falharFoto = 0;
  const srvC = http.createServer(async (q, r) => {
    const partes = []; for await (const x of q) partes.push(x);
    if (q.method === 'PUT' && q.url.includes('/foto/')) { if (falharFoto && ++fotosRecebidas === falharFoto) { r.writeHead(500, { 'Access-Control-Allow-Origin': '*' }); return r.end(); } if (!falharFoto) fotosRecebidas++; }
    const res = await worker.fetch(new Request('http://x' + q.url, { method: q.method, headers: q.headers, body: ['GET', 'HEAD', 'OPTIONS'].includes(q.method) ? undefined : Buffer.concat(partes) }), env);
    r.writeHead(res.status, Object.fromEntries(res.headers)); r.end(Buffer.from(await res.arrayBuffer()));
  });
  await new Promise((ok) => srvC.listen(0, '127.0.0.1', ok));
  const base = 'http://127.0.0.1:' + srvC.address().port;
  const srvW = await servir(WEB), nav = await chromium.launch();
  let feitos = 0;
  const ok = (cond, nome) => { assert(cond, nome); feitos++; console.log('ok: ' + nome); };
  try {
    const p = await nav.newPage(), erros = [];
    p.on('pageerror', (e) => erros.push(String(e)));
    await p.addInitScript((s) => {
      window.__servidorConector = s;
      if (localStorage.getItem('teste.baralhos')) return;
      const cartas = ['O Louco', 'A Morte', 'Ás de Copas', 'Dois de Paus', 'Rei de Ouros'].map((nome, i) => ({ id: 'k' + (i + 1), nome, descricao: i ? '' : 'Um salto no escuro' }));
      cartas.push({ id: 'k6', nome: 'Verso' }, { id: 'k7', nome: 'Carta sem foto' });
      const fotos = {}; cartas.slice(0, 6).forEach((c) => { fotos[c.id] = { v: 1, w: 350, h: 600 }; });
      localStorage.setItem('teste.baralhos', JSON.stringify({ bmeu: { nome: 'Baralho da Bruxa', criado: 1, prox: 8, cartas, fotos } }));
    }, base);
    await p.route('**/meus/**', (r) => r.fulfill({ path: path.join(WEB, 'rws', 'm00.jpg'), contentType: 'image/jpeg' }));
    await p.goto('http://127.0.0.1:' + srvW.address().port + '/index.html');
    await p.waitForTimeout(1200);
    const chave = await p.evaluate(() => cnChave());
    const mcp = async (name, args, k) => {
      const r = await (await fetch(base + '/mcp/' + (k || chave), { method: 'POST', body: JSON.stringify({ jsonrpc: '2.0', id: 1, method: 'tools/call', params: { name, arguments: args || {} } }) })).json();
      const t = r.result.content[0].text;
      return r.result.isError ? { erro: t } : (() => { try { return JSON.parse(t); } catch (e) { return t; } })();
    };
    const mandar = async () => {
      await p.evaluate(() => { window.__falas = []; const f = window.__falarAntes || (window.__falarAntes = falar); falar = (t, u) => { window.__falas.push(t); f(t, u); }; baralhoAberto = 'bmeu'; ir('baralho'); $('bd-acoes-abrir').click(); });
      await p.click('#bd-claude');
      await p.waitForFunction(() => window.__falas.some((t) => /^(Pronto|Não consegui)/.test(t)), null, { timeout: 15000 });
      return p.evaluate(() => window.__falas[window.__falas.length - 1]);
    };

    ok((await mcp('listar_baralhos')).baralhos.length === 5, 'antes de mandar, só os cinco do app');
    falharFoto = 3; fotosRecebidas = 0;
    ok(/continuar de onde parou/.test(await mandar()), 'queda no meio é avisada');
    falharFoto = 0; fotosRecebidas = 0;
    ok(/está disponível no Claude, com 6 cartas/.test(await mandar()) && fotosRecebidas === 3, 'mandar de novo continua de onde parou');
    const l = (await mcp('listar_baralhos')).baralhos.find((b) => b.id === 'bmeu');
    ok(l && l.nome === 'Baralho da Bruxa' && l.cartas === 6 && l.com_foto === 5, 'aparece na lista, sem o Verso');
    ok((await mcp('listar_baralhos', {}, 'a'.repeat(64))).baralhos.length === 5, 'outra chave não vê o baralho');
    const s = await mcp('sortear_cartas', { baralho: 'bmeu', quantidade: 6 });
    ok(new Set(s.cartas.map((c) => c.id)).size === 6 && !s.cartas.some((c) => c.nome === 'Verso'), 'sorteia sem repetir e sem o Verso');
    ok(s.cartas.find((c) => c.nome === 'O Louco').descricao === 'Um salto no escuro', 'a descrição vem junto');
    const e = await mcp('sortear_cartas', { baralho: 'bmeu', tiragem: 'europeu' });
    ok(e.cartas.length === 3 && ['O Louco', 'A Morte'].includes(e.cartas[0].nome) && !e.cartas.slice(1).some((c) => c.nome === 'Carta sem foto'), 'método europeu separa maior e menor');
    ok(/só para tarot/.test((await mcp('sortear_cartas', { baralho: 'lenormand', tiragem: 'europeu' })).erro), 'método europeu recusa Lenormand');
    ok((await mcp('sortear_cartas', { tiragem: 'celta' })).cartas.length === 10, 'o tarot do app continua sorteando');
    ok(/desconhecido/.test((await mcp('sortear_cartas', { baralho: 'nada', quantidade: 1 })).erro), 'baralho desconhecido dá erro');
    const m = await mcp('criar_mesa', { baralho: 'bmeu', cartas: [{ id: 'k1' }, { id: 'k7' }] });
    ok(m.link && mesa.arquivos['/api/mesa/mesa1/arquivo/c-0'] > 1000 && mesa.estado.cartas[0].img.endsWith('/c-0') && mesa.estado.cartas[1].img === '', 'a mesa leva a foto; carta sem foto vai só com o nome');
    await mcp('criar_mesa', { baralho: 'rws', cartas: [{ id: 'm00' }] });
    ok(mesa.estado.cartas[0].img === '/carta/rws/m00.jpg', 'a mesa do tarot do app não mudou');

    fotosRecebidas = 0;
    await p.evaluate(() => { const o = JSON.parse(localStorage.getItem('teste.baralhos')); o.bmeu.fotos.k2.v = 2; o.bmeu.cartas = o.bmeu.cartas.filter((c) => c.id !== 'k5'); delete o.bmeu.fotos.k5; localStorage.setItem('teste.baralhos', JSON.stringify(o)); carregarBaralhos(); });
    await mandar();
    const l2 = (await mcp('listar_baralhos')).baralhos.find((b) => b.id === 'bmeu');
    ok(fotosRecebidas === 1 && l2.cartas === 5 && l2.com_foto === 4, 'atualizar manda só a foto mudada e tira a carta apagada');
    ok(await p.evaluate(() => $('bd-claude').textContent === 'Atualizar no Claude' && !$('bd-claude-tirar').hidden), 'os botões mudam depois de mandar');

    await p.evaluate(() => $('bd-acoes-abrir').click());
    await p.click('#bd-claude-tirar'); await p.click('#dlg-sim'); await p.waitForTimeout(500);
    const g = Object.values(caixas).map((c) => [...c.st.m.keys()]).flat();
    ok((await mcp('listar_baralhos')).baralhos.length === 5 && !g.some((k) => /^[bif]:/.test(k)), 'tirar do Claude apaga nomes e fotos do servidor');
    ok(await p.evaluate(() => !!acharBaralho('bmeu') && $('bd-claude-tirar').hidden), 'no aparelho o baralho continua');

    await mandar();
    await p.evaluate(() => $('bd-acoes-abrir').click());
    await p.click('#bd-apagar'); await p.click('#dlg-sim'); await p.waitForTimeout(600);
    ok((await mcp('listar_baralhos')).baralhos.length === 5, 'apagar o baralho no app tira do Claude também');
    ok((await fetch(base + '/api/baralho/x', { method: 'PUT', body: '{}' })).status === 401, 'sem a chave, recusa');
    ok(!erros.length, 'nenhum erro de JavaScript: ' + erros.join('; '));
    console.log(feitos + ' conferências, todas passaram.');
  } finally { await nav.close(); srvC.close(); srvW.close(); fs.rmSync(tmp, { recursive: true, force: true }); }
})().catch((e) => { console.error('FALHOU: ' + (e.message || e)); process.exit(1); });

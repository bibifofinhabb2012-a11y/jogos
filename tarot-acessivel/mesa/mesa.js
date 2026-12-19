// Ânima: link da mesa para o consulente. A oraculista cria uma mesa, manda o link, e o consulente vê as cartas aparecerem ao vivo no navegador.
// Rotas:
//   POST   /api/mesa                         cria ({dias}) -> {id, segredo, expira}
//   PUT    /api/mesa/:id/estado              a tiragem (JSON), com Authorization: Bearer segredo
//   GET    /api/mesa/:id/estado              {versao, estado, expira}
//   PUT    /api/mesa/:id/arquivo/:nome       som, logo ou foto de carta (até 1,8 MB), com o segredo
//   GET    /api/mesa/:id/arquivo/:nome
//   DELETE /api/mesa/:id                     apaga tudo, com o segredo
//   GET    /api/mesa/:id/ao-vivo             WebSocket: manda o estado a cada mudança
//                                            ?papel=oraculista&s=segredo: a conexão de quem atende (chamada de som e vídeo)
//   Chamada (WebRTC, versão 1.14): pelo mesmo WebSocket passam os sinais {para, sinal} entre quem atende e cada cliente.
//     quem atende recebe {pessoas: [ids]} ao entrar, {chegou: id} e {saiu: id}, e {de: id, sinal} dos consulentes;
//     cada cliente recebe {sinal} de quem atende. para: id de um cliente, ou "todos".
//   Conversa por escrito (versão 1.17): {chat: texto, nome?} pelo mesmo WebSocket, de quem atende ou do consulente.
//     O servidor guarda (até 300 mensagens de até 1000 letras, apagadas junto com a mesa) e manda a todos {chat: msg};
//     ao conectar, cada um recebe {chatHist: [msg...]}. msg = {n, de: 'o' | 'c', quem, t, quando}.
//     Com estado.chat === false (quem atende fechou), o consulente recebe {chatFechado: true}.
//   GET    /api/mesa/:id/qr/:cobranca        QR Code (SVG) do Pix copia e cola dessa cobrança, feito aqui (qrcode-generator, MIT)
//   GET    /api/par/:sala?papel=pc|celular   WebSocket (versão 1.23, Ânima para Windows): o celular como baralho do
//                                            computador quando os dois não estão no mesmo Wi-Fi. A sala é o hash do código
//                                            que o computador mostra; as mensagens vêm cifradas (AES-GCM com a chave tirada
//                                            do código) e o servidor só repassa de um para o outro. Avisos do servidor:
//                                            {"_par": true|false} (o outro lado está ou não está conectado).
//   GET    /m/:id                            a página do consulente
//   GET    /sinos.js, /som/:nome, /carta/:pasta/:arquivo
import PAGINA from './cliente.html';
import SINOS from './sinos.txt';
import TIGELA from './sons/tigela-nepal.mp3';
import TINGSHA from './sons/tingsha.mp3';
import qrcode from 'qrcode-generator';

const CARTAS = 'https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/tarot-acessivel/web/';
const PASTAS = new Set(['rws', 'lenormand', 'lenormand-limpo', 'sibilla']);
const SONS = { 'tigela-nepal': TIGELA, tingsha: TINGSHA };
const MAX_ARQUIVO = 1800000, MAX_ESTADO = 200000, MAX_ARQUIVOS = 120, MAX_SINAL = 30000, MAX_CHAT = 300, MAX_LETRAS = 1000;
const CORS = { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, POST, PUT, DELETE, OPTIONS', 'Access-Control-Allow-Headers': 'Authorization, Content-Type', 'Access-Control-Max-Age': '86400' };

const resposta = (corpo, status, cab) => new Response(corpo, { status: status || 200, headers: Object.assign({}, CORS, cab || {}) });
const json = (o, status) => resposta(JSON.stringify(o), status, { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
const erro = (msg, status) => json({ erro: msg }, status);

function aleatorio(n, letras) {
  const b = crypto.getRandomValues(new Uint8Array(n));
  return Array.from(b, (x) => letras[x % letras.length]).join('');
}
async function hash(t) {
  const d = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(t));
  return Array.from(new Uint8Array(d), (x) => x.toString(16).padStart(2, '0')).join('');
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url), p = url.pathname;
    if (req.method === 'OPTIONS') return resposta(null, 204);
    if (p === '/' ) return resposta('anima-mesa: servidor do link da mesa do app Ânima.', 200, { 'Content-Type': 'text/plain; charset=utf-8' });
    if (p === '/sinos.js') return resposta(SINOS, 200, { 'Content-Type': 'text/javascript; charset=utf-8', 'Cache-Control': 'public, max-age=3600' });
    let m = p.match(/^\/som\/([a-z-]+)\.mp3$/);
    if (m) return SONS[m[1]] ? resposta(SONS[m[1]], 200, { 'Content-Type': 'audio/mpeg', 'Cache-Control': 'public, max-age=86400' }) : erro('som não existe', 404);
    m = p.match(/^\/carta\/([a-z-]+)\/([A-Za-z0-9_-]{1,40}\.jpg)$/);
    if (m) {
      if (!PASTAS.has(m[1])) return erro('pasta não existe', 404);
      const r = await fetch(CARTAS + m[1] + '/' + m[2], { cf: { cacheTtl: 604800, cacheEverything: true } });
      if (!r.ok) return erro('carta não achada', 404);
      return resposta(r.body, 200, { 'Content-Type': 'image/jpeg', 'Cache-Control': 'public, max-age=604800' });
    }
    m = p.match(/^\/m\/([A-Za-z0-9]{8,20})\/?$/);
    if (m) return resposta(PAGINA, 200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-cache', 'Referrer-Policy': 'no-referrer', 'X-Robots-Tag': 'noindex' });
    if (p === '/api/mesa' && req.method === 'POST') {
      let dias = 7;
      try { const c = await req.json(); dias = Number(c.dias) || 7; } catch (e) { /* 7 dias */ }
      dias = [1, 7, 30].includes(dias) ? dias : 7;
      const id = aleatorio(12, 'abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789');
      const segredo = aleatorio(32, '0123456789abcdef');
      const obj = env.MESA.get(env.MESA.idFromName(id));
      return obj.fetch('https://mesa/criar', { method: 'POST', body: JSON.stringify({ id, segredo, dias }) });
    }
    m = p.match(/^\/api\/par\/([a-f0-9]{32,64})$/);
    if (m) {
      if (req.headers.get('Upgrade') !== 'websocket') return erro('só WebSocket', 426);
      const obj = env.PAR.get(env.PAR.idFromName(m[1]));
      return obj.fetch(new Request('https://par/' + url.search, req));
    }
    m = p.match(/^\/api\/mesa\/([A-Za-z0-9]{8,20})(\/.*)?$/);
    if (m) {
      if (m[2] === '/criar') return erro('não existe', 404);
      const obj = env.MESA.get(env.MESA.idFromName(m[1]));
      return obj.fetch(new Request('https://mesa' + (m[2] || '/') + url.search, req));
    }
    return erro('não existe', 404);
  }
};

export class Mesa {
  constructor(ctx, env) {
    this.ctx = ctx;
    this.st = ctx.storage;
  }

  async autorizado(req) {
    const a = req.headers.get('Authorization') || '';
    const s = a.startsWith('Bearer ') ? a.slice(7) : '';
    const h = await this.st.get('segredo');
    return !!s && !!h && (await hash(s)) === h;
  }

  async viva() {
    const expira = await this.st.get('expira');
    if (!expira) return false;
    if (expira < Date.now()) { await this.apagar(); return false; }
    return true;
  }

  async apagar() {
    for (const ws of this.ctx.getWebSockets()) { try { ws.send(JSON.stringify({ fim: true })); ws.close(1000, 'apagada'); } catch (e) { /* já fechou */ } }
    await this.st.deleteAlarm();
    await this.st.deleteAll();
  }

  async alarm() { await this.apagar(); }

  async pacote() {
    const [versao, estado, expira] = [await this.st.get('versao'), await this.st.get('estado'), await this.st.get('expira')];
    return { versao: versao || 0, estado: estado || null, expira };
  }

  async fetch(req) {
    const url = new URL(req.url), p = url.pathname, met = req.method;
    if (p === '/criar' && met === 'POST') {
      const { id, segredo, dias } = await req.json();
      if (await this.st.get('expira')) return erro('já existe', 409);
      const expira = Date.now() + dias * 86400000;
      await this.st.put({ segredo: await hash(segredo), expira, versao: 0, arquivos: 0 });
      await this.st.setAlarm(expira);
      return json({ id, segredo, expira }, 201);
    }
    if (!(await this.viva())) return erro('Esta mesa não existe mais: o link venceu ou foi apagado.', 410);

    if (p === '/ao-vivo') {
      if (req.headers.get('Upgrade') !== 'websocket') return erro('use WebSocket', 426);
      if (this.ctx.getWebSockets().length >= 50) return erro('gente demais nesta mesa', 429);
      let papel = 'cliente', id = aleatorio(8, 'abcdefghijkmnopqrstuvwxyz23456789');
      if (url.searchParams.get('papel') === 'oraculista') {
        const s = url.searchParams.get('s') || '', h = await this.st.get('segredo');
        if (!s || !h || (await hash(s)) !== h) return erro('sem permissão', 403);
        papel = 'oraculista'; id = 'o';
        // uma conexão de quem atende por vez: a nova fica no lugar da antiga
        for (const velha of this.ctx.getWebSockets('oraculista')) { try { velha.close(4000, 'outra conexão'); } catch (e) { /* já fechou */ } }
      }
      const par = new WebSocketPair();
      this.ctx.acceptWebSocket(par[1], [papel, 'id:' + id]);
      par[1].serializeAttachment({ papel, id });
      par[1].send(JSON.stringify(await this.pacote()));
      par[1].send(JSON.stringify({ chatHist: (await this.st.get('chat')) || [] }));
      if (papel === 'oraculista') par[1].send(JSON.stringify({ pessoas: this.clientes() }));
      else this.paraOraculista({ chegou: id });
      return new Response(null, { status: 101, webSocket: par[0] });
    }
    if (p === '/estado' && met === 'GET') return json(await this.pacote());
    if (p === '/estado' && met === 'PUT') {
      if (!(await this.autorizado(req))) return erro('sem permissão', 403);
      const t = await req.text();
      if (t.length > MAX_ESTADO) return erro('grande demais', 413);
      let estado;
      try { estado = JSON.parse(t); } catch (e) { return erro('JSON estragado', 400); }
      const versao = ((await this.st.get('versao')) || 0) + 1;
      await this.st.put({ estado, versao });
      const msg = JSON.stringify(await this.pacote());
      for (const ws of this.ctx.getWebSockets()) { try { ws.send(msg); } catch (e) { /* fechou */ } }
      return json({ versao });
    }
    let q = p.match(/^\/qr\/([a-z0-9]{1,30})$/);
    if (q && met === 'GET') {
      const est = await this.st.get('estado');
      const c = est && Array.isArray(est.cobrancas) ? est.cobrancas.find((x) => x && x.id === q[1]) : null;
      if (!c || typeof c.pix !== 'string' || !c.pix || c.pix.length > 512) return erro('sem Pix', 404);
      const qr = qrcode(0, 'M');
      qr.addData(c.pix);
      qr.make();
      const svg = qr.createSvgTag({ cellSize: 6, margin: 4, scalable: true });
      return resposta(svg, 200, { 'Content-Type': 'image/svg+xml; charset=utf-8', 'Cache-Control': 'private, max-age=300' });
    }
    let m = p.match(/^\/arquivo\/([a-z0-9-]{1,60})$/);
    if (m) {
      const chave = 'arq:' + m[1];
      if (met === 'GET') {
        const a = await this.st.get(chave);
        if (!a) return erro('não existe', 404);
        return resposta(a.dados, 200, { 'Content-Type': a.tipo, 'Cache-Control': 'private, max-age=300' });
      }
      if (met === 'PUT') {
        if (!(await this.autorizado(req))) return erro('sem permissão', 403);
        const dados = await req.arrayBuffer();
        if (dados.byteLength > MAX_ARQUIVO) return erro('grande demais', 413);
        const tipo = (req.headers.get('Content-Type') || 'application/octet-stream').slice(0, 80);
        if (!/^(image|audio)\//.test(tipo)) return erro('só imagem ou som', 415);
        const novo = !(await this.st.get(chave));
        const n = (await this.st.get('arquivos')) || 0;
        if (novo && n >= MAX_ARQUIVOS) return erro('arquivos demais', 413);
        await this.st.put(chave, { tipo, dados });
        if (novo) await this.st.put('arquivos', n + 1);
        return json({ ok: true });
      }
    }
    if ((p === '/' || p === '') && met === 'DELETE') {
      if (!(await this.autorizado(req))) return erro('sem permissão', 403);
      await this.apagar();
      return json({ ok: true });
    }
    return erro('não existe', 404);
  }

  clientes() {
    return this.ctx.getWebSockets('cliente').map((w) => { const a = w.deserializeAttachment() || {}; return a.id; }).filter(Boolean);
  }
  paraOraculista(o) {
    const t = JSON.stringify(o);
    for (const w of this.ctx.getWebSockets('oraculista')) { try { w.send(t); } catch (e) { /* fechou */ } }
  }

  async webSocketMessage(ws, msg) {
    if (msg === 'ping') { ws.send('pong'); return; }
    if (typeof msg !== 'string' || msg.length > MAX_SINAL) return;
    let m;
    try { m = JSON.parse(msg); } catch (e) { return; }
    if (m && typeof m.chat === 'string') { await this.conversa(ws, m); return; }
    if (!m || typeof m.sinal !== 'object' || m.sinal === null) return;
    const eu = ws.deserializeAttachment() || {};
    if (eu.papel === 'oraculista') {
      const t = JSON.stringify({ sinal: m.sinal });
      const alvo = m.para === 'todos' ? this.ctx.getWebSockets('cliente') : this.ctx.getWebSockets('id:' + String(m.para || '').slice(0, 20));
      for (const w of alvo) { if (w !== ws) { try { w.send(t); } catch (e) { /* fechou */ } } }
    } else if (eu.id) {
      this.paraOraculista({ de: eu.id, sinal: m.sinal });
    }
  }
  async conversa(ws, m) {
    const eu = ws.deserializeAttachment() || {};
    const t = m.chat.replace(/\r/g, '').trim().slice(0, MAX_LETRAS);
    if (!t) return;
    const agora = Date.now();
    // no máximo uma mensagem a cada 0,7 s por conexão
    if (eu.ultChat && agora - eu.ultChat < 700) { try { ws.send(JSON.stringify({ chatDevagar: true })); } catch (e) { /* fechou */ } return; }
    eu.ultChat = agora; ws.serializeAttachment(eu);
    const oraculista = eu.papel === 'oraculista';
    if (!oraculista) {
      const est = await this.st.get('estado');
      if (est && est.chat === false && m.aviso !== 'pago') { try { ws.send(JSON.stringify({ chatFechado: true })); } catch (e) { /* fechou */ } return; }
    }
    const lista = (await this.st.get('chat')) || [];
    if (lista.length >= MAX_CHAT) { try { ws.send(JSON.stringify({ chatCheio: true })); } catch (e) { /* fechou */ } return; }
    const n = ((await this.st.get('chatN')) || 0) + 1;
    const quem = oraculista ? '' : String(m.nome || '').replace(/\s+/g, ' ').trim().slice(0, 40);
    const nova = { n, de: oraculista ? 'o' : 'c', quem, t, quando: agora };
    lista.push(nova);
    await this.st.put({ chat: lista, chatN: n });
    const txt = JSON.stringify({ chat: nova });
    for (const w of this.ctx.getWebSockets()) { try { w.send(txt); } catch (e) { /* fechou */ } }
  }

  webSocketClose(ws) {
    const eu = ws.deserializeAttachment() || {};
    if (eu.papel === 'cliente' && eu.id) this.paraOraculista({ saiu: eu.id });
    try { ws.close(); } catch (e) { /* já fechou */ }
  }
  webSocketError(ws) { this.webSocketClose(ws); }
}

// Sala de um computador e um celular: repassa as mensagens de um para o outro, sem ler (vêm cifradas).
const MAX_PAR = 1000000;
export class Par {
  constructor(ctx) { this.ctx = ctx; }
  outro(papel) { return this.ctx.getWebSockets(papel === 'pc' ? 'celular' : 'pc'); }
  async fetch(req) {
    const papel = new URL(req.url).searchParams.get('papel');
    if (papel !== 'pc' && papel !== 'celular') return erro('papel inválido', 400);
    // um de cada lado: quem chega de novo derruba a conexão antiga do mesmo lado
    for (const velho of this.ctx.getWebSockets(papel)) { try { velho.close(4000, 'outra conexão'); } catch (e) { /* já fechou */ } }
    const par = new WebSocketPair();
    this.ctx.acceptWebSocket(par[1], [papel]);
    const temOutro = this.outro(papel).length > 0;
    par[1].send(JSON.stringify({ _par: temOutro }));
    for (const o of this.outro(papel)) { try { o.send(JSON.stringify({ _par: true })); } catch (e) { /* já fechou */ } }
    return new Response(null, { status: 101, webSocket: par[0] });
  }
  webSocketMessage(ws, msg) {
    const papel = this.ctx.getTags(ws)[0];
    if (typeof msg !== 'string' || msg.length > MAX_PAR) return;
    if (msg === 'ping') { try { ws.send('pong'); } catch (e) { /* já fechou */ } return; }
    for (const o of this.outro(papel)) { try { o.send(msg); } catch (e) { /* já fechou */ } }
  }
  webSocketClose(ws) {
    try { ws.close(1000, 'tchau'); } catch (e) { /* já fechou */ }
    const papel = this.ctx.getTags(ws)[0];
    // se o mesmo lado já reconectou, o outro lado continua com par
    if (this.ctx.getWebSockets(papel).some((w) => w !== ws && w.readyState === 1)) return;
    for (const o of this.outro(papel)) { try { o.send(JSON.stringify({ _par: false })); } catch (e) { /* já fechou */ } }
  }
  webSocketError(ws) { this.webSocketClose(ws); }
}

// window.Android no computador: a página do Ânima (a mesma do celular) chama estes métodos como chama a Ponte.java.
// As respostas chegam pelas mesmas funções da página (window.fotoPronta, window.baralhoImportado...), com os mesmos dados.
// O que no celular é do sensor e da vibração vai para o celular ligado (web/remoto.js, window.REMOTO).
const { ipcRenderer } = require('electron');
const fs = require('fs'), path = require('path'), https = require('https'), crypto = require('crypto');
const AdmZip = require('adm-zip');
const IM = require('./imagens');

const INI = ipcRenderer.sendSync('pc:inicio');
const DADOS = INI.dados;
const RAIZ = path.join(DADOS, 'baralhos'), PERFIS = path.join(DADOS, 'perfis');
for (const p of [RAIZ, PERFIS, INI.temp, INI.saida]) fs.mkdirSync(p, { recursive: true });

// ---------- utilidades ----------
const chamar = (nome, ...a) => setTimeout(() => {
  const f = window[nome];
  if (typeof f !== 'function') return;
  try { f(...a); } catch (e) { console.error(nome, e); }
}, 0);
const msg = (e) => String((e && e.message) || e);
const idValido = (id) => /^[a-z0-9-]{1,60}$/.test(id || '');
const idPerfil = (id) => /^[a-z0-9-]{1,40}$/.test(id || '');
const NOME_ARQ = /^[a-z0-9-]{1,40}\.(jpg|png|webp|gif|mp3|m4a|ogg|opus|wav|flac|aac|3gp|amr|webm)$/;
const nada = () => {};
const pastaBaralho = (id) => (idValido(id) ? path.join(RAIZ, id) : null);
const pastaPerfil = (id) => { if (!idPerfil(id)) return null; const d = path.join(PERFIS, id); fs.mkdirSync(d, { recursive: true }); return d; };
function apagarTudo(p) { try { fs.rmSync(p, { recursive: true, force: true }); } catch (e) { /* nada */ } }
const escolher = (opcoes) => ipcRenderer.invoke('pc:escolher', opcoes);
const nomeDeArquivo = (n, ext) => { let s = String(n || '').replace(/[\\/:*?"<>|\n\r]/g, '').trim(); if (!s) s = 'Tiragem'; return s.slice(0, 80) + (ext || '.jpg'); };
function semRepetir(pasta, nome) {
  const ext = path.extname(nome), base = nome.slice(0, nome.length - ext.length);
  let f = path.join(pasta, nome), k = 2;
  while (fs.existsSync(f)) f = path.join(pasta, base + ' (' + k++ + ')' + ext);
  return f;
}
const mb = (n) => (n / 1048576).toFixed(1).replace('.', ',');
let fila = Promise.resolve();
const naFila = (f) => { fila = fila.then(f, f); return fila; };

function pedir(url, op = {}) {
  return new Promise((ok, nao) => {
    const u = new URL(url);
    const corpo = op.corpo === undefined || op.corpo === null ? null : Buffer.from(typeof op.corpo === 'string' ? op.corpo : JSON.stringify(op.corpo));
    const cab = Object.assign({ 'User-Agent': 'Anima/' + INI.versao + ' (Windows)' }, op.cabecalhos || {});
    if (corpo) { cab['Content-Type'] = cab['Content-Type'] || 'application/json; charset=utf-8'; cab['Content-Length'] = corpo.length; }
    const r = https.request({ hostname: u.hostname, path: u.pathname + u.search, method: op.metodo || (corpo ? 'POST' : 'GET'), headers: cab, timeout: op.espera || 60000 }, (res) => {
      if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location && (op.redirecoes || 0) < 5) {
        res.resume();
        pedir(new URL(res.headers.location, url).toString(), Object.assign({}, op, { redirecoes: (op.redirecoes || 0) + 1 })).then(ok, nao);
        return;
      }
      if (op.arquivo && res.statusCode < 400) {
        const total = +res.headers['content-length'] || 0;
        let feito = 0;
        const out = fs.createWriteStream(op.arquivo);
        res.on('data', (d) => { feito += d.length; if (op.andar) op.andar(feito, total); });
        res.pipe(out);
        out.on('finish', () => ok({ cod: res.statusCode, corpo: '' }));
        out.on('error', nao);
        return;
      }
      const partes = [];
      res.on('data', (d) => partes.push(d));
      res.on('end', () => ok({ cod: res.statusCode, corpo: Buffer.concat(partes).toString('utf8') }));
    });
    r.on('timeout', () => r.destroy(new Error('tempo esgotado')));
    r.on('error', (e) => nao(/ENOTFOUND|EAI_AGAIN|ENETUNREACH/.test(e.code || e.message) ? new Error('sem internet') : e));
    if (corpo) r.write(corpo);
    r.end();
  });
}

// ---------- baralhos ----------
const tamanhos = new Map(); // arquivo → {m, w, h}
function listarBaralhos() {
  const lista = [];
  let ds = [];
  try { ds = fs.readdirSync(RAIZ, { withFileTypes: true }); } catch (e) { return '[]'; }
  for (const d of ds) {
    if (!d.isDirectory() || !idValido(d.name)) continue;
    const pasta = path.join(RAIZ, d.name), j = path.join(pasta, 'baralho.json');
    try {
      const b = JSON.parse(fs.readFileSync(j, 'utf8'));
      b.id = d.name;
      const fotos = {};
      for (const n of fs.readdirSync(pasta)) {
        if (!/^[a-z0-9-]{1,60}\.jpg$/.test(n) || n.endsWith('-orig.jpg')) continue;
        const f = path.join(pasta, n), st = fs.statSync(f);
        let t = tamanhos.get(f);
        if (!t || t.m !== st.mtimeMs) { t = Object.assign({ m: st.mtimeMs }, IM.tamanhoJpeg(f)); tamanhos.set(f, t); }
        fotos[n.slice(0, -4)] = { v: Math.round(st.mtimeMs), w: t.w, h: t.h };
      }
      b.fotos = fotos;
      lista.push(b);
    } catch (e) { /* baralho estragado: fica de fora */ }
  }
  return JSON.stringify(lista);
}
function salvarBaralho(id, json) {
  const d = pastaBaralho(id);
  if (!d) return false;
  try {
    fs.mkdirSync(d, { recursive: true });
    const b = JSON.parse(json);
    delete b.fotos;
    fs.writeFileSync(path.join(d, 'baralho.json.tmp'), JSON.stringify(b, null, 1));
    fs.renameSync(path.join(d, 'baralho.json.tmp'), path.join(d, 'baralho.json'));
    return true;
  } catch (e) { return false; }
}
// apagados: para o celular apagar também, na sincronia
const arquivoApagados = path.join(RAIZ, '.apagados.json');
function apagados() { try { return JSON.parse(fs.readFileSync(arquivoApagados, 'utf8')); } catch (e) { return {}; } }
function gravarApagados(o) {
  const velho = Date.now() - 90 * 864e5, fica = {};
  for (const [k, t] of Object.entries(o || {})) if (t > velho) fica[k] = t;
  try { fs.writeFileSync(arquivoApagados, JSON.stringify(fica)); } catch (e) { /* nada */ }
}
function marcarApagado(chave) { const a = apagados(); a[chave] = Date.now(); gravarApagados(a); }
function apagarBaralho(id) {
  const d = pastaBaralho(id);
  if (!d || !fs.existsSync(d)) return false;
  apagarTudo(d); marcarApagado(id);
  return true;
}
function apagarFoto(id, carta) {
  const d = pastaBaralho(id);
  if (!d || !idValido(carta)) return false;
  try { fs.unlinkSync(path.join(d, carta + '-orig.jpg')); } catch (e) { /* não tinha */ }
  marcarApagado(id + '/' + carta + '-orig.jpg'); marcarApagado(id + '/' + carta + '.jpg');
  try { fs.unlinkSync(path.join(d, carta + '.jpg')); return true; } catch (e) { return false; }
}

/** Guarda a foto: original até 4000 px e pronta até 1600 px. */
async function guardarFoto(baralho, carta, c) {
  const d = pastaBaralho(baralho);
  if (!d || !idValido(carta)) throw new Error('carta inválida');
  fs.mkdirSync(d, { recursive: true });
  fs.writeFileSync(path.join(d, carta + '-orig.jpg'), await IM.jpeg(IM.reduzir(c, IM.ORIGINAL), 0.93));
  const pronta = IM.reduzir(c, IM.PRONTA);
  const f = path.join(d, carta + '.jpg');
  fs.writeFileSync(f, await IM.jpeg(pronta, 0.92));
  return { w: pronta.width, h: pronta.height, v: Math.round(fs.statSync(f).mtimeMs) };
}
const filtroImagens = [{ name: 'Imagens', extensions: ['jpg', 'jpeg', 'png', 'webp', 'gif', 'bmp', 'heic', 'avif'] }];
function naturalmente(a, b) { return a.localeCompare(b, 'pt-BR', { numeric: true, sensitivity: 'base' }); }

/** Sem o celular ligado, a foto de uma carta vem de um arquivo do computador. */
async function fotoDoComputador(baralho, carta) {
  const arqs = await escolher({ title: 'Foto da carta', properties: ['openFile'], filters: filtroImagens });
  if (!arqs.length) { chamar('fotoPronta', baralho, carta, '', 'cancelada'); return; }
  naFila(async () => {
    try { chamar('fotoPronta', baralho, carta, JSON.stringify(await guardarFoto(baralho, carta, await IM.abrir(arqs[0], IM.ORIGINAL))), ''); }
    catch (e) { chamar('fotoPronta', baralho, carta, '', msg(e)); }
  });
}
async function escolherFotos(baralho, listaJson) {
  const arqs = await escolher({ title: 'Fotos das cartas', properties: ['openFile', 'multiSelections'], filters: filtroImagens });
  const cartas = JSON.parse(listaJson || '[]');
  if (!arqs.length) { chamar('fotosImportadas', '[]', 'cancelado'); return; }
  arqs.sort((a, b) => naturalmente(path.basename(a), path.basename(b)));
  naFila(async () => {
    const feitas = [];
    const total = Math.min(arqs.length, cartas.length);
    for (let k = 0; k < total; k++) {
      try { await guardarFoto(baralho, cartas[k], await IM.abrir(arqs[k], IM.ORIGINAL)); feitas.push({ carta: cartas[k], arquivo: path.basename(arqs[k]) }); }
      catch (e) { feitas.push({ carta: cartas[k], erro: msg(e) }); }
      chamar('fotosProgresso', k + 1, total);
    }
    chamar('fotosImportadas', JSON.stringify(feitas), arqs.length > cartas.length ? 'sobraram ' + (arqs.length - cartas.length) + ' fotos sem carta' : '');
  });
}

/** Refaz a foto pronta a partir da original, como Fotos.ajustar do celular. */
function ajustarFoto(baralho, carta, ajusteJson) {
  naFila(async () => {
    try {
      const d = pastaBaralho(baralho);
      if (!d || !idValido(carta)) throw new Error('carta inválida');
      const orig = path.join(d, carta + '-orig.jpg');
      if (!fs.existsSync(orig)) throw new Error('esta carta não tem a foto original guardada');
      let b = await IM.abrir(orig, IM.ORIGINAL);
      const a = JSON.parse(ajusteJson), info = {};
      const folga = Math.max(0, Math.min(25, a.folga === undefined ? 3.5 : Number(a.folga))) / 100;
      if (!a.inteira) {
        let cantos = null;
        if (a.auto) {
          cantos = IM.acharCantos(b);
          info.auto = !!cantos;
          if (cantos) info.cantos = cantos.map((x) => Math.round(x * 10000) / 10000);
        } else if (Array.isArray(a.cantos) && a.cantos.length === 8) cantos = a.cantos.map(Number);
        if (cantos) { const e = IM.endireitar(b, cantos, folga, IM.ORIGINAL); if (e) b = e; }
      }
      b = IM.girar(b, Number(a.giro) || 0);
      const c = a.corte;
      if (c) {
        const lim = (v) => Math.max(0, Math.min(45, Number(v) || 0));
        const w = b.width, h = b.height;
        const e = Math.floor(w * lim(c.e) / 100), dd = Math.floor(w * lim(c.d) / 100), cc = Math.floor(h * lim(c.c) / 100), bb = Math.floor(h * lim(c.b) / 100);
        if (w - e - dd >= 20 && h - cc - bb >= 20 && e + dd + cc + bb > 0) b = IM.recortar(b, e, cc, w - e - dd, h - cc - bb);
      }
      const pronta = IM.cor(IM.reduzir(b, IM.PRONTA), Number(a.brilho) || 0, Number(a.contraste) || 0);
      const f = path.join(d, carta + '.jpg');
      fs.writeFileSync(f, await IM.jpeg(pronta, 0.92));
      Object.assign(info, { w: pronta.width, h: pronta.height, v: Math.round(fs.statSync(f).mtimeMs) });
      chamar('fotoPronta', baralho, carta, JSON.stringify(info), '');
    } catch (e) { chamar('fotoPronta', baralho, carta, '', msg(e)); }
  });
}
function guardarEditada(baralho, carta, base64) {
  naFila(async () => {
    try {
      const d = pastaBaralho(baralho);
      if (!d || !idValido(carta)) throw new Error('carta inválida');
      fs.mkdirSync(d, { recursive: true });
      const i = base64.indexOf(',');
      const dados = Buffer.from(i >= 0 && i < 40 ? base64.slice(i + 1) : base64, 'base64');
      const f = path.join(d, carta + '.jpg');
      fs.writeFileSync(f, dados);
      const t = IM.tamanhoJpeg(f);
      chamar('editadaGuardada', baralho, carta, JSON.stringify({ w: t.w, h: t.h, v: Math.round(fs.statSync(f).mtimeMs) }), '');
    } catch (e) { chamar('editadaGuardada', baralho, carta, '', msg(e)); }
  });
}

// exportar e importar (.zip)
function exportarBaralho(id, modo) {
  naFila(async () => {
    try {
      const d = pastaBaralho(id);
      if (!d || !fs.existsSync(path.join(d, 'baralho.json'))) throw new Error('baralho não encontrado');
      const nome = JSON.parse(fs.readFileSync(path.join(d, 'baralho.json'), 'utf8')).nome || 'baralho';
      const z = new AdmZip();
      for (const n of fs.readdirSync(d)) if (!n.endsWith('-orig.jpg') && !n.endsWith('.tmp') && !n.endsWith('.parcial')) z.addLocalFile(path.join(d, n));
      const arq = semRepetir(INI.saida, nomeDeArquivo('Baralho ' + nome, '.zip'));
      z.writeZip(arq);
      ipcRenderer.send('pc:mostrarArquivo', arq);
      chamar('baralhoExportado', true, 'Guardei ' + path.basename(arq) + ' em Downloads, na pasta Ânima, e abri a pasta. Para mandar, anexe esse arquivo na conversa.');
    } catch (e) { chamar('baralhoExportado', false, msg(e)); }
  });
}
async function importarZip() {
  const arqs = await escolher({ title: 'Baralho, perfil ou cópia do Ânima', properties: ['openFile'], filters: [{ name: 'Arquivo .zip', extensions: ['zip'] }] });
  if (!arqs.length) { chamar('baralhoImportado', '', 'cancelado'); return; }
  naFila(async () => {
    const tmp = path.join(RAIZ, 'importando-' + Date.now());
    try {
      fs.mkdirSync(tmp, { recursive: true });
      const z = new AdmZip(arqs[0]);
      let copia = false, total = 0;
      for (const e of z.getEntries()) {
        if (e.entryName === 'copia-anima.json') copia = true;
        const n = path.basename(e.entryName);
        if (e.isDirectory || !(n === 'baralho.json' || n === 'perfil.json' || /^[a-z0-9-]{1,60}\.jpg$/.test(n) || NOME_ARQ.test(n))) continue;
        const dados = e.getData();
        total += dados.length;
        if (total > 300 << 20) throw new Error('arquivo grande demais');
        fs.writeFileSync(path.join(tmp, n), dados);
      }
      if (fs.existsSync(path.join(tmp, 'perfil.json')) && !fs.existsSync(path.join(tmp, 'baralho.json'))) {
        const json = fs.readFileSync(path.join(tmp, 'perfil.json'), 'utf8');
        JSON.parse(json);
        fs.unlinkSync(path.join(tmp, 'perfil.json'));
        for (const n of fs.readdirSync(tmp)) if (!NOME_ARQ.test(n)) fs.unlinkSync(path.join(tmp, n));
        const id = 'p' + Date.now().toString(36);
        fs.renameSync(tmp, path.join(PERFIS, id));
        chamar('perfilImportado', id, json, '');
        chamar('baralhoImportado', '', 'perfil');
        return;
      }
      const j = path.join(tmp, 'baralho.json');
      if (!fs.existsSync(j)) throw new Error(copia ? 'este arquivo é uma cópia de segurança. Para usar, vá em Ajustes, Restaurar uma cópia de segurança' : 'este arquivo não é um baralho do app Ânima');
      if (!Array.isArray(JSON.parse(fs.readFileSync(j, 'utf8')).cartas)) throw new Error('o baralho veio sem a lista de cartas');
      const id = 'b' + Date.now().toString(36);
      fs.renameSync(tmp, path.join(RAIZ, id));
      chamar('baralhoImportado', id, '');
    } catch (e) { apagarTudo(tmp); chamar('baralhoImportado', '', msg(e)); }
  });
}

// ---------- baralho em PDF (pdf.js na página) ----------
let pdfDoc = null, pdfCaixas = [];
function pdfjs() {
  if (window.pdfjsLib) return Promise.resolve(window.pdfjsLib);
  return new Promise((ok, nao) => {
    window.addEventListener('pdfjs-pronto', () => ok(window.pdfjsLib), { once: true });
    const s = document.createElement('script');
    s.type = 'module';
    s.textContent = "import * as p from 'anima://app/pdfjs/pdf.min.mjs'; p.GlobalWorkerOptions.workerSrc = 'anima://app/pdfjs/pdf.worker.min.mjs'; window.pdfjsLib = p; window.dispatchEvent(new Event('pdfjs-pronto'));";
    s.onerror = () => nao(new Error('não consegui abrir o leitor de PDF'));
    document.head.appendChild(s);
    setTimeout(() => { if (!window.pdfjsLib) nao(new Error('o leitor de PDF não abriu')); }, 15000);
  });
}
async function desenharPagina(i, lado) {
  const pg = await pdfDoc.getPage(i + 1);
  const v1 = pg.getViewport({ scale: 1 });
  const v = pg.getViewport({ scale: lado / Math.max(v1.width, v1.height) });
  const c = IM.tela(v.width, v.height), x = c.getContext('2d', { willReadFrequently: true });
  x.fillStyle = '#fff'; x.fillRect(0, 0, c.width, c.height);
  await pg.render({ canvasContext: x, viewport: v }).promise;
  pg.cleanup();
  return c;
}
async function pdfBaralhoEscolher() {
  const arqs = await escolher({ title: 'Baralho em PDF', properties: ['openFile'], filters: [{ name: 'PDF', extensions: ['pdf'] }] });
  if (!arqs.length) { chamar('pdfBaralhoLido', '', 'cancelado'); return; }
  naFila(async () => {
    try {
      const lib = await pdfjs();
      if (pdfDoc) { try { pdfDoc.destroy(); } catch (e) { /* nada */ } }
      try { pdfDoc = await lib.getDocument({ data: new Uint8Array(fs.readFileSync(arqs[0])) }).promise; }
      catch (e) { throw new Error(/password/i.test(msg(e)) ? 'o PDF tem senha; abra num leitor de PDF, salve sem senha e tente de novo' : 'não consegui ler o PDF'); }
      const total = pdfDoc.numPages, paginas = [];
      pdfCaixas = [];
      for (let i = 0; i < total; i++) {
        const c = await desenharPagina(i, 500);
        const cx = IM.acharCartasNaPagina(c);
        pdfCaixas.push(cx);
        let linhas = cx.length ? 1 : 0;
        for (let k = 1; k < cx.length; k++) if (cx[k][0] < cx[k - 1][0]) linhas++;
        paginas.push({ w: c.width, h: c.height, caixas: cx, linhas });
        if ((i + 1) % 5 === 0 || i + 1 === total) chamar('pdfBaralhoProgresso', i + 1, total);
      }
      chamar('pdfBaralhoLido', JSON.stringify({ paginas }), '');
    } catch (e) { chamar('pdfBaralhoLido', '', msg(e)); }
  });
}
function pdfBaralhoImportar(baralho, pedidoJson) {
  naFila(async () => {
    const feitas = [];
    let erro = '';
    try {
      const p = JSON.parse(pedidoJson);
      const jeito = p.jeito || 'auto', linhas = Math.max(1, Math.min(10, p.linhas || 3)), colunas = Math.max(1, Math.min(10, p.colunas || 3));
      const cartas = p.cartas || [], total = cartas.length;
      let k = 0, achadas = 0;
      if (!pdfDoc) throw new Error('escolha o PDF de novo');
      for (const i of p.paginas || []) {
        if (i < 0 || i >= pdfDoc.numPages) continue;
        const cx = jeito === 'pagina' ? [[0, 0, 1, 1]] : jeito === 'grade' ? IM.grade(await desenharPagina(i, 500), linhas, colunas) : pdfCaixas[i] || [];
        achadas += cx.length;
        if (!cx.length || k >= total) continue;
        const b = await desenharPagina(i, 3000), W = b.width, H = b.height;
        for (let c = 0; c < cx.length && k < total; c++) {
          const carta = cartas[k++];
          try {
            const r = cx[c], fx = (r[2] - r[0]) * 0.03, fy = (r[3] - r[1]) * 0.03;
            const x0 = Math.max(0, Math.min(W - 2, Math.floor((r[0] - fx) * W))), y0 = Math.max(0, Math.min(H - 2, Math.floor((r[1] - fy) * H)));
            const x1 = Math.max(x0 + 1, Math.min(W, Math.ceil((r[2] + fx) * W))), y1 = Math.max(y0 + 1, Math.min(H, Math.ceil((r[3] + fy) * H)));
            let rec = IM.recortar(b, x0, y0, x1 - x0, y1 - y0);
            const justo = IM.acharCarta(rec);
            if (justo) rec = IM.recortar(rec, justo[0], justo[1], justo[2] - justo[0], justo[3] - justo[1]);
            await guardarFoto(baralho, carta, rec);
            feitas.push({ carta, arquivo: 'página ' + (i + 1) });
          } catch (e) { feitas.push({ carta, erro: msg(e) }); }
          chamar('fotosProgresso', k, total);
        }
      }
      if (achadas > total) erro = 'sobraram ' + (achadas - total) + ' cartas do PDF sem lugar no baralho';
    } catch (e) { erro = msg(e); }
    chamar('fotosImportadas', JSON.stringify(feitas), erro);
  });
}

// ---------- perfis de oraculista ----------
function apagarArquivoPerfil(perfil, nome) {
  const d = pastaPerfil(perfil);
  if (!d || !/^[a-z0-9-]{1,40}$/.test(nome)) return;
  for (const f of fs.readdirSync(d)) if (f.startsWith(nome + '.')) { try { fs.unlinkSync(path.join(d, f)); } catch (e) { /* nada */ } }
}
async function escolherArte(perfil, nome) {
  const arqs = await escolher({ title: 'Imagem', properties: ['openFile'], filters: filtroImagens });
  if (!arqs.length) { chamar('arteEscolhida', nome, '', 'cancelado'); return; }
  naFila(async () => {
    try {
      const d = pastaPerfil(perfil);
      if (!d || !/^[a-z0-9-]{1,40}$/.test(nome)) throw new Error('perfil inválido');
      const ext = path.extname(arqs[0]).toLowerCase();
      apagarArquivoPerfil(perfil, nome);
      let saida;
      if (ext === '.gif') { saida = path.join(d, nome + '.gif'); fs.copyFileSync(arqs[0], saida); }
      else {
        const c = await IM.abrir(arqs[0], 2048);
        const comFundo = ext === '.png' || ext === '.webp';
        saida = path.join(d, nome + (comFundo ? '.png' : '.jpg'));
        fs.writeFileSync(saida, comFundo ? await IM.png(c) : await IM.jpeg(c, 0.9));
      }
      chamar('arteEscolhida', nome, 'perfil/' + perfil + '/' + path.basename(saida) + '?v=' + Date.now(), '');
    } catch (e) { chamar('arteEscolhida', nome, '', msg(e)); }
  });
}
async function escolherSom(perfil) {
  const arqs = await escolher({ title: 'Som de abertura', properties: ['openFile'], filters: [{ name: 'Sons', extensions: ['mp3', 'm4a', 'ogg', 'opus', 'wav', 'flac', 'aac', 'webm'] }] });
  if (!arqs.length) { chamar('somEscolhido', '', '', 'cancelado'); return; }
  try {
    const d = pastaPerfil(perfil);
    if (!d) throw new Error('perfil inválido');
    if (fs.statSync(arqs[0]).size > 20 << 20) throw new Error('o som é grande demais (até 20 MB)');
    let ext = path.extname(arqs[0]).slice(1).toLowerCase();
    if (!/^(mp3|m4a|ogg|opus|wav|flac|aac|webm)$/.test(ext)) ext = 'mp3';
    apagarArquivoPerfil(perfil, 'som');
    fs.copyFileSync(arqs[0], path.join(d, 'som.' + ext));
    chamar('somEscolhido', 'perfil/' + perfil + '/som.' + ext + '?v=' + Date.now(), path.basename(arqs[0]), '');
  } catch (e) { chamar('somEscolhido', '', '', msg(e)); }
}
let gravador = null, gravandoPerfil = '', paraGravacao = 0;
async function gravarSom(perfil) {
  try {
    if (!pastaPerfil(perfil)) throw new Error('perfil inválido');
    const m = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: true } });
    const partes = [];
    const r = new MediaRecorder(m, { mimeType: 'audio/webm;codecs=opus', audioBitsPerSecond: 128000 });
    r.ondataavailable = (e) => { if (e.data.size) partes.push(e.data); };
    r.onstop = async () => {
      m.getTracks().forEach((t) => t.stop());
      clearTimeout(paraGravacao);
      try {
        const dados = Buffer.from(await new Blob(partes).arrayBuffer());
        if (dados.length < 2000) throw new Error('vazio');
        apagarArquivoPerfil(gravandoPerfil, 'som');
        fs.writeFileSync(path.join(pastaPerfil(gravandoPerfil), 'som.webm'), dados);
        chamar('gravacaoParou', 'perfil/' + gravandoPerfil + '/som.webm?v=' + Date.now(), '');
      } catch (e) { chamar('gravacaoParou', '', 'Não ficou nada gravado. Tente de novo, falando ou tocando por pelo menos um segundo.'); }
    };
    gravador = r; gravandoPerfil = perfil;
    r.start(250);
    paraGravacao = setTimeout(pararGravacao, 10000);
    chamar('gravacaoComecou', '');
  } catch (e) { chamar('gravacaoComecou', 'Não consegui gravar: ' + (/Permission|NotAllowed/.test(msg(e)) ? 'o Windows não deixou usar o microfone. Confira em Configurações, Privacidade, Microfone.' : msg(e))); }
}
function pararGravacao() { const r = gravador; gravador = null; if (r && r.state !== 'inactive') r.stop(); }
function copiarPerfil(de, para) {
  const a = pastaPerfil(de), b = pastaPerfil(para);
  if (!a || !b) return;
  for (const f of fs.readdirSync(a)) { try { fs.copyFileSync(path.join(a, f), path.join(b, f)); } catch (e) { /* segue */ } }
}
function exportarPerfil(id, json, nome) {
  naFila(async () => {
    try {
      const d = pastaPerfil(id);
      if (!d) throw new Error('perfil inválido');
      const z = new AdmZip();
      z.addFile('perfil.json', Buffer.from(json, 'utf8'));
      for (const f of fs.readdirSync(d)) if (NOME_ARQ.test(f)) z.addLocalFile(path.join(d, f));
      const arq = semRepetir(INI.saida, nomeDeArquivo('Perfil ' + (String(nome || '').trim() || 'do Ânima'), '.zip'));
      z.writeZip(arq);
      ipcRenderer.send('pc:mostrarArquivo', arq);
      chamar('perfilExportado', true, 'Guardei ' + path.basename(arq) + ' em Downloads, na pasta Ânima, e abri a pasta.');
    } catch (e) { chamar('perfilExportado', false, msg(e)); }
  });
}

// ---------- cópia de segurança ----------
const arquivoAjustes = path.join(INI.temp, 'ajustes-restaurados.json');
function copiaFazer(ajustes) {
  naFila(async () => {
    try {
      JSON.parse(ajustes);
      const z = new AdmZip();
      z.addFile('copia-anima.json', Buffer.from(JSON.stringify({ formato: 1, app: versaoNumero(), data: Date.now(), computador: true })));
      z.addFile('ajustes.json', Buffer.from(ajustes, 'utf8'));
      for (const [raiz, pre] of [[RAIZ, 'baralhos/'], [PERFIS, 'perfis/']]) {
        for (const d of fs.readdirSync(raiz, { withFileTypes: true })) {
          if (!d.isDirectory() || !/^[a-z0-9-]{1,60}$/.test(d.name) || d.name.startsWith('importando')) continue;
          for (const f of fs.readdirSync(path.join(raiz, d.name))) {
            if (f.endsWith('.tmp') || f.endsWith('.parcial') || f.startsWith('gravando')) continue;
            z.addLocalFile(path.join(raiz, d.name, f), pre + d.name);
          }
        }
      }
      const data = new Date().toISOString().slice(0, 10);
      const arq = semRepetir(INI.saida, 'Cópia do Ânima ' + data + '.zip');
      z.writeZip(arq);
      ipcRenderer.send('pc:mostrarArquivo', arq);
      chamar('copiaFeita', true, 'Guardei ' + path.basename(arq) + ' em Downloads, na pasta Ânima, ' + mb(fs.statSync(arq).size) + ' megabytes.');
    } catch (e) { chamar('copiaFeita', false, msg(e)); }
  });
}
async function copiaEscolher() {
  const arqs = await escolher({ title: 'Cópia de segurança do Ânima', properties: ['openFile'], filters: [{ name: 'Arquivo .zip', extensions: ['zip'] }] });
  if (!arqs.length) { chamar('copiaRestaurada', false, 'cancelado'); return; }
  naFila(async () => {
    const agora = Date.now(), tmp = path.join(DADOS, 'restaurando-' + agora);
    try {
      const z = new AdmZip(arqs[0]);
      const aceito = (n) => n === 'copia-anima.json' || n === 'ajustes.json' || /^baralhos\/[a-z0-9-]{1,60}\/(baralho\.json|[a-z0-9-]{1,60}\.jpg)$/.test(n) || /^perfis\/[a-z0-9-]{1,40}\/[a-z0-9-]{1,40}\.[a-z0-9]{2,5}$/.test(n);
      let total = 0;
      for (const e of z.getEntries()) {
        if (e.isDirectory || !aceito(e.entryName)) continue;
        const dados = e.getData();
        total += dados.length;
        if (total > 2000 * 1048576) throw new Error('o arquivo é grande demais');
        const f = path.join(tmp, e.entryName);
        fs.mkdirSync(path.dirname(f), { recursive: true });
        fs.writeFileSync(f, dados);
      }
      if (!fs.existsSync(path.join(tmp, 'copia-anima.json'))) throw new Error('este arquivo não é uma cópia de segurança do Ânima');
      JSON.parse(fs.readFileSync(path.join(tmp, 'ajustes.json'), 'utf8'));
      for (const [nova, atual] of [[path.join(tmp, 'baralhos'), RAIZ], [path.join(tmp, 'perfis'), PERFIS]]) {
        fs.mkdirSync(nova, { recursive: true });
        const velha = atual + '-antes-' + agora;
        if (fs.existsSync(atual)) fs.renameSync(atual, velha);
        try { fs.renameSync(nova, atual); } catch (e) { fs.renameSync(velha, atual); throw e; }
        apagarTudo(velha);
      }
      fs.renameSync(path.join(tmp, 'ajustes.json'), arquivoAjustes);
      apagarTudo(tmp);
      chamar('copiaRestaurada', true, '');
    } catch (e) { apagarTudo(tmp); chamar('copiaRestaurada', false, msg(e)); }
  });
}
function copiaAjustes() {
  try { const s = fs.readFileSync(arquivoAjustes, 'utf8'); fs.unlinkSync(arquivoAjustes); return s; } catch (e) { return ''; }
}

// ---------- imagem, PDF e carrossel da tiragem ----------
function gravarBase64(base64, arquivo) {
  const i = base64.indexOf(',');
  fs.mkdirSync(path.dirname(arquivo), { recursive: true });
  fs.writeFileSync(arquivo, Buffer.from(i >= 0 && i < 60 ? base64.slice(i + 1) : base64, 'base64'));
  return arquivo;
}
const pastaImagens = () => { fs.mkdirSync(INI.imagens, { recursive: true }); return INI.imagens; };
function mandarImagem(base64, texto, nome) {
  try {
    const f = gravarBase64(base64, semRepetir(pastaImagens(), nomeDeArquivo(nome)));
    const ok = ipcRenderer.sendSync('pc:copiarImagem', f);
    chamar('aviso', (ok ? 'A imagem está copiada: na conversa do WhatsApp ou do Telegram, cole com Control V. ' : '') + 'Também guardei em Imagens, na pasta Ânima, com o nome ' + path.basename(f) + '.');
  } catch (e) { chamar('aviso', 'Não consegui preparar a imagem: ' + msg(e)); }
}
function guardarImagem(base64, nome) {
  try {
    const f = gravarBase64(base64, semRepetir(pastaImagens(), nomeDeArquivo(nome)));
    chamar('imagemGuardada', true, 'Guardei em Imagens, na pasta Ânima, com o nome ' + path.basename(f) + '.');
  } catch (e) { chamar('imagemGuardada', false, msg(e)); }
}
let pdfSaida = null, pdfArquivo = '';
function pdfComecar(nome) {
  try {
    if (pdfSaida !== null) try { fs.closeSync(pdfSaida); } catch (e) { /* nada */ }
    pdfArquivo = semRepetir(INI.saida, nomeDeArquivo(nome, '.pdf'));
    pdfSaida = fs.openSync(pdfArquivo + '.parte', 'w');
    return true;
  } catch (e) { pdfSaida = null; return false; }
}
function pdfParte(base64) { try { if (pdfSaida === null) return false; fs.writeSync(pdfSaida, Buffer.from(base64, 'base64')); return true; } catch (e) { return false; } }
function pdfFim() {
  try {
    if (pdfSaida === null) throw new Error('o arquivo não foi começado');
    fs.closeSync(pdfSaida); pdfSaida = null;
    fs.renameSync(pdfArquivo + '.parte', pdfArquivo);
    ipcRenderer.send('pc:mostrarArquivo', pdfArquivo);
    chamar('pdfPronto', true, 'Guardei o PDF em Downloads, na pasta Ânima, com o nome ' + path.basename(pdfArquivo) + ', e abri a pasta: anexe esse arquivo na conversa com o consulente.');
  } catch (e) { chamar('pdfPronto', false, msg(e)); }
}
let carrossel = [], pastaCarrossel = '';
function carrosselComecar() { carrossel = []; pastaCarrossel = semRepetir(pastaImagens(), 'Carrossel ' + new Date().toLocaleString('pt-BR').replace(/[/:]/g, '-').replace(',', '')); }
function carrosselParte(base64, nome) {
  try { carrossel.push(gravarBase64(base64, path.join(pastaCarrossel, String(carrossel.length + 1).padStart(2, '0') + ' ' + nomeDeArquivo(nome)))); return true; } catch (e) { return false; }
}
function carrosselMostrar(texto) {
  if (!carrossel.length) { chamar('aviso', 'Não consegui preparar as imagens.'); return; }
  ipcRenderer.send('pc:abrirPasta', pastaCarrossel);
  if (texto) ipcRenderer.sendSync('pc:copiar', texto);
  chamar('imagemGuardada', true, 'Guardei as ' + carrossel.length + ' imagens do carrossel em Imagens, Ânima, ' + path.basename(pastaCarrossel) + ', na ordem, e abri a pasta.' + (texto ? ' O texto da legenda está copiado.' : ''));
}

// ---------- IA (Gemini) e Mercado Pago ----------
async function gemini(chave, modelo, corpo) {
  if (!chave || !String(chave).trim()) throw new Error('falta a chave do Gemini (Ajustes)');
  const r = await pedir('https://generativelanguage.googleapis.com/v1beta/models/' + String(modelo).trim() + ':generateContent', { corpo, cabecalhos: { 'x-goog-api-key': String(chave).trim() }, espera: 120000 });
  if (r.cod === 429) throw new Error('o Gemini pediu para esperar um pouco (limite do plano grátis). Tente de novo daqui a um minuto');
  if (r.cod === 400 && r.corpo.includes('API_KEY_INVALID')) throw new Error('a chave do Gemini não é válida');
  if (r.cod === 404) throw new Error('o modelo ' + modelo + ' não foi encontrado; troque o modelo nos Ajustes');
  if (r.cod >= 400) { let m = r.corpo; try { m = JSON.parse(r.corpo).error.message || m; } catch (e) { /* texto */ } throw new Error('o Gemini respondeu com erro ' + r.cod + ': ' + String(m).slice(0, 300)); }
  const j = JSON.parse(r.corpo);
  const partes = (((j.candidates || [])[0] || {}).content || {}).parts || [];
  const t = partes.filter((p) => !p.thought && p.text).map((p) => p.text).join('');
  if (!t) throw new Error('o Gemini respondeu vazio');
  const limpo = t.replace(/```json|```/g, '').trim(), a = limpo.indexOf('{'), z = limpo.lastIndexOf('}');
  if (a < 0 || z < a) throw new Error('o Gemini não respondeu no formato combinado');
  return JSON.parse(limpo.slice(a, z + 1));
}
function conferirFoto(baralho, carta, chave, modelo) {
  naFila(async () => {
    try {
      const d = pastaBaralho(baralho);
      if (!d || !idValido(carta) || !fs.existsSync(path.join(d, carta + '.jpg'))) throw new Error('esta carta não tem foto');
      const img = await IM.jpeg(IM.reduzir(await IM.abrir(path.join(d, carta + '.jpg'), 1200), 1200), 0.85);
      const pedido = 'Esta é a foto de uma carta de tarô, oráculo ou baralho cigano, recortada de uma foto maior por um app usado por uma pessoa cega. '
        + 'Confira com atenção as quatro bordas e os quatro cantos da carta. Responda só com um objeto JSON com estes campos:\n'
        + '"inteira": true se a carta inteira aparece, com as quatro bordas e os cantos visíveis; false se alguma parte da carta ficou de fora da foto.\n'
        + '"cortado": se faltar algo, diga em português qual lado ficou de fora e o que se perdeu (por exemplo: "o canto de baixo à direita e parte do nome"); senão "".\n'
        + '"problema": uma frase curta em português se a foto estiver tremida, escura, com reflexo ou torta; senão "".\n'
        + '"descricao": uma frase curta dizendo como a carta aparece na foto (inteira, centralizada, com quanto de mesa em volta).';
      const r = await gemini(chave, modelo, { contents: [{ role: 'user', parts: [{ inline_data: { mime_type: 'image/jpeg', data: img.toString('base64') } }, { text: pedido }] }], generationConfig: { responseMimeType: 'application/json' } });
      chamar('fotoConferida', JSON.stringify(r), '');
    } catch (e) { chamar('fotoConferida', '', msg(e)); }
  });
}
async function mercadoPago(pedido, metodo, caminho, corpo, token) {
  let status = 0, texto;
  try {
    if (!/^\/(checkout\/preferences|v1\/payments\/search\?[A-Za-z0-9_=&.%-]{1,300}|users\/me)$/.test(caminho || '')) throw new Error('caminho não permitido');
    if (metodo !== 'GET' && metodo !== 'POST') throw new Error('método não permitido');
    if (!token || !String(token).trim()) throw new Error('falta o token do Mercado Pago nos Ajustes');
    const cab = { Authorization: 'Bearer ' + String(token).trim(), Accept: 'application/json' };
    if (metodo === 'POST') cab['X-Idempotency-Key'] = pedido;
    const r = await pedir('https://api.mercadopago.com' + caminho, { metodo, corpo: metodo === 'POST' ? (corpo || '{}') : null, cabecalhos: cab, espera: 20000 });
    status = r.cod; texto = r.corpo;
  } catch (e) { texto = msg(e); }
  chamar('mpResposta', pedido, status, texto);
}

// ---------- atualização (downloads/anima-pc.json do repositório público) ----------
const AT = { ultima: null, arquivo: path.join(INI.temp, 'Anima-instalar.exe') };
const versaoNumero = () => { const m = /(\d+)$/.exec(INI.versao || ''); return m ? +m[1] : 0; };
async function atualizacaoVerificar() {
  try {
    const r = await pedir('https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/anima-pc.json?t=' + Date.now(), { espera: 20000 });
    if (r.cod >= 400) throw new Error('o servidor respondeu ' + r.cod);
    const j = JSON.parse(r.corpo);
    j.instalada = versaoNumero();
    AT.ultima = j;
    chamar('atualizacaoVerificada', JSON.stringify(j), '');
  } catch (e) { chamar('atualizacaoVerificada', '', msg(e)); }
}
async function atualizacaoBaixar() {
  const j = AT.ultima;
  if (!j || !j.url) { chamar('atualizacaoBaixada', false, 'não sei de onde baixar'); return; }
  try {
    let ultimo = 0;
    const r = await pedir(j.url, { arquivo: AT.arquivo + '.parte', espera: 120000, andar: (f, t) => { const p = t ? Math.floor(100 * f / t) : 0; if (p - ultimo >= 10) { ultimo = p; chamar('atualizacaoProgresso', p); } } });
    if (r.cod >= 400) throw new Error('o servidor respondeu ' + r.cod);
    const h = crypto.createHash('sha256').update(fs.readFileSync(AT.arquivo + '.parte')).digest('hex');
    if (j.sha256 && h !== j.sha256) throw new Error('o arquivo baixado não confere (pode ter vindo pela metade). Tente de novo.');
    fs.renameSync(AT.arquivo + '.parte', AT.arquivo);
    chamar('atualizacaoBaixada', true, '');
    if (INI.empacotado && INI.plataforma === 'win32') setTimeout(() => ipcRenderer.send('pc:instalar', AT.arquivo), 6000);
  } catch (e) { try { fs.unlinkSync(AT.arquivo + '.parte'); } catch (x) { /* nada */ } chamar('atualizacaoBaixada', false, msg(e)); }
}

// ---------- sincronia com o celular (web/remoto.js) ----------
const caminhoValido = (c) => /^[a-z0-9-]{1,60}\/(baralho\.json|[a-z0-9-]{1,60}\.jpg)$/.test(c || '');
function sha1(f) { return crypto.createHash('sha1').update(fs.readFileSync(f)).digest('hex'); }
function remotoManifesto() {
  const bs = {};
  for (const d of fs.readdirSync(RAIZ, { withFileTypes: true })) {
    if (!d.isDirectory() || !idValido(d.name) || d.name.startsWith('importando')) continue;
    const arqs = {};
    for (const n of fs.readdirSync(path.join(RAIZ, d.name))) {
      if (!caminhoValido(d.name + '/' + n)) continue;
      const f = path.join(RAIZ, d.name, n), st = fs.statSync(f);
      if (!st.isFile()) continue;
      arqs[n] = { m: Math.round(st.mtimeMs), s: st.size };
      if (n === 'baralho.json') arqs[n].h = sha1(f);
    }
    if (Object.keys(arqs).length) bs[d.name] = arqs;
  }
  return JSON.stringify({ baralhos: bs, apagados: apagados() });
}
function remotoInfo(c) {
  if (!caminhoValido(c)) return 'null';
  try { const st = fs.statSync(path.join(RAIZ, c)); return st.isFile() ? JSON.stringify({ m: Math.round(st.mtimeMs), s: st.size }) : 'null'; } catch (e) { return 'null'; }
}
function remotoLer(c, off, n) {
  if (!caminhoValido(c) || n < 0 || n > (1 << 20)) return null;
  let fd;
  try {
    fd = fs.openSync(path.join(RAIZ, c), 'r');
    const b = Buffer.alloc(n);
    const lidos = fs.readSync(fd, b, 0, n, off);
    return b.subarray(0, lidos).toString('base64');
  } catch (e) { return null; } finally { if (fd !== undefined) fs.closeSync(fd); }
}
function remotoEscrever(c, b64, primeiro, ultimo, m) {
  if (!caminhoValido(c)) return -1;
  try {
    const f = path.join(RAIZ, c), p = f + '.parcial';
    fs.mkdirSync(path.dirname(f), { recursive: true });
    const b = Buffer.from(b64 || '', 'base64');
    if (primeiro) fs.writeFileSync(p, b); else fs.appendFileSync(p, b);
    if (ultimo) {
      fs.renameSync(p, f);
      if (m > 0) { const t = new Date(m); fs.utimesSync(f, t, t); }
      tamanhos.delete(f);
    }
    return b.length;
  } catch (e) { return -1; }
}
function remotoApagar(c) {
  if (idValido(c)) { apagarTudo(path.join(RAIZ, c)); return true; }
  if (!caminhoValido(c)) return false;
  try { fs.unlinkSync(path.join(RAIZ, c)); return true; } catch (e) { return false; }
}
// arquivos dos perfis (versão 1.24): "ID/nome.ext"
const arquivoPerfil = (c) => { const m = /^([a-z0-9-]{1,40})\/([a-z0-9-]{1,40}\.[a-z0-9]{2,5})$/.exec(c || ''); return m && NOME_ARQ.test(m[2]) ? path.join(PERFIS, m[1], m[2]) : null; };
function perfilArquivos() {
  const r = {};
  try {
    for (const d of fs.readdirSync(PERFIS, { withFileTypes: true })) {
      if (!d.isDirectory() || !idPerfil(d.name)) continue;
      for (const n of fs.readdirSync(path.join(PERFIS, d.name))) {
        if (!NOME_ARQ.test(n)) continue;
        const st = fs.statSync(path.join(PERFIS, d.name, n));
        if (st.isFile()) r[d.name + '/' + n] = { m: Math.round(st.mtimeMs), s: st.size };
      }
    }
  } catch (e) { /* o que deu */ }
  return JSON.stringify(r);
}
function perfilInfo(c) { const f = arquivoPerfil(c); try { const st = fs.statSync(f); return st.isFile() ? JSON.stringify({ m: Math.round(st.mtimeMs), s: st.size }) : 'null'; } catch (e) { return 'null'; } }
function lerDe(f, off, n) {
  if (!f || n < 0 || n > (1 << 20)) return null;
  let fd;
  try { fd = fs.openSync(f, 'r'); const b = Buffer.alloc(n); const lidos = fs.readSync(fd, b, 0, n, off); return b.subarray(0, lidos).toString('base64'); }
  catch (e) { return null; } finally { if (fd !== undefined) fs.closeSync(fd); }
}
function escreverEm(f, b64, primeiro, ultimo, m) {
  if (!f) return -1;
  try {
    const p = f + '.parcial';
    fs.mkdirSync(path.dirname(f), { recursive: true });
    const b = Buffer.from(b64 || '', 'base64');
    if (primeiro) fs.writeFileSync(p, b); else fs.appendFileSync(p, b);
    if (ultimo) { fs.renameSync(p, f); if (m > 0) { const t = new Date(m); fs.utimesSync(f, t, t); } tamanhos.delete(f); }
    return b.length;
  } catch (e) { return -1; }
}
ipcRenderer.on('remoto:linha', (e, linha) => chamar('remotoChegou', linha));
ipcRenderer.on('remoto:caiu', (e, motivo) => chamar('remotoEstado', 'caiu', motivo));

// o sensor e a vibração são do celular ligado
const remoto = () => window.REMOTO;
const noCelular = (m) => (...a) => { const r = remoto(); if (r) r.chamar(m, a); };

// ---------- a ponte ----------
window.Android = {
  pc: true,
  versao: () => INI.versao.replace(/\.\d+$/, ''),
  versaoNumero,
  atualizacaoVerificar: () => { atualizacaoVerificar(); },
  atualizacaoBaixar: () => { atualizacaoBaixar(); },

  listarBaralhos, salvarBaralho, apagarBaralho, apagarFoto,
  fotografar: (id, carta) => { const r = remoto(); if (r && r.ligado()) r.fotografar(id, carta); else fotoDoComputador(id, carta); },
  escolherFotos: (id, cartas) => { escolherFotos(id, cartas); },
  ajustarFoto, guardarEditada,
  exportarBaralho, importarBaralho: () => { importarZip(); },
  pdfBaralhoEscolher: () => { pdfBaralhoEscolher(); }, pdfBaralhoImportar,

  temAcelerometro: () => { const r = remoto(); return !!(r && r.ligado() && r.caps().acelerometro); },
  temGiroscopio: () => { const r = remoto(); return !!(r && r.ligado() && r.caps().giroscopio); },
  sacudirLigar: noCelular('sacudirLigar'), sacudirModo: noCelular('sacudirModo'), sacudirConfig: noCelular('sacudirConfig'), sacudirDesligar: noCelular('sacudirDesligar'),
  vibracaoIntensidade: noCelular('vibracaoIntensidade'), vibrar: noCelular('vibrar'), vibrarRitmo: noCelular('vibrarRitmo'),
  vibrarEfeito: (...a) => { const r = remoto(); if (!r || !r.ligado()) return true; r.chamar('vibrarEfeito', a); return true; },
  chamadaAtiva: (sim) => ipcRenderer.send('pc:acordado', !!sim),
  leitorDeTela: () => ipcRenderer.sendSync('pc:leitor'),
  falarLeitor: (t, u) => ipcRenderer.sendSync('pc:falar', String(t), !!u),
  telaEconomica: nada,
  barras: (cor) => ipcRenderer.send('pc:fundo', cor),
  copiaFazer, copiaEscolher: () => { copiaEscolher(); }, copiaAjustes,
  mercadoPago: (...a) => { mercadoPago(...a); },
  abrirNavegador: (url) => ipcRenderer.send('pc:abrirLink', url),

  escolherArte: (p, n) => { escolherArte(p, n); }, escolherSom: (p) => { escolherSom(p); },
  gravarSom: (p) => { gravarSom(p); }, pararGravacao,
  apagarArquivoPerfil, apagarPerfil: (id) => { if (idPerfil(id)) apagarTudo(path.join(PERFIS, id)); },
  copiarPerfil, exportarPerfil, importarPerfil: () => { importarZip(); },
  recarregar: () => location.reload(),

  // fotografar sem ajuda visual (com a câmera guiada por som) é do celular
  soloAbrir: () => chamar('soloPronta', 'Para fotografar sem ajuda visual, use o Ânima no celular: o baralho passa para o computador sozinho.'),
  soloAbrirModo: () => chamar('soloPronta', 'Para fotografar sem ajuda visual, use o Ânima no celular: o baralho passa para o computador sozinho.'),
  soloFoco: nada, soloVisor: nada, soloFechar: nada, soloContinuar: nada, soloTirar: nada, soloLanterna: () => false, soloEndireitar: nada,
  guardarSolo: (b, c) => chamar('fotoPronta', b, c, '', 'use o Ânima no celular para fotografar sem ajuda visual'),
  lerCarta: () => chamar('cartaLida', '', 'use o Ânima no celular para fotografar sem ajuda visual'),
  conferirFoto,

  colar: () => ipcRenderer.sendSync('pc:colar'),
  copiarTexto: (t) => ipcRenderer.sendSync('pc:copiar', t),
  mandarTexto: (t) => { ipcRenderer.sendSync('pc:copiar', t); chamar('falar', 'Copiei o link. Na conversa com o consulente, cole com Control V.', true); },
  mandarImagem, guardarImagem,
  pdfComecar, pdfParte, pdfFim: () => pdfFim(),
  carrosselComecar, carrosselParte, carrosselMandar: (t) => carrosselMostrar(t), carrosselGuardar: () => carrosselMostrar(''),

  // celular como baralho: Wi-Fi pelo processo principal; a internet a página faz sozinha
  remotoBuscar: () => chamar('remotoAchou', '[]'), remotoConectar: nada,
  remotoCodigo: (h) => ipcRenderer.send('remoto:codigo', h),
  remotoMandar: (linha) => ipcRenderer.send('remoto:mandar', linha),
  remotoDesligar: () => ipcRenderer.send('remoto:desligar'),
  remotoManifesto, remotoInfo, remotoLer, remotoEscrever, remotoApagar,
  perfilArquivos, perfilInfo, perfilLer: (c, off, n) => lerDe(arquivoPerfil(c), off, n), perfilEscrever: (c, b, p, u, m) => escreverEm(arquivoPerfil(c), b, p, u, m),
  remotoApagados: (json) => { try { gravarApagados(JSON.parse(json)); } catch (e) { /* nada */ } },
  telaAcesa: nada
};
window.__pcIni = INI;

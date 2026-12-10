// Orfeu para Windows: a mesma página do Android (web/) com a ponte window.Orfeu feita aqui.
// Os motores rodam numa thread à parte (motor.js); o som toca na própria janela (preload.js).
'use strict';
const { app, BrowserWindow, ipcMain, dialog, session, net, shell } = require('electron');
const fs = require('fs');
const path = require('path');
const { Worker } = require('worker_threads');
const catalogo = require('./catalogo');

const DADOS = app.getPath('userData');
const pasta = (...p) => { const d = path.join(DADOS, ...p); fs.mkdirSync(d, { recursive: true }); return d; };
const RECURSOS = app.isPackaged ? process.resourcesPath : __dirname;
const DLL_PHONON = path.join(RECURSOS, 'ptts_ffi.dll');
const FONEMAS = path.join(RECURSOS, 'fonemas');
const WEB = fs.existsSync(path.join(__dirname, 'web')) ? path.join(__dirname, 'web') : path.join(__dirname, '..', 'web');
const FIOS = Math.max(1, Math.min(6, Math.floor(require('os').cpus().length / 2)));
process.env.RAYON_NUM_THREADS = String(FIOS); // o Phonon lê isso ao carregar

let janela = null;

// ---------------------------------------------------------------- preferências e vozes
const arqPrefs = () => path.join(DADOS, 'prefs.json');
function prefs() { try { return JSON.parse(fs.readFileSync(arqPrefs(), 'utf8')); } catch (e) { return {}; } }
function prefsPor(mudar) { const p = prefs(); Object.assign(p, mudar); escrever(arqPrefs(), JSON.stringify(p, null, 1)); }
function escrever(f, dado) { const t = f + '.tmp'; fs.writeFileSync(t, dado); fs.renameSync(t, f); }

const arqVozes = () => path.join(DADOS, 'vozes.json');
function vozesLista() { try { return JSON.parse(fs.readFileSync(arqVozes(), 'utf8')); } catch (e) { return []; } }
function vozesSalvar(l) { escrever(arqVozes(), JSON.stringify(l, null, 1)); }
const vozAchar = (id) => vozesLista().find((v) => v.id === id) || null;
const novoId = () => 'v' + Date.now().toString(36);
function vozPor(v) { const l = vozesLista(), i = l.findIndex((x) => x.id === v.id); if (i >= 0) l[i] = v; else l.push(v); vozesSalvar(l); }
function vozApagar(id) {
  const l = vozesLista(), v = l.find((x) => x.id === id);
  if (v && v.amostra) try { fs.unlinkSync(v.amostra); } catch (e) { /* nada */ }
  vozesSalvar(l.filter((x) => x.id !== id));
}

// Orfeu completo: os motores vêm abertos dentro do programa (resources/modelos), prontos sem baixar
const EMBUTIDOS = path.join(RECURSOS, 'modelos');
const embutido = (m) => fs.existsSync(path.join(EMBUTIDOS, m.id, '.pronto'));
function modeloPasta(m) {
  const meu = path.join(DADOS, 'modelos', m.id);
  if (!fs.existsSync(path.join(meu, '.pronto')) && embutido(m)) return path.join(EMBUTIDOS, m.id);
  return meu;
}
const fixo = (m) => modeloPasta(m) === path.join(EMBUTIDOS, m.id);
const baixado = (m) => fs.existsSync(path.join(modeloPasta(m), '.pronto'));

function padrao() {
  const p = prefs().padrao || '';
  if (p && vozAchar(p)) return p;
  const l = vozesLista();
  const pt = l.find((v) => { const m = catalogo.achar(v.modelo); return m && m.lingua.startsWith('pt') && baixado(m); });
  return pt ? pt.id : (l[0] ? l[0].id : '');
}

function criarProntas(m) {
  const l = vozesLista();
  for (const vz of m.vozes) {
    if (l.some((x) => x.modelo === m.id && x.falante === vz.falante && !x.amostra)) continue;
    l.push({ id: 'p-' + m.id + '-' + vz.falante, nome: vz.nome, modelo: m.id, falante: vz.falante, ajustes: {} });
  }
  vozesSalvar(l);
}

function tamanho(d) {
  let t = 0;
  try { for (const e of fs.readdirSync(d, { withFileTypes: true })) t += e.isDirectory() ? tamanho(path.join(d, e.name)) : fs.statSync(path.join(d, e.name)).size; } catch (e) { /* nada */ }
  return t;
}

// ---------------------------------------------------------------- dicionário
function dicionarioAplicar(t) {
  for (const e of prefs().dicionario || []) {
    if (!e || !e.de) continue;
    const esc = e.de.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const palavra = /^[\p{L}\p{N}]/u.test(e.de) && /[\p{L}\p{N}]$/u.test(e.de);
    const re = new RegExp((palavra ? '(?<![\\p{L}\\p{N}])' : '') + esc + (palavra ? '(?![\\p{L}\\p{N}])' : ''), 'giu');
    t = t.replace(re, () => ' ' + e.para + ' ');
  }
  return t;
}

// ---------------------------------------------------------------- áudio
function gravarWav(f, x, taxa) {
  const b = Buffer.alloc(44 + x.length * 2);
  b.write('RIFF', 0); b.writeUInt32LE(36 + x.length * 2, 4); b.write('WAVE', 8); b.write('fmt ', 12);
  b.writeUInt32LE(16, 16); b.writeUInt16LE(1, 20); b.writeUInt16LE(1, 22); b.writeUInt32LE(taxa, 24);
  b.writeUInt32LE(taxa * 2, 28); b.writeUInt16LE(2, 32); b.writeUInt16LE(16, 34); b.write('data', 36); b.writeUInt32LE(x.length * 2, 40);
  for (let i = 0; i < x.length; i++) b.writeInt16LE(Math.max(-32768, Math.min(32767, Math.round(x[i] * 32767))), 44 + i * 2);
  fs.mkdirSync(path.dirname(f), { recursive: true });
  fs.writeFileSync(f, b);
}
function lerWav(f) {
  const b = fs.readFileSync(f);
  let o = 12, taxa = 24000, bits = 16, canais = 1, fmt = 1, dados = null;
  while (o + 8 <= b.length) {
    const id = b.toString('ascii', o, o + 4), n = b.readUInt32LE(o + 4);
    if (id === 'fmt ') { fmt = b.readUInt16LE(o + 8); canais = b.readUInt16LE(o + 10); taxa = b.readUInt32LE(o + 12); bits = b.readUInt16LE(o + 22); }
    else if (id === 'data') { dados = b.subarray(o + 8, Math.min(b.length, o + 8 + n)); break; }
    o += 8 + n + (n & 1);
  }
  const passo = (bits / 8) * canais, n = Math.floor(dados.length / passo), x = new Float32Array(n);
  for (let i = 0; i < n; i++) x[i] = fmt === 3 ? dados.readFloatLE(i * passo) : dados.readInt16LE(i * passo) / 32768;
  return { amostras: x, taxa };
}
/** Tira o silêncio das pontas, centraliza, normaliza e corta em max segundos (o Audio.preparar do Android). */
function preparar(x, taxa, max) {
  let media = 0;
  for (const v of x) media += v;
  media /= Math.max(1, x.length);
  let pico = 0;
  for (const v of x) pico = Math.max(pico, Math.abs(v - media));
  if (pico < 1e-4) return new Float32Array(0);
  const lim = pico * 0.06;
  let a = 0, b = x.length - 1;
  while (a < b && Math.abs(x[a] - media) < lim) a++;
  while (b > a && Math.abs(x[b] - media) < lim) b--;
  a = Math.max(0, a - Math.floor(taxa / 10));
  b = Math.min(x.length - 1, b + Math.floor(taxa / 5));
  const n = Math.min(b - a + 1, Math.floor(max * taxa)), y = new Float32Array(Math.max(0, n)), g = 0.9 / pico;
  for (let i = 0; i < y.length; i++) y[i] = (x[a + i] - media) * g;
  return y;
}
function novaAmostra(x, taxa) {
  const y = preparar(x, taxa, 30);
  if (y.length < taxa * 3) throw new Error('a amostra ficou com menos de 3 segundos de fala');
  const f = path.join(pasta('amostras'), 'a' + Date.now() + '.wav');
  gravarWav(f, y, taxa);
  return { amostra: f, segundos: y.length / taxa };
}

// ---------------------------------------------------------------- motor (thread à parte)
const pararBuf = new SharedArrayBuffer(4), pararFlag = new Int32Array(pararBuf);
let motor = null, pedidosMotor = {}, filaMotor = Promise.resolve(), seqMotor = 0;
function abrirMotor() {
  if (motor) return motor;
  motor = new Worker(path.join(__dirname.replace('app.asar', 'app.asar.unpacked'), 'motor.js'), { workerData: { parar: pararBuf, fios: FIOS, fonemas: FONEMAS, phonon: DLL_PHONON, vozesPhonon: pasta('phonon-vozes') } });
  motor.on('message', (m) => {
    const p = pedidosMotor[m.id];
    if (!p) return;
    if (m.tipo === 'pedaco') p.pedaco(m.pcm, m.taxa);
    else { delete pedidosMotor[m.id]; m.tipo === 'erro' ? p.erro(new Error(m.erro)) : p.ok(m.taxa); }
  });
  motor.on('error', (e) => { for (const k in pedidosMotor) pedidosMotor[k].erro(e); pedidosMotor = {}; motor = null; });
  motor.on('exit', () => { for (const k in pedidosMotor) pedidosMotor[k].erro(new Error('o motor parou')); pedidosMotor = {}; motor = null; });
  return motor;
}
function aoMotor(q, pedaco) {
  const vez = filaMotor.then(() => new Promise((ok, erro) => {
    const id = 'm' + (++seqMotor);
    pedidosMotor[id] = { ok, erro, pedaco: pedaco || (() => {}) };
    abrirMotor().postMessage(Object.assign({ id }, q));
  }));
  filaMotor = vez.catch(() => {});
  return vez;
}
const soltarMotor = () => aoMotor({ tipo: 'soltar' });

function vozDo(x) {
  if (x.voz) return x.voz;
  const v = vozAchar(x.id);
  if (!v) throw new Error('voz não encontrada');
  return v;
}
function falar(voz, texto, pedaco) {
  const m = catalogo.achar(voz.modelo);
  if (!m) throw new Error('motor desconhecido');
  if (!baixado(m)) throw new Error('o motor ' + m.nome + ' ainda não foi baixado');
  if (m.motor === 'phonon' && !fs.existsSync(DLL_PHONON)) throw new Error('o Phonon não veio nesta versão do Orfeu');
  Atomics.store(pararFlag, 0, 0);
  return aoMotor({ tipo: 'falar', voz, modelo: m, pasta: modeloPasta(m), texto: dicionarioAplicar(texto) }, pedaco);
}

// ---------------------------------------------------------------- baixar motores
const baixando = new Map(); // id -> pct (cada motor baixa ao mesmo tempo que os outros)
function evento(tipo, dado) { if (janela && !janela.isDestroyed()) janela.webContents.send('evento', tipo, dado); }
function avisoBaixar(id, pct, estado) { if (baixando.has(id)) baixando.set(id, pct); evento('baixar', { id, pct, estado }); }

const { baixarArquivo, extrairBz2 } = require('./baixar');

async function baixarModelo(m) {
  const d = modeloPasta(m);
  const tmp = path.join(pasta('baixando'), m.id);
  fs.rmSync(tmp, { recursive: true, force: true });
  fs.mkdirSync(tmp, { recursive: true });
  if (m.pacote) {
    const arq = path.join(tmp, 'pacote.tar.bz2');
    await baixarArquivo(m.pacote, arq, null, (p) => avisoBaixar(m.id, p, 'baixando'));
    avisoBaixar(m.id, 100, 'abrindo o pacote');
    try { await extrairBz2(arq, path.join(tmp, 'x')); }
    catch (e) { fs.rmSync(tmp, { recursive: true, force: true }); throw new Error('o pacote baixado veio estragado (' + e.message + '). Tente baixar de novo.'); }
    fs.unlinkSync(arq);
    const dentro = path.join(tmp, 'x', m.pasta);
    if (!fs.existsSync(dentro)) throw new Error('o pacote veio diferente do esperado');
    fs.rmSync(d, { recursive: true, force: true });
    fs.mkdirSync(path.dirname(d), { recursive: true });
    fs.renameSync(dentro, d);
    if (m.extra) await baixarArquivo(m.extra, path.join(d, path.basename(m.extra)), null, (p) => avisoBaixar(m.id, p, 'baixando o vocoder'));
  } else {
    const token = prefs().hf_token || '';
    if (m.precisaToken && !token) throw new Error('falta o código do Hugging Face (Mais, Chaves)');
    const cab = token ? { Authorization: 'Bearer ' + token } : {};
    fs.mkdirSync(d, { recursive: true });
    for (let i = 0; i < m.arquivosHf.length; i++) {
      const f = m.arquivosHf[i];
      await baixarArquivo('https://huggingface.co/' + m.repoHf + '/resolve/main/' + f, path.join(d, f), cab,
        (p) => avisoBaixar(m.id, Math.floor((i * 100 + Math.max(0, p)) / m.arquivosHf.length), 'baixando'));
    }
  }
  fs.writeFileSync(path.join(d, '.pronto'), new Date().toISOString());
  fs.rmSync(tmp, { recursive: true, force: true });
  criarProntas(m);
}

async function baixarUm(m) {
  if (baixando.has(m.id)) return;
  baixando.set(m.id, 0);
  try { avisoBaixar(m.id, 0, 'baixando'); await baixarModelo(m); baixando.delete(m.id); avisoBaixar(m.id, 100, 'pronto'); }
  catch (e) { baixando.delete(m.id); avisoBaixar(m.id, -1, 'erro: ' + e.message); }
}

// ---------------------------------------------------------------- Gradium (clonagem do Phonon)
const GRADIUM = 'https://api.gradium.ai/api';
async function gradium(caminho, op) {
  const k = prefs().gradium || '';
  if (!k) throw new Error('falta a chave da Gradium (Mais, Chaves)');
  const r = await net.fetch(GRADIUM + caminho, Object.assign({}, op, { headers: Object.assign({ 'x-api-key': k }, (op && op.headers) || {}) }));
  if (r.status === 401 || r.status === 403) throw new Error('a Gradium recusou a chave: confira em Chaves');
  if (!r.ok) { let t = await r.text(); try { t = JSON.parse(t).detail || t; } catch (e) { /* texto */ } throw new Error('Gradium ' + r.status + ': ' + t); }
  return r;
}
async function gradiumBaixarVoz(uid) {
  const r = await gradium('/voices/embeddings/' + uid + '/default/blob?as_safetensors=1');
  const nome = 'g_' + String(uid).replace(/[^A-Za-z0-9_-]/g, '');
  fs.writeFileSync(path.join(pasta('phonon-vozes'), nome + '.safetensors'), Buffer.from(await r.arrayBuffer()));
  await soltarMotor();
  return nome;
}
async function gradiumClonar(wav, nome, lingua) {
  const f = new FormData();
  f.append('name', nome); f.append('language', lingua); f.append('start_s', '0');
  f.append('audio_file', new Blob([fs.readFileSync(wav)], { type: 'audio/wav' }), 'amostra.wav');
  const j = await (await gradium('/voices/', { method: 'POST', body: f })).json();
  if (!j.uid) throw new Error('a Gradium não clonou: ' + (j.error || 'sem motivo'));
  for (let i = 0; i < 60; i++) {
    const e = await (await gradium('/voices/embeddings/' + j.uid + '/default')).json();
    if (e.found) return gradiumBaixarVoz(j.uid);
    await new Promise((ok) => setTimeout(ok, 2000));
  }
  throw new Error('a voz ainda não ficou pronta; tente baixar depois pela lista da sua conta');
}

// ---------------------------------------------------------------- card de voz do Phonon (.safetensors do Gradium Studio)
function pareceVozPhonon(b) {
  if (!b || b.length < 16) return false;
  const n = Number(b.readBigUInt64LE(0));
  return n > 1 && n < 10000000 && 8 + n <= b.length && b[8] === 0x7b;
}
async function importarVozPhonon(b, nomeArquivo) {
  if (b.length > (50 << 20) || !pareceVozPhonon(b)) throw new Error('este arquivo não é uma voz do Phonon (precisa terminar em .safetensors)');
  const base = String(nomeArquivo || '').replace(/\.safetensors$/i, '').trim() || 'Voz do Phonon';
  const arq = 'c_' + base.replace(/[^A-Za-z0-9_-]/g, '_') + '_' + (Date.now() % 1000000).toString(36);
  fs.writeFileSync(path.join(pasta('phonon-vozes'), arq + '.safetensors'), b);
  await soltarMotor();
  const modelo = ['phonon40pt', 'phonon40multi', 'phonon31'].find((id) => baixado(catalogo.achar(id))) || 'phonon40pt';
  const v = { id: novoId(), nome: base, modelo, falante: arq, ajustes: {}, card: true };
  vozPor(v);
  return v;
}

// ---------------------------------------------------------------- desenhar (misturar vozes)
async function misturar(m, sids, pesos) {
  if (!baixado(m)) throw new Error('baixe o motor antes');
  const soma = pesos.reduce((a, b) => a + b, 0);
  if (soma <= 0) throw new Error('escolha quanto de cada voz');
  await soltarMotor();
  const d = modeloPasta(m);
  if (m.motor === 'kokoro') {
    // o Kokoro confere o número de vozes: a mistura ocupa uma vaga das vozes chinesas (45 a 53)
    const f = path.join(d, 'voices.bin'), tam = 510 * 256, b = fs.readFileSync(f), n = Math.floor(b.length / 4 / tam);
    const usados = new Set(vozesLista().filter((v) => v.modelo === 'kokoro').map((v) => parseInt(v.falante, 10)));
    let vaga = -1;
    for (let s = 45; s <= 53 && s < n; s++) if (!usados.has(s)) { vaga = s; break; }
    if (vaga < 0) throw new Error('já há 9 misturas do Kokoro; apague uma para fazer outra');
    const nova = new Float32Array(tam);
    sids.forEach((s, k) => {
      if (s < 0 || s >= n) throw new Error('voz inexistente');
      for (let i = 0; i < tam; i++) nova[i] += b.readFloatLE((s * tam + i) * 4) * pesos[k] / soma;
    });
    for (let i = 0; i < tam; i++) b.writeFloatLE(nova[i], (vaga * tam + i) * 4);
    escrever(f, b);
    return vaga;
  }
  if (m.motor === 'supertonic') {
    const f = path.join(d, 'voice.bin'), b = fs.readFileSync(f);
    const h = [0, 1, 2, 3, 4, 5].map((i) => Number(b.readBigInt64LE(i * 8)));
    const n = h[0], a = h[1] * h[2], dd = h[4] * h[5], iniTtl = 48, iniDp = 48 + n * a * 4;
    const ttl = new Float32Array(a), dp = new Float32Array(dd);
    sids.forEach((s, k) => {
      if (s < 0 || s >= n) throw new Error('voz inexistente');
      const w = pesos[k] / soma;
      for (let i = 0; i < a; i++) ttl[i] += b.readFloatLE(iniTtl + (s * a + i) * 4) * w;
      for (let i = 0; i < dd; i++) dp[i] += b.readFloatLE(iniDp + (s * dd + i) * 4) * w;
    });
    const o = Buffer.alloc(b.length + (a + dd) * 4);
    [n + 1, h[1], h[2], n + 1, h[4], h[5]].forEach((v, i) => o.writeBigInt64LE(BigInt(v), i * 8));
    let p = 48;
    b.copy(o, p, iniTtl, iniTtl + n * a * 4); p += n * a * 4;
    for (const v of ttl) { o.writeFloatLE(v, p); p += 4; }
    b.copy(o, p, iniDp, iniDp + n * dd * 4); p += n * dd * 4;
    for (const v of dp) { o.writeFloatLE(v, p); p += 4; }
    escrever(f, o);
    return n;
  }
  throw new Error('só dá para misturar vozes do Supertonic e do Kokoro');
}

// ---------------------------------------------------------------- estúdio de treino
function frasesTreino() {
  let l = [];
  try { l = fs.readFileSync(path.join(WEB, 'frases.txt'), 'utf8').split(/\r?\n/).map((s) => s.trim()).filter((s) => s && !s.startsWith('#')); } catch (e) { /* nada */ }
  return l.concat(prefs().frases_minhas || []);
}
const pastaTreino = (voz) => pasta('treino', voz.replace(/[^A-Za-z0-9_-]/g, '_'), 'wavs');
const wavTreino = (voz, i) => path.join(pastaTreino(voz), String(i + 1).padStart(4, '0') + '.wav');
function conferir(x, taxa) {
  if (x.length < taxa) return 'muito curta';
  let estouro = 0;
  for (const v of x) if (Math.abs(v) > 0.985) estouro++;
  if (estouro > taxa / 200) return 'som estourado: fale um pouco mais longe do microfone';
  const jan = Math.floor(taxa / 50), n = Math.floor(x.length / jan);
  if (n < 10) return 'muito curta';
  const e = new Float32Array(n);
  for (let k = 0; k < n; k++) { let s = 0; for (let i = 0; i < jan; i++) { const v = x[k * jan + i]; s += v * v; } e[k] = Math.sqrt(s / jan); }
  const o = Float32Array.from(e).sort();
  const quieto = o[Math.floor(n / 10)], forte = o[n - 1 - Math.floor(n / 5)];
  if (forte < 0.02) return 'volume muito baixo: fale mais perto';
  if (quieto > 0 && forte / quieto < 8) return 'barulho de fundo alto: procure um lugar mais quieto';
  return '';
}
const GUIA_TREINO = (() => { try { return fs.readFileSync(path.join(WEB, 'como-treinar.txt'), 'utf8'); } catch (e) { return ''; } })();

// ---------------------------------------------------------------- ponte com a página
function volta(id, ok, dado) { if (janela && !janela.isDestroyed()) janela.webContents.send('volta', id, ok, dado === undefined ? null : dado); }
async function salvarComo(nome, filtros, dado) {
  const r = await dialog.showSaveDialog(janela, { defaultPath: path.join(app.getPath('documents'), nome), filters: filtros });
  if (r.canceled || !r.filePath) throw new Error('cancelado');
  fs.writeFileSync(r.filePath, dado);
  return r.filePath;
}
function somTocar(pcm, taxa) { if (janela && !janela.isDestroyed()) janela.webContents.send('som', pcm, taxa); }

// ---------------------------------------------------------------- atualização automática
// O fluxo orfeu-pc.yml escreve downloads/orfeu-pc.json (versionCode = número da compilação, o fim da versão 0.3.7).
// Sempre vem o instalador pequeno: quem tem o Orfeu completo não perde os motores, porque antes de instalar
// eles saem de resources/modelos (o instalador apaga a pasta do programa) para a pasta de dados da pessoa.
const ATUALIZACAO_JSON = 'https://raw.githubusercontent.com/bibifofinhabb2012-a11y/jogos/main/downloads/orfeu-pc.json';
let atualizacaoUltima = null, atualizacaoBaixando = false;
const versaoNumero = () => { const m = /(\d+)$/.exec(app.getVersion()); return m ? +m[1] : 0; };
const instaladorNovo = () => path.join(app.getPath('temp'), 'Orfeu-atualizar.exe');
async function atualizacaoVerificar() {
  try {
    const r = await net.fetch(ATUALIZACAO_JSON + '?t=' + Date.now(), { cache: 'no-store' });
    if (!r.ok) throw new Error('o site respondeu ' + r.status);
    const j = await r.json();
    j.instalada = app.isPackaged ? versaoNumero() : 1e9; // rodando do código: nunca atualiza
    j.redeLivre = true; j.semPerguntar = true; j.podeInstalar = true;
    atualizacaoUltima = j;
    evento('atualizacao', { tipo: 'verificada', j, erro: '' });
  } catch (e) { evento('atualizacao', { tipo: 'verificada', j: null, erro: e.message }); }
}
async function atualizacaoBaixar() {
  if (atualizacaoBaixando) return;
  atualizacaoBaixando = true;
  try {
    const j = atualizacaoUltima;
    if (!j || !j.url) throw new Error('não sei de onde baixar');
    const f = instaladorNovo();
    fs.rmSync(f, { force: true });
    let ultimo = -1;
    await baixarArquivo(j.url, f, null, (p) => { if (Math.floor(p / 10) !== Math.floor(ultimo / 10)) { ultimo = p; evento('atualizacao', { tipo: 'progresso', pct: p }); } });
    const h = require('crypto').createHash('sha256').update(fs.readFileSync(f)).digest('hex');
    if (j.sha256 && h !== j.sha256) { fs.rmSync(f, { force: true }); throw new Error('o arquivo baixado veio diferente do esperado. Tento de novo depois.'); }
    evento('atualizacao', { tipo: 'baixada', ok: true, erro: '' });
  } catch (e) { evento('atualizacao', { tipo: 'baixada', ok: false, erro: e.message }); }
  atualizacaoBaixando = false;
}
async function atualizacaoInstalar() {
  const f = instaladorNovo();
  if (!fs.existsSync(f)) throw new Error('o instalador baixado sumiu; procure a atualização de novo');
  await soltarMotor();
  // motores que vieram dentro do programa: passam para a pasta de dados, para o instalador novo não apagar
  if (fs.existsSync(EMBUTIDOS)) for (const id of fs.readdirSync(EMBUTIDOS)) {
    const de = path.join(EMBUTIDOS, id), para = path.join(DADOS, 'modelos', id);
    if (!fs.existsSync(path.join(de, '.pronto')) || fs.existsSync(path.join(para, '.pronto'))) continue;
    fs.rmSync(para, { recursive: true, force: true });
    fs.mkdirSync(path.dirname(para), { recursive: true });
    try { fs.renameSync(de, para); } catch (e) { fs.cpSync(de, para, { recursive: true }); }
  }
  const j = atualizacaoUltima || {};
  prefsPor({ instalando: { codigo: j.versionCode || 0, versao: j.versionName || '', novidades: j.novidades || '' } });
  // instalador do electron-builder: /S sem perguntas, --force-run abre o Orfeu de novo no fim
  require('child_process').spawn(f, ['/S', '--force-run'], { detached: true, stdio: 'ignore' }).unref();
  setTimeout(() => app.quit(), 500);
}
function atualizacaoAcabou() {
  const p = prefs(), i = p.instalando;
  if (!i || versaoNumero() < i.codigo) return '';
  prefsPor({ instalando: null });
  try { fs.rmSync(instaladorNovo(), { force: true }); } catch (e) { /* nada */ }
  return JSON.stringify({ versao: i.versao, novidades: i.novidades });
}

const ACOES = {
  atualizacaoVerificar: () => { atualizacaoVerificar(); },
  atualizacaoBaixar: () => { atualizacaoBaixar(); },
  atualizacaoInstalar: () => atualizacaoInstalar(),
  atualizacaoAcabou: () => atualizacaoAcabou(),
  estado: () => {
    const p = prefs();
    return { versao: app.getVersion(), phonon: fs.existsSync(DLL_PHONON), fonemas: fs.existsSync(FONEMAS), padrao: padrao(), padraoEn: p.padrao_en || '', hf: !!p.hf_token, gradium: !!p.gradium, motorDoSistema: false };
  },
  catalogo: () => catalogo.TODOS.map((m) => {
    const b = baixado(m);
    return {
      id: m.id, nome: m.nome, motor: m.motor, descricao: m.descricao, mb: m.mb, baixado: b, naFila: baixando.has(m.id),
      pct: baixando.has(m.id) ? baixando.get(m.id) : -1, ocupa: b ? Math.round(tamanho(modeloPasta(m)) / 1048576) : 0, clona: m.clona, precisaToken: m.precisaToken,
      embutido: embutido(m), fixo: b && fixo(m), precisaTexto: m.precisaTexto, lingua: m.lingua, mistura: m.motor === 'kokoro' || m.motor === 'supertonic',
      disponivel: m.motor === 'phonon' ? fs.existsSync(DLL_PHONON) : (!m.fonemas || fs.existsSync(FONEMAS)), vozes: m.vozes,
    };
  }),
  baixar: (x) => { const m = catalogo.achar(x.id); if (!m) throw new Error('motor desconhecido'); baixarUm(m); },
  apagarModelo: async (x) => {
    const m = catalogo.achar(x.id);
    if (fixo(m)) throw new Error('este motor vem junto com o Orfeu e não pode ser apagado');
    await soltarMotor(); fs.rmSync(modeloPasta(m), { recursive: true, force: true });
  },
  vozes: () => {
    const p = padrao(), en = prefs().padrao_en || '';
    return vozesLista().map((v) => { const m = catalogo.achar(v.modelo); return Object.assign({}, v, { motorNome: m ? m.nome : '?', pronta: !!m && baixado(m), padrao: v.id === p, padraoEn: v.id === en, lingua: m ? m.lingua : '' }); });
  },
  vozSalvar: (x) => { const v = x.voz; if (!v.id) v.id = novoId(); vozPor(v); return v; },
  vozApagar: (x) => vozApagar(x.id),
  vozPadrao: (x) => prefsPor(x.ingles ? { padrao_en: x.id } : { padrao: x.id }),
  ouvir: async (x) => { await falar(vozDo(x), x.texto || 'Olá! Esta é a minha voz.', somTocar); },
  parar: () => { Atomics.store(pararFlag, 0, 1); if (janela) janela.webContents.send('pararSom'); },
  salvarAudio: async (x) => {
    const pedacos = [];
    let taxa = 24000;
    await falar(vozDo(x), x.texto, (p, t) => { taxa = t; pedacos.push(p); });
    const n = pedacos.reduce((a, p) => a + p.length, 0), y = new Float32Array(n);
    let o = 0;
    for (const p of pedacos) { y.set(p, o); o += p.length; }
    const tmp = path.join(pasta('saida'), 'ultimo.wav');
    gravarWav(tmp, y, taxa);
    const nome = (String(x.arquivo || 'orfeu').replace(/[^\p{L}\p{N} _-]/gu, '').trim() || 'orfeu') + '.wav';
    const f = await salvarComo(nome, [{ name: 'Áudio WAV', extensions: ['wav'] }], fs.readFileSync(tmp));
    return { arquivo: path.basename(f), segundos: n / taxa };
  },
  ouvirAmostra: (x) => { const s = lerWav(x.amostra); somTocar(s.amostras, s.taxa); },
  clonar: async (x) => {
    const nome = x.nome || 'Minha voz';
    const v = { id: novoId(), nome, ajustes: {} };
    if (x.metodo === 'gradium') {
      v.falante = await gradiumClonar(x.amostra, nome, x.lingua || 'pt');
      v.modelo = x.modelo || 'phonon40pt';
    } else {
      const g = path.join(pasta('clones'), v.id + '.wav');
      fs.copyFileSync(x.amostra, g);
      Object.assign(v, { modelo: x.metodo, falante: '0', amostra: g });
      if (x.metodo === 'zipvoice') v.textoAmostra = x.textoAmostra || '';
    }
    vozPor(v);
    return v;
  },
  gradiumLista: async () => {
    const l = await (await gradium('/voices/?limit=0')).json();
    return (Array.isArray(l) ? l : []).map((v) => ({ uid: v.uid, nome: v.name, lingua: v.language || '', descricao: v.description || '' }));
  },
  gradiumBaixar: async (x) => {
    const falante = await gradiumBaixarVoz(x.uid);
    const v = { id: novoId(), nome: x.nome || 'Voz da Gradium', modelo: x.modelo || 'phonon40pt', falante, ajustes: {} };
    vozPor(v);
    return v;
  },
  misturar: async (x) => {
    const m = catalogo.achar(x.modelo);
    const nova = await misturar(m, x.falantes.map((s) => parseInt(s, 10)), x.pesos.map(Number));
    const v = { id: novoId(), nome: x.nome || 'Voz misturada', modelo: m.id, falante: String(nova), ajustes: {}, mistura: true };
    vozPor(v);
    return v;
  },
  chaves: (x) => { const m = {}; if ('hf' in x) m.hf_token = String(x.hf).trim(); if ('gradium' in x) m.gradium = String(x.gradium).trim(); prefsPor(m); },
  dicionario: () => prefs().dicionario || [],
  dicionarioSalvar: (x) => prefsPor({ dicionario: x.lista || [] }),
  treinoEstado: (x) => {
    const voz = x.voz || 'minha-voz', f = frasesTreino();
    let seg = 0, feitas = 0;
    const frases = f.map((texto, i) => {
      const w = wavTreino(voz, i), tem = fs.existsSync(w);
      if (tem) { feitas++; seg += (fs.statSync(w).size - 44) / 2 / 24000; }
      return { texto, gravada: tem };
    });
    return { frases, feitas, minutos: Math.round(seg / 6) / 10 };
  },
  treinoOuvir: (x) => { const s = lerWav(wavTreino(x.voz || 'minha-voz', x.i)); somTocar(s.amostras, s.taxa); },
  treinoFraseNova: (x) => prefsPor({ frases_minhas: (prefs().frases_minhas || []).concat([String(x.texto)]) }),
  treinoExportar: async (x) => {
    const AdmZip = require('adm-zip');
    const voz = x.voz || 'minha-voz', f = frasesTreino(), z = new AdmZip();
    let meta = '';
    f.forEach((t, i) => {
      const w = wavTreino(voz, i);
      if (!fs.existsSync(w)) return;
      const nome = path.basename(w, '.wav');
      meta += nome + '|' + t + '|' + t + '\n';
      z.addLocalFile(w, 'wavs');
    });
    z.addFile('metadata.csv', Buffer.from(meta, 'utf8'));
    z.addFile('COMO-TREINAR.txt', Buffer.from(GUIA_TREINO, 'utf8'));
    await salvarComo('orfeu-treino-' + voz + '.zip', [{ name: 'Pacote zip', extensions: ['zip'] }], z.toBuffer());
  },
  importarVoz: async () => {
    const r = await dialog.showOpenDialog(janela, { properties: ['openFile'], filters: [{ name: 'Voz do Phonon', extensions: ['safetensors'] }, { name: 'Todos', extensions: ['*'] }] });
    if (r.canceled || !r.filePaths.length) throw new Error('nenhum arquivo escolhido');
    return importarVozPhonon(fs.readFileSync(r.filePaths[0]), path.basename(r.filePaths[0]));
  },
  ajustesTts: () => { throw new Error('no Windows, a voz para o NVDA vem numa próxima versão'); },
};

// pedidos que chegam com áudio (gravado ou aberto na janela): amostras em 24 kHz
const ACOES_AUDIO = {
  gravarParar: (x, pcm, taxa) => novaAmostra(pcm, taxa),
  abrirAudio: (x, pcm, taxa) => novaAmostra(pcm, taxa),
  treinoParar: (x, pcm, taxa) => {
    const z = preparar(pcm, taxa, 40);
    let problema = conferir(pcm, taxa);
    if (z.length < taxa / 2) problema = 'não ouvi nada';
    if (!x.guardarMesmoAssim && problema) return { problema };
    gravarWav(wavTreino(x.voz || 'minha-voz', x.i), z, taxa);
    return { problema, segundos: z.length / taxa };
  },
};

async function responder(id, f) {
  try { volta(id, true, await f()); }
  catch (e) { volta(id, false, (e && e.message) || String(e)); }
}
ipcMain.on('pedir', (e, id, acao, args) => {
  let x = {};
  try { x = args ? JSON.parse(args) : {}; } catch (er) { /* vazio */ }
  const f = ACOES[acao];
  if (!f) return volta(id, false, 'ação desconhecida: ' + acao);
  responder(id, () => f(x));
});
ipcMain.on('pedirAudio', (e, id, acao, args, pcm, taxa) => {
  let x = {};
  try { x = args ? JSON.parse(args) : {}; } catch (er) { /* vazio */ }
  responder(id, () => ACOES_AUDIO[acao](x, Float32Array.from(pcm), taxa));
});
ipcMain.handle('escolherAudio', async () => {
  const r = await dialog.showOpenDialog(janela, { properties: ['openFile'], filters: [{ name: 'Áudio ou vídeo', extensions: ['wav', 'mp3', 'ogg', 'opus', 'm4a', 'aac', 'flac', 'webm', 'mp4', 'm4v', 'mov', 'mkv', '3gp'] }, { name: 'Todos', extensions: ['*'] }] });
  if (r.canceled || !r.filePaths.length) return null;
  // vídeo grande demais não cabe na memória para tirar o som: pedir um trecho
  if (fs.statSync(r.filePaths[0]).size > 400 * 1048576) throw new Error('o arquivo é grande demais (mais de 400 MB). Corte um trecho em que só a pessoa fala');
  return fs.readFileSync(r.filePaths[0]);
});

// ---------------------------------------------------------------- janela
function criarJanela() {
  janela = new BrowserWindow({
    width: 1000, height: 760, title: 'Orfeu', backgroundColor: '#1a1030', icon: path.join(__dirname, 'icone.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: false, nodeIntegration: false, sandbox: false },
  });
  janela.removeMenu();
  janela.webContents.setWindowOpenHandler(({ url }) => { if (/^https:/.test(url)) shell.openExternal(url); return { action: 'deny' }; });
  janela.webContents.on('will-navigate', (e) => e.preventDefault());
  janela.loadFile(path.join(WEB, 'index.html'));
}

app.whenReady().then(() => {
  session.defaultSession.setPermissionRequestHandler((wc, perm, cb) => cb(perm === 'media'));
  session.defaultSession.setPermissionCheckHandler((wc, perm) => perm === 'media');
  // arquivo aberto com o Orfeu (Abrir com): vira amostra para clonar
  // vozes prontas dos motores que vêm no programa (uma vez por motor: se a pessoa apagar a voz, ela não volta)
  try {
    const p = prefs(), feitos = p.embutidos || [];
    const novos = catalogo.TODOS.filter((m) => embutido(m) && !feitos.includes(m.id));
    if (novos.length) { novos.forEach(criarProntas); prefsPor({ embutidos: feitos.concat(novos.map((m) => m.id)) }); }
  } catch (e) { console.error(e); }
  criarJanela();
});
app.on('window-all-closed', () => app.quit());

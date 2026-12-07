// Estúdio Subliminal para Windows: a mesma página do app de Android (pasta web), dentro do Electron.
// Este processo faz o papel do Java do Android: vozes (voz.exe: SAPI 5, vozes OneCore do Windows e
// gravação da voz do NVDA), Gemini, e a gravação do arquivo final na pasta Música\Subliminais.
const { app, BrowserWindow, protocol, net, session, ipcMain, clipboard, shell, powerSaveBlocker } = require('electron');
const path = require('path'), fs = require('fs'), os = require('os'), { execFile } = require('child_process'), { pathToFileURL } = require('url');

protocol.registerSchemesAsPrivileged([{ scheme: 'app', privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true, corsEnabled: true } }]);
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');
if (!app.requestSingleInstanceLock()) app.quit();
app.setAppUserModelId('br.estudiosubliminal.pc');
// O nome do programa entra no User-Agent de cada pedido. Com o "ú" de Estúdio, o Electron não consegue
// montar os cabeçalhos para o protocolo app:// e todo arquivo da página (motor.js, que abre o áudio) falha.
app.userAgentFallback = app.userAgentFallback.normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^\x20-\x7e]/g, '');

let janela = null;
const js = codigo => { if (janela && !janela.isDestroyed()) janela.webContents.executeJavaScript(codigo).catch(() => {}); };
const q = t => JSON.stringify(String(t));
const recurso = nome => app.isPackaged ? path.join(process.resourcesPath, nome) : path.join(__dirname, nome);
const temp = () => { const d = path.join(os.tmpdir(), 'estudio-subliminal'); fs.mkdirSync(d, { recursive: true }); return d; };

// ------------------------------------------------------------ voz.exe
function rodar(exe, args, prazo) {
  return new Promise((ok, erro) => {
    execFile(recurso(exe), args, { windowsHide: true, encoding: 'buffer', maxBuffer: 64 << 20, timeout: prazo || 120000 }, (e, saida, err) => {
      const msg = Buffer.from(err || '').toString('utf8').trim();
      if (e) {
        const m = /ERRO: (.*)/.exec(msg);
        erro(new Error(m ? m[1] : (e.killed ? 'a voz demorou demais' : 'o programa de voz falhou: ' + (msg || e.message))));
        return;
      }
      ok(Buffer.from(saida).toString('utf8'));
    });
  });
}

// lista das vozes: SAPI de 64 bits, SAPI de 32 bits (as que não existem em 64) e OneCore
let VOZES = null;
const nomesIdioma = new Intl.DisplayNames(['pt-BR'], { type: 'language' });
function idiomaNome(tag) { try { return tag ? nomesIdioma.of(tag) : 'idioma desconhecido'; } catch (e) { return tag; } }
async function carregarVozes() {
  const lista = [];
  const ler = async (exe) => { try { return JSON.parse(await rodar(exe, ['listar'], 30000)); } catch (e) { return { sapi: [], onecore: [] }; } };
  const [v64, v32] = await Promise.all([ler('voz.exe'), ler('voz32.exe')]);
  const vistos = new Set();
  for (const v of v64.onecore) lista.push({ nome: 'onecore|' + v.id, exibir: v.nome.replace(/^Microsoft /, '') + ' (Windows)', idioma: v.idioma });
  for (const v of v64.sapi) { vistos.add(v.nome); lista.push({ nome: 'sapi64|' + v.id, exibir: v.nome + ' (SAPI 5)', idioma: v.idioma }); }
  for (const v of v32.sapi) if (!vistos.has(v.nome)) lista.push({ nome: 'sapi32|' + v.id, exibir: v.nome + ' (SAPI 5, 32 bits)', idioma: v.idioma });
  VOZES = lista.map(v => ({ nome: v.nome, exibir: v.exibir, idioma: v.idioma || 'und', idiomaNome: idiomaNome(v.idioma), rede: false, qualidade: 300 }));
  js('window.ttsPronto && window.ttsPronto(true)');
}

// velocidade 0,5 a 3 (a da página) vira a escala de cada motor
const sapiVel = v => String(Math.max(-10, Math.min(10, Math.round(10 * Math.log(v) / Math.log(3)))));
const sapiTom = t => String(Math.max(-10, Math.min(10, Math.round(10 * Math.log2(t) * 1.5))));

// uma fala por vez: o NVDA e as vozes não podem se atropelar
let fila = Promise.resolve();
function naFila(tarefa) { const p = fila.then(tarefa, tarefa); fila = p.catch(() => {}); return p; }

async function sintetizarWav(texto, voz, vel, tom) {
  const nome = 'f' + Date.now() + Math.random().toString(36).slice(2, 7);
  const txt = path.join(temp(), nome + '.txt'), wav = path.join(temp(), nome + '.wav');
  fs.writeFileSync(txt, texto, 'utf8');
  try {
    if (voz === 'nvda') await rodar('voz.exe', ['nvda', txt, wav], 200000);
    else {
      const [motor, ...resto] = (voz || 'onecore|-').split('|');
      const id = resto.join('|') || '-';
      if (motor === 'onecore') await rodar('voz.exe', ['onecore', id, String(vel || 1), String(tom || 1), txt, wav]);
      else await rodar(motor === 'sapi32' ? 'voz32.exe' : 'voz.exe', ['sapi', id, sapiVel(vel || 1), sapiTom(tom || 1), txt, wav]);
    }
    return fs.readFileSync(wav);
  } finally {
    for (const f of [txt, wav]) fs.rm(f, { force: true }, () => {});
  }
}
function responderVoz(id, promessa) {
  promessa.then(b => js('window.vozPronta && window.vozPronta(' + q(id) + ',' + q(b.toString('base64')) + ')'))
    .catch(e => js('window.vozErro && window.vozErro(' + q(id) + ',' + q(e.message) + ')'));
}
ipcMain.on('vozPronta', e => { e.returnValue = !!VOZES; });
ipcMain.on('vozes', e => { e.returnValue = JSON.stringify(VOZES || []); });
ipcMain.on('sintetizar', (e, id, texto, voz, vel, tom) => responderVoz(id, naFila(() => sintetizarWav(texto, voz, vel, tom))));
ipcMain.on('nvda', (e, id, texto) => responderVoz(id, naFila(() => sintetizarWav(texto, 'nvda'))));
ipcMain.handle('falar', (e, texto, voz, vel, tom) => naFila(() => sintetizarWav(texto, voz, vel, tom)).then(b => b.toString('base64')));

// ------------------------------------------------------------ Gemini (o mesmo pedido do Gemini.java)
async function pedirGemini(chave, modelo, voz, estilo, texto) {
  const parte = { type: 'text', text: texto };
  if (estilo) parte.annotations = [{ type: 'speech_metadata', style: estilo }];
  const corpo = { model: modelo, input: [{ type: 'user_input', content: [parte] }], response_format: { type: 'audio', mime_type: 'audio/wav' }, generation_config: { speech_config: [{ voice: voz }] } };
  let r;
  try {
    r = await net.fetch('https://generativelanguage.googleapis.com/v1beta/interactions', {
      method: 'POST', headers: { 'Content-Type': 'application/json; charset=utf-8', 'x-goog-api-key': chave }, body: JSON.stringify(corpo)
    });
  } catch (e) { throw new Error('Sem internet: o Gemini precisa de conexão para gerar a voz.'); }
  const txt = await r.text();
  const msg = () => { try { return JSON.parse(txt).error.message || txt; } catch (e) { return txt.slice(0, 300); } };
  if (r.status === 429) { const m = /"retryDelay"\s*:\s*"(\d+)/.exec(txt); throw new Error('LIMITE:' + (m ? Math.max(1, +m[1]) : 30) + ':' + msg()); }
  if (r.status === 400 && txt.includes('API_KEY_INVALID')) throw new Error('A chave do Gemini não é válida. Confira se colou a chave inteira.');
  if (r.status === 401 || r.status === 403) throw new Error('O Google recusou a chave (' + r.status + '): ' + msg());
  if (r.status >= 400) throw new Error('O Gemini respondeu com erro ' + r.status + ': ' + msg());
  const o = JSON.parse(txt);
  let dados = null;
  for (const p of o.steps || []) for (const c of p.content || []) if (c && c.type === 'audio' && c.data) dados = c.data;
  if (!dados && o.output_audio) dados = o.output_audio.data;
  if (!dados && o.candidates && o.candidates[0]) for (const p of (o.candidates[0].content || {}).parts || []) if (p.inlineData) dados = p.inlineData.data;
  if (!dados) throw new Error('O Gemini respondeu, mas sem áudio. Tente de novo ou troque o estilo.');
  let audio = Buffer.from(dados, 'base64');
  if (audio.slice(0, 4).toString('latin1') !== 'RIFF') audio = Buffer.concat([cabecalhoWav(24000, 1, audio.length), audio]);
  return audio;
}
ipcMain.on('gemini', (e, id, chave, modelo, voz, estilo, texto) => responderVoz(id, pedirGemini(chave, modelo, voz, estilo, texto)));
ipcMain.on('colar', e => { e.returnValue = clipboard.readText() || ''; });

// ------------------------------------------------------------ gravação do arquivo final
function cabecalhoWav(taxa, canais, bytes) {
  const h = Buffer.alloc(44);
  h.write('RIFF', 0, 'latin1'); h.writeUInt32LE(36 + bytes, 4); h.write('WAVE', 8, 'latin1');
  h.write('fmt ', 12, 'latin1'); h.writeUInt32LE(16, 16); h.writeUInt16LE(1, 20); h.writeUInt16LE(canais, 22);
  h.writeUInt32LE(taxa, 24); h.writeUInt32LE(taxa * canais * 2, 28); h.writeUInt16LE(canais * 2, 32); h.writeUInt16LE(16, 34);
  h.write('data', 36, 'latin1'); h.writeUInt32LE(bytes, 40);
  return h;
}
const pastaSaida = () => path.join(app.getPath('music'), 'Subliminais');
let exp = null, ultimoArquivo = null, acordado = null;
function limparNome(n) { return String(n || 'Subliminal').replace(/[\\/:*?"<>|\x00-\x1f]/g, ' ').replace(/\s+/g, ' ').trim().slice(0, 100) || 'Subliminal'; }
function cancelarExp() {
  if (!exp) return;
  try { fs.closeSync(exp.fd); } catch (e) { /* já fechado */ }
  fs.rm(exp.temp, { force: true }, () => {});
  exp = null;
}
ipcMain.on('exportarComecar', (e, nome, formato, taxa, canais) => {
  cancelarExp();
  try {
    const t = path.join(temp(), 'gravando-' + Date.now() + '.wav');
    const fd = fs.openSync(t, 'w');
    fs.writeSync(fd, cabecalhoWav(taxa, canais, 0));
    exp = { fd, temp: t, nome: limparNome(nome), formato: formato === 'wav' ? 'wav' : 'm4a', taxa, canais, bytes: 0 };
    e.returnValue = '';
  } catch (x) { e.returnValue = 'Não consegui criar o arquivo temporário: ' + x.message; }
});
ipcMain.on('exportarBloco', (e, b64) => {
  if (!exp) { e.returnValue = 'A gravação não começou.'; return; }
  try { const b = Buffer.from(b64, 'base64'); fs.writeSync(exp.fd, b); exp.bytes += b.length; e.returnValue = ''; }
  catch (x) { e.returnValue = 'Não consegui gravar (disco cheio?): ' + x.message; }
});
ipcMain.on('exportarCancelar', e => { cancelarExp(); e.returnValue = true; });
ipcMain.handle('exportarTerminar', async () => {
  const x = exp;
  if (!x) return JSON.stringify({ ok: false, erro: 'A gravação não começou.' });
  exp = null;
  try {
    fs.writeSync(x.fd, cabecalhoWav(x.taxa, x.canais, x.bytes), 0, 44, 0);
    fs.closeSync(x.fd);
    fs.mkdirSync(pastaSaida(), { recursive: true });
    let final = path.join(pastaSaida(), x.nome + '.' + x.formato);
    for (let i = 2; fs.existsSync(final); i++) final = path.join(pastaSaida(), x.nome + ' (' + i + ').' + x.formato);
    if (x.formato === 'wav') fs.renameSync(x.temp, final);
    else { await rodar('voz.exe', ['m4a', x.temp, final], 30 * 60000); fs.rmSync(x.temp, { force: true }); }
    ultimoArquivo = final;
    return JSON.stringify({ ok: true, nome: path.basename(final), pasta: 'Música, pasta Subliminais' });
  } catch (err) {
    fs.rm(x.temp, { force: true }, () => {});
    return JSON.stringify({ ok: false, erro: err.message });
  }
});
ipcMain.on('abrirExportado', e => { e.returnValue = !!ultimoArquivo; if (ultimoArquivo) shell.openPath(ultimoArquivo); });
ipcMain.on('mostrarExportado', e => { e.returnValue = !!ultimoArquivo; if (ultimoArquivo) shell.showItemInFolder(ultimoArquivo); });
ipcMain.on('manterTela', (e, sim) => {
  if (sim && acordado === null) acordado = powerSaveBlocker.start('prevent-app-suspension');
  if (!sim && acordado !== null) { powerSaveBlocker.stop(acordado); acordado = null; }
  e.returnValue = true;
});

// ------------------------------------------------------------ janela
function criarJanela() {
  janela = new BrowserWindow({
    width: 900, height: 820, title: 'Estúdio Subliminal', autoHideMenuBar: true,
    icon: path.join(__dirname, 'icone.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: false, backgroundThrottling: false }
  });
  janela.removeMenu();
  janela.loadURL('app://estudio/index.html');
  janela.on('page-title-updated', e => e.preventDefault());
  janela.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
  janela.webContents.on('did-finish-load', () => { if (VOZES) js('window.ttsPronto && window.ttsPronto(true)'); });
  // Esc faz o papel do botão voltar do Android
  janela.webContents.on('before-input-event', (ev, i) => {
    if (i.type === 'keyDown' && i.key === 'Escape' && !i.alt && !i.control && !i.shift && !i.meta) {
      js('document.activeElement && document.activeElement.tagName === "SELECT" ? 0 : (window.voltarAndroid && window.voltarAndroid())');
    }
  });
  janela.on('close', () => { js('window.aoSair && window.aoSair()'); });
}

app.on('second-instance', () => { if (janela) { if (janela.isMinimized()) janela.restore(); janela.focus(); } });
app.on('window-all-closed', () => { cancelarExp(); app.quit(); });

app.whenReady().then(() => {
  const raiz = path.join(__dirname, 'web');
  protocol.handle('app', req => {
    let p = decodeURIComponent(new URL(req.url).pathname);
    if (!p || p === '/') p = '/index.html';
    const f = path.normalize(path.join(raiz, p));
    if (!f.startsWith(raiz)) return new Response('', { status: 404 });
    return net.fetch(pathToFileURL(f).toString());
  });
  session.defaultSession.setPermissionRequestHandler((wc, perm, ok) => ok(['clipboard-read', 'clipboard-sanitized-write'].includes(perm)));
  criarJanela();
  carregarVozes();
});

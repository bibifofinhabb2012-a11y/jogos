// Ânima para Windows (versão 1.23). A janela é a mesma página do app do celular (tarot-acessivel/web), servida em
// anima://app/, com window.Android feito em ponte/android.js. Os baralhos e perfis ficam na pasta de dados do programa,
// como no celular: baralhos/ID/baralho.json, CARTA.jpg, CARTA-orig.jpg e perfis/ID/arquivos.
// O celular vira o baralho (sensor e vibração) e os baralhos ficam iguais nos dois: pelo Wi-Fi, este processo atende
// o celular (busca por UDP na porta 47831 e conexão TCP na 47830); pela internet, a página usa a sala do servidor da mesa.
const { app, BrowserWindow, ipcMain, Menu, shell, dialog, clipboard, nativeImage, protocol, session, powerSaveBlocker } = require('electron');
const path = require('path'), fs = require('fs'), os = require('os'), net = require('net'), dgram = require('dgram'), { spawn } = require('child_process');

protocol.registerSchemesAsPrivileged([{ scheme: 'anima', privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true, corsEnabled: true, codeCache: true } }]);
if (!app.requestSingleInstanceLock()) app.quit();
app.setAppUserModelId('br.tarotacessivel.pc');
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');

const DADOS = () => app.getPath('userData');
const pastaWeb = () => { const junto = path.join(__dirname, 'web'); return fs.existsSync(path.join(junto, 'index.html')) ? junto : path.join(__dirname, '..', 'web'); };
const pastaPdfjs = () => path.join(path.dirname(require.resolve('pdfjs-dist/package.json')), 'build');
let janela = null, bloqueio = null;

const TIPOS = { html: 'text/html; charset=utf-8', js: 'text/javascript; charset=utf-8', mjs: 'text/javascript; charset=utf-8', css: 'text/css; charset=utf-8', json: 'application/json',
  jpg: 'image/jpeg', jpeg: 'image/jpeg', png: 'image/png', svg: 'image/svg+xml', webp: 'image/webp', gif: 'image/gif', mp3: 'audio/mpeg', m4a: 'audio/mp4', aac: 'audio/aac',
  ogg: 'audio/ogg', opus: 'audio/ogg', wav: 'audio/wav', flac: 'audio/flac', webm: 'audio/webm', '3gp': 'audio/3gpp', amr: 'audio/amr', woff2: 'font/woff2', ttf: 'font/ttf', otf: 'font/otf', map: 'application/json' };
/** Endereço anima://app/... → arquivo, sem deixar sair das pastas. */
function arquivoDe(caminho) {
  let p = decodeURIComponent(caminho);
  if (p === '/' || !p) p = '/index.html';
  let m = /^\/meus\/([a-z0-9-]{1,60})\/([a-z0-9-]{1,60}\.jpg)$/.exec(p);
  if (m) return path.join(DADOS(), 'baralhos', m[1], m[2]);
  m = /^\/perfil\/([a-z0-9-]{1,40})\/([a-z0-9-]{1,40}\.[a-z0-9]{2,5})$/.exec(p);
  if (m) return path.join(DADOS(), 'perfis', m[1], m[2]);
  m = /^\/pdfjs\/([a-z0-9.\-]+\.mjs)$/.exec(p);
  if (m) return path.join(pastaPdfjs(), m[1]);
  const base = pastaWeb(), f = path.normalize(path.join(base, p));
  return f.startsWith(base) ? f : null;
}
function servir() {
  protocol.handle('anima', async (req) => {
    const u = new URL(req.url);
    const f = arquivoDe(u.pathname);
    try {
      if (!f) throw new Error('fora');
      const dados = await fs.promises.readFile(f);
      const ext = path.extname(f).slice(1).toLowerCase();
      return new Response(dados, { status: 200, headers: { 'Content-Type': TIPOS[ext] || 'application/octet-stream', 'Cache-Control': 'no-cache' } });
    } catch (e) {
      return new Response('não achei', { status: 404, headers: { 'Content-Type': 'text/plain; charset=utf-8' } });
    }
  });
}

// ---------- janela ----------
function mostrar() {
  if (!janela || janela.isDestroyed()) return;
  if (janela.isMinimized()) janela.restore();
  janela.show();
  // o Windows não deixa um programa aberto por outro tomar a frente sozinho: sem isso o leitor de tela não falava nada
  janela.setAlwaysOnTop(true); janela.moveTop(); app.focus({ steal: true }); janela.focus(); janela.webContents.focus();
  setTimeout(() => { if (janela && !janela.isDestroyed()) { janela.setAlwaysOnTop(false); janela.focus(); janela.webContents.focus(); } }, 700);
}
const naPagina = (codigo) => { if (janela && !janela.isDestroyed()) janela.webContents.executeJavaScript(codigo).catch(() => {}); };
const menuDaPagina = (acao) => naPagina('window.__menu && window.__menu(' + JSON.stringify(acao) + ')');
function menu() {
  return Menu.buildFromTemplate([
    { label: '&Ânima', submenu: [
      { label: 'Início', accelerator: 'Alt+Home', click: () => menuDaPagina('inicio') },
      { label: 'Nova tiragem', accelerator: 'CmdOrCtrl+N', click: () => menuDaPagina('nova') },
      { label: 'Baralhos', accelerator: 'CmdOrCtrl+B', click: () => menuDaPagina('baralhos') },
      { label: 'Celular como baralho', accelerator: 'CmdOrCtrl+L', click: () => menuDaPagina('remoto') },
      { label: 'Sincronizar os baralhos com o celular agora', accelerator: 'CmdOrCtrl+Shift+S', click: () => menuDaPagina('sincronizar') },
      { type: 'separator' },
      { label: 'Abrir a pasta das imagens e PDFs', click: () => shell.openPath(pastaSaida()) },
      { label: 'Abrir a pasta dos dados (baralhos e perfis)', click: () => shell.openPath(DADOS()) },
      { type: 'separator' },
      { label: 'Fechar', accelerator: 'CmdOrCtrl+Q', click: () => app.quit() }
    ] },
    { label: '&Tiragem', submenu: [
      { label: 'Embaralhar uma vez', accelerator: 'CmdOrCtrl+E', click: () => menuDaPagina('embaralhar') },
      { label: 'Cortar o monte', accelerator: 'CmdOrCtrl+K', click: () => menuDaPagina('cortar') },
      { label: 'Travar o monte', accelerator: 'CmdOrCtrl+T', click: () => menuDaPagina('travar') },
      { label: 'Tirar a próxima carta', accelerator: 'CmdOrCtrl+Enter', click: () => menuDaPagina('tirar') },
      { label: 'Ouvir a mesa (as cartas tiradas)', accelerator: 'CmdOrCtrl+M', click: () => menuDaPagina('ouvirMesa') },
      { label: 'Repetir a última fala', accelerator: 'CmdOrCtrl+R', click: () => menuDaPagina('repetir') },
      { label: 'Voltar', accelerator: 'Alt+Left', click: () => menuDaPagina('voltar') }
    ] },
    { label: '&Editar', submenu: [
      { role: 'undo', label: 'Desfazer' }, { role: 'redo', label: 'Refazer' }, { type: 'separator' },
      { role: 'cut', label: 'Recortar' }, { role: 'copy', label: 'Copiar' }, { role: 'paste', label: 'Colar' }, { role: 'selectAll', label: 'Selecionar tudo' }
    ] },
    { label: '&Ver', submenu: [
      { role: 'zoomIn', label: 'Aumentar' }, { role: 'zoomOut', label: 'Diminuir' }, { role: 'resetZoom', label: 'Tamanho normal' },
      { type: 'separator' }, { role: 'togglefullscreen', label: 'Tela cheia' }, { role: 'reload', label: 'Recarregar a página' }
    ] }
  ]);
}
function abrir() {
  if (janela && !janela.isDestroyed()) { mostrar(); return; }
  janela = new BrowserWindow({
    width: 1000, height: 900, show: false, title: 'Ânima', backgroundColor: '#1d1430', icon: path.join(__dirname, 'icone.png'),
    webPreferences: { preload: path.join(__dirname, 'ponte', 'android.js'), contextIsolation: false, sandbox: false, nodeIntegration: false, backgroundThrottling: false, spellcheck: false }
  });
  janela.loadURL('anima://app/index.html');
  janela.once('ready-to-show', mostrar);
  janela.on('page-title-updated', (e) => e.preventDefault());
  janela.webContents.setWindowOpenHandler(({ url }) => { if (/^https?:/.test(url)) shell.openExternal(url); return { action: 'deny' }; });
  janela.webContents.on('will-navigate', (e, url) => { if (!url.startsWith('anima:')) { e.preventDefault(); if (/^https?:/.test(url)) shell.openExternal(url); } });
  janela.on('closed', () => { janela = null; });
}
function pastaSaida() { const p = path.join(app.getPath('downloads'), 'Ânima'); fs.mkdirSync(p, { recursive: true }); return p; }

app.on('second-instance', () => abrir());
app.on('window-all-closed', () => app.quit());
app.on('will-quit', () => { try { if (celular) celular.destroy(); } catch (e) { /* já foi */ } });
app.on('accessibility-support-changed', (e, ligado) => naPagina('window.leitorMudou && window.leitorMudou(' + !!ligado + ')'));

app.whenReady().then(() => {
  if (nvdaRodando()) app.setAccessibilitySupportEnabled(true);
  servir();
  // microfone e câmera (gravar o som de abertura, chamada com o consulente): só para a página do Ânima
  session.defaultSession.setPermissionRequestHandler((wc, permissao, ok, det) => ok(String(det.requestingUrl || '').startsWith('anima:') && ['media', 'clipboard-read', 'clipboard-sanitized-write', 'notifications'].includes(permissao)));
  session.defaultSession.setPermissionCheckHandler((wc, permissao, origem) => String(origem || '').startsWith('anima:'));
  Menu.setApplicationMenu(menu());
  abrir();
  ligarWifi();
});

// ---------- o celular pelo Wi-Fi ----------
let porta = 47830, hashLan = '', celular = null, nomeCelular = '';
const PORTA_BUSCA = 47831;
function ligarWifi() {
  const servidor = net.createServer((s) => {
    let buf = '', saudou = false;
    s.setNoDelay(true);
    s.setTimeout(60000, () => s.destroy());
    s.on('data', (d) => {
      buf += d.toString('utf8');
      let i;
      while ((i = buf.indexOf('\n')) >= 0) {
        const linha = buf.slice(0, i); buf = buf.slice(i + 1);
        if (!saudou) {
          const m = /^ANIMA 1 ([a-f0-9]+) ?(.*)$/.exec(linha.trim());
          if (!m) { s.destroy(); return; }
          if (!hashLan || m[1] !== hashLan) { s.end('ANIMA-NAO codigo\n'); return; }
          saudou = true;
          if (celular && celular !== s) { try { celular.destroy(); } catch (e) { /* já foi */ } }
          celular = s; nomeCelular = m[2] || 'celular';
          s.write('ANIMA-OK 1 ' + os.hostname() + '\n');
          continue;
        }
        if (celular === s && linha) mandarPagina('remoto:linha', linha);
      }
      if (buf.length > 8 << 20) s.destroy();
    });
    s.on('error', () => {});
    s.on('close', () => { if (celular === s) { celular = null; mandarPagina('remoto:caiu', 'A conexão pelo Wi-Fi caiu.'); } });
  });
  let tentativas = 0;
  servidor.on('error', (e) => { if (e.code === 'EADDRINUSE' && tentativas++ < 5) { porta++; servidor.listen(porta, '0.0.0.0'); } });
  servidor.listen(porta, '0.0.0.0');
  const sock = dgram.createSocket({ type: 'udp4', reuseAddr: true });
  sock.on('message', (m, de) => {
    if (!/^ANIMA-BUSCA 1/.test(m.toString('utf8')) || !hashLan) return;
    const r = Buffer.from('ANIMA-AQUI 1 ' + porta + ' ' + os.hostname());
    sock.send(r, de.port, de.address, () => {});
  });
  sock.on('error', () => {});
  sock.bind(PORTA_BUSCA, '0.0.0.0');
}
function mandarPagina(canal, ...a) { if (janela && !janela.isDestroyed()) janela.webContents.send(canal, ...a); }
ipcMain.on('remoto:codigo', (e, h) => { hashLan = String(h || ''); });
ipcMain.on('remoto:mandar', (e, linha) => { if (celular && !celular.destroyed) celular.write(String(linha).replace(/\n/g, ' ') + '\n'); });
ipcMain.on('remoto:desligar', () => { if (celular) { try { celular.destroy(); } catch (x) { /* já foi */ } celular = null; } });

// ---------- o que a ponte (ponte/android.js) pede ----------
ipcMain.on('pc:inicio', (e) => {
  e.returnValue = {
    dados: DADOS(), temp: path.join(app.getPath('temp'), 'anima'), saida: pastaSaida(), imagens: path.join(app.getPath('pictures'), 'Ânima'),
    versao: app.getVersion(), empacotado: app.isPackaged, plataforma: process.platform, nome: os.hostname()
  };
});
ipcMain.on('pc:leitor', (e) => { e.returnValue = app.accessibilitySupportEnabled || nvdaRodando(); });

// ---------- falas direto no NVDA ----------
// As regiões de aviso da página (aria-live) nem sempre chegam ao NVDA numa janela do Electron. Com o NVDA aberto,
// a fala vai direto para ele, pela biblioteca oficial (nvdaControllerClient.dll, LGPL, da NV Access); sem ele, a página
// continua usando as regiões de aviso (Narrador, JAWS).
let nvda = null;
function carregarNvda() {
  if (nvda !== null) return nvda;
  nvda = false;
  if (process.platform !== 'win32') return nvda;
  try {
    const koffi = require('koffi');
    const dll = [path.join(process.resourcesPath || '', 'nvdaControllerClient.dll'), path.join(__dirname, 'nvdaControllerClient.dll')].find((f) => fs.existsSync(f));
    if (!dll) return nvda;
    const lib = koffi.load(dll);
    nvda = {
      rodando: lib.func('int nvdaController_testIfRunning()'),
      falar: lib.func('int nvdaController_speakText(str16 texto)'),
      calar: lib.func('int nvdaController_cancelSpeech()')
    };
  } catch (e) { console.error('nvda', e); nvda = false; }
  return nvda;
}
function nvdaRodando() { const n = carregarNvda(); try { return !!n && n.rodando() === 0; } catch (e) { return false; } }
ipcMain.on('pc:falar', (e, texto, urgente) => {
  let ok = false;
  try {
    const n = carregarNvda();
    if (n && n.rodando() === 0) {
      if (urgente) n.calar();
      ok = n.falar(String(texto || '').slice(0, 4000)) === 0;
    }
  } catch (x) { ok = false; }
  e.returnValue = ok;
});
ipcMain.on('pc:colar', (e) => { e.returnValue = clipboard.readText(); });
ipcMain.on('pc:copiar', (e, t) => { clipboard.writeText(String(t)); e.returnValue = true; });
ipcMain.on('pc:copiarImagem', (e, caminho) => { try { clipboard.writeImage(nativeImage.createFromPath(caminho)); e.returnValue = true; } catch (x) { e.returnValue = false; } });
ipcMain.on('pc:abrirLink', (e, url) => { if (/^https:\/\//.test(url)) shell.openExternal(url); });
ipcMain.on('pc:mostrarArquivo', (e, p) => { if (p) shell.showItemInFolder(p); });
ipcMain.on('pc:abrirPasta', (e, p) => { if (p) shell.openPath(p); });
ipcMain.on('pc:fundo', (e, cor) => { try { if (janela) janela.setBackgroundColor(cor); } catch (x) { /* cor ruim */ } });
ipcMain.on('pc:acordado', (e, sim) => {
  if (sim && bloqueio === null) bloqueio = powerSaveBlocker.start('prevent-app-suspension');
  if (!sim && bloqueio !== null) { powerSaveBlocker.stop(bloqueio); bloqueio = null; }
});
ipcMain.handle('pc:escolher', async (e, opcoes) => {
  const r = await dialog.showOpenDialog(BrowserWindow.fromWebContents(e.sender), opcoes);
  return r.canceled ? [] : r.filePaths;
});
ipcMain.on('pc:instalar', (e, exe) => {
  // Instalador do electron-builder: /S sem perguntas; --force-run abre o programa de novo no fim.
  // Ele instala para todos os usuários, então pede administrador: abrir direto (spawn) dava "A JavaScript error
  // occurred in the main process" (o Windows recusa com "requer elevação" e o erro chegava sem ninguém ouvindo).
  // Agora vai pelo PowerShell com RunAs: o Windows mostra a pergunta do administrador (Sim abre o instalador).
  const avisar = (t) => naPagina('window.falar && window.falar(' + JSON.stringify(t) + ', true)');
  const aspas = (t) => "'" + String(t).replace(/'/g, "''") + "'";
  try {
    const ps = spawn('powershell.exe', ['-NoProfile', '-NonInteractive', '-WindowStyle', 'Hidden', '-Command',
      'try { Start-Process -FilePath ' + aspas(exe) + " -ArgumentList '/S','--force-run' -Verb RunAs -ErrorAction Stop; exit 0 } catch { exit 1 }"],
      { windowsHide: true, stdio: 'ignore' });
    ps.on('error', (x) => avisar('Não consegui abrir o instalador: ' + x.message + '. Ele ficou em ' + exe + '; abra esse arquivo para instalar.'));
    ps.on('exit', (cod) => {
      if (cod === 0) setTimeout(() => app.quit(), 800);
      else avisar('A instalação não começou: o Windows não recebeu a permissão de administrador. Para tentar de novo: Ajustes, Atualização do app, Baixar e instalar, e responda Sim na pergunta do Windows.');
    });
  } catch (x) { avisar('Não consegui abrir o instalador: ' + x.message); }
});
// nenhum erro do processo principal vira mais a janela "A JavaScript error occurred": vai para o registro e a página fala
process.on('uncaughtException', (x) => {
  try { fs.appendFileSync(path.join(DADOS(), 'erros.txt'), new Date().toISOString() + ' ' + (x && x.stack || x) + '\n'); } catch (y) { /* nada */ }
  naPagina('window.falar && window.falar(' + JSON.stringify('Aconteceu um erro no Ânima: ' + (x && x.message || x)) + ', true)');
});

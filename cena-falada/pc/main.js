// Linear Video para Windows (antes Cena Falada para Windows).
// Duas janelas: o editor (a mesma página do app do celular, com window.Android feito aqui, em estudio/android.js)
// e a janela da conexão e da câmera para chamadas (web/index.html).
// O processo principal acha o celular na rede (UDP), conecta (TCP, modo estúdio: o computador comanda a câmera
// do celular), repassa as imagens à ponte (ponte.exe, C++, câmera virtual "Cena Falada" do Windows) e à prévia do editor.
const { app, BrowserWindow, ipcMain, Tray, Menu, Notification, nativeImage, shell, powerSaveBlocker, dialog, clipboard } = require('electron');
const path = require('path'), fs = require('fs'), os = require('os'), dgram = require('dgram'), net = require('net'), { spawn } = require('child_process');
const { Celular, argumentos } = require('./celular');

const PORTA = 47820, PORTA_BUSCA = 47821;
if (!app.requestSingleInstanceLock()) { app.quit(); }
app.setAppUserModelId('br.cenafalada.pc');
// detector de rostos e de texto do Chromium (Windows): descrição sem internet e corte de foto com o rosto no centro
app.commandLine.appendSwitch('enable-experimental-web-platform-features');
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');

let editor = null, janelaCamera = null, bandeja = null, saindo = false, avisouBandeja = false;
let ponte = null, ponteViva = false, ponteErro = '', reiniciando = false;
let celulares = {}; // ip → {ip, porta, nome, visto}
let estado = { conectado: false, conectando: false, nome: '', ip: '', qps: 0, usando: false, pronta: false, largura: 0, altura: 0, versao: 0 };
let semAutomatico = false; // a pessoa desconectou: não reconecta sozinho até ela pedir
let bloqueioEnergia = null;

const arquivoConfig = () => path.join(app.getPath('userData'), 'config.json');
let config = { tamanho: '1280x720', automatico: true, comWindows: false, ultimo: null };
try { config = Object.assign(config, JSON.parse(fs.readFileSync(arquivoConfig(), 'utf8'))); } catch (e) { /* primeira vez */ }
const guardar = () => { try { fs.writeFileSync(arquivoConfig(), JSON.stringify(config)); } catch (e) { /* disco */ } };

const vivas = () => [editor, janelaCamera].filter(j => j && !j.isDestroyed());
const mandar = (canal, dado) => { for (const j of vivas()) j.webContents.send(canal, dado); };
const mandarEditor = (canal, ...a) => { if (editor && !editor.isDestroyed()) editor.webContents.send(canal, ...a); };
const tudo = () => ({ estado, celulares: Object.values(celulares), config, ponteErro, ponteViva });
const atualizar = () => { mandar('tudo', tudo()); if (bandeja) bandeja.setToolTip(textoCurto()); };
function textoCurto() {
  if (estado.conectado) return 'Linear Video: conectado ao ' + estado.nome;
  return 'Linear Video: esperando o celular';
}
function avisar(t) { mandar('aviso', t); }

// ---------- ponte (C++): a câmera virtual ----------
function recurso(nome) { return app.isPackaged ? path.join(process.resourcesPath, nome) : path.join(__dirname, nome); }
function ligarPonte() {
  const [w, h] = (config.tamanho || '1280x720').split('x');
  ponteErro = '';
  if (process.platform !== 'win32') { ponteErro = 'A câmera virtual só existe no Windows.'; return; }
  let p;
  try { p = spawn(recurso('ponte.exe'), [w, h], { windowsHide: true, stdio: ['pipe', 'pipe', 'ignore'] }); }
  catch (e) { ponteErro = 'Não consegui abrir a ponte da câmera: ' + e.message; atualizar(); return; }
  ponte = p; ponteViva = true;
  let resto = '';
  p.stdout.setEncoding('utf8');
  p.stdout.on('data', t => {
    resto += t;
    let i;
    while ((i = resto.indexOf('\n')) >= 0) { const l = resto.slice(0, i).trim(); resto = resto.slice(i + 1); if (l) evento(l); }
  });
  p.on('error', e => { ponteErro = 'A ponte da câmera falhou: ' + e.message; });
  p.on('exit', codigo => {
    if (ponte !== p) return;
    ponte = null; ponteViva = false; estado.pronta = false;
    if (!saindo && !reiniciando && !ponteErro) ponteErro = 'A câmera para chamadas fechou sozinha (código ' + codigo + ').';
    atualizar();
  });
  atualizar();
}
function comando(t) { if (ponte && ponte.stdin.writable) ponte.stdin.write(t + '\n'); }
function evento(linha) {
  let e; try { e = JSON.parse(linha); } catch (x) { return; }
  switch (e.ev) {
    case 'pronta': estado.pronta = true; estado.largura = e.largura; estado.altura = e.altura; atualizar(); if (cel.conectado) ligarPonteAoCelular(); break;
    case 'erro': ponteErro = e.texto; atualizar(); break;
    case 'medida':
      estado.qps = e.qps;
      if (e.usando !== estado.usando) { estado.usando = e.usando; avisar(e.usando ? 'Um programa começou a usar a câmera Cena Falada.' : 'Nenhum programa está usando a câmera Cena Falada agora.'); }
      mandar('tudo', tudo());
      break;
    case 'app':
      if (e.usando !== estado.usando) { estado.usando = e.usando; avisar(e.usando ? 'Um programa começou a usar a câmera Cena Falada.' : 'Nenhum programa está usando a câmera Cena Falada agora.'); atualizar(); }
      break;
    default: break; // conectando, conectado, caiu: são da conversa com o repasse local, não com o celular
  }
}
function reiniciarPonte() {
  reiniciando = true;
  const p = ponte;
  const depois = () => { reiniciando = false; ligarPonte(); };
  if (!p) { depois(); return; }
  p.once('exit', () => setTimeout(depois, 300));
  comando('sair');
  setTimeout(() => { try { p.kill(); } catch (e) { /* já foi */ } }, 2500);
}

// ---------- repasse local: a ponte conversa com este processo como se fosse o celular ----------
let repasse = null, portaRepasse = 0, ponteSock = null;
function ligarRepasse() {
  repasse = net.createServer(s => {
    let linha = '';
    s.setNoDelay(true);
    const ler = d => {
      linha += d.toString('utf8');
      if (!linha.includes('\n')) return;
      s.removeListener('data', ler);
      s.on('data', () => { /* ping da ponte */ });
      s.write('CENA-OK 1 ' + (estado.nome || 'celular') + '\n');
      if (ponteSock) try { ponteSock.destroy(); } catch (e) { /* nada */ }
      ponteSock = s;
    };
    s.on('data', ler);
    s.on('error', () => {});
    s.on('close', () => { if (ponteSock === s) ponteSock = null; });
  });
  repasse.listen(0, '127.0.0.1', () => { portaRepasse = repasse.address().port; });
}
function ligarPonteAoCelular() { if (portaRepasse && ponteViva) comando('conectar 127.0.0.1 ' + portaRepasse); }

// ---------- o celular ----------
const cel = new Celular(os.hostname());
let ultimoQuadro = null, giroQuadro = 0, querPrevia = false, ultimaPrevia = 0, quadrosNoSegundo = 0;
cel.on('conectou', c => {
  estado.conectando = false; estado.conectado = true; estado.nome = c.nome; estado.ip = c.ip; estado.versao = c.versao;
  config.ultimo = { ip: c.ip, nome: c.nome }; guardar();
  if (!bloqueioEnergia) bloqueioEnergia = powerSaveBlocker.start('prevent-app-suspension');
  ligarPonteAoCelular();
  atualizar();
  mandarEditor('pc:celular', { conectado: true, nome: c.nome, versao: c.versao });
  const t = 'Conectado ao ' + c.nome + '.' + (c.versao < 2 ? ' O Linear Video desse celular é antigo: a câmera para chamadas funciona, mas para gravar daqui atualize o app do celular para a versão 3.0.' : '');
  avisar(t);
  if (!vivas().some(j => j.isVisible())) new Notification({ title: 'Linear Video', body: t }).show();
});
cel.on('caiu', ({ estava, motivo }) => {
  const nome = estado.nome;
  estado.conectando = false; estado.conectado = false; estado.qps = 0;
  if (bloqueioEnergia !== null) { powerSaveBlocker.stop(bloqueioEnergia); bloqueioEnergia = null; }
  if (ponteSock) { try { ponteSock.destroy(); } catch (e) { /* nada */ } ponteSock = null; }
  if (estado.ip) delete celulares[estado.ip];
  ultimoQuadro = null;
  atualizar();
  mandarEditor('pc:celular', { conectado: false, nome, motivo });
  const t = estava ? 'A conexão com o ' + nome + ' caiu.' + (semAutomatico ? '' : ' Conecto de novo sozinho quando o celular aparecer.')
    : 'Não consegui conectar ao celular em ' + estado.ip + (motivo ? ' (' + motivo + ')' : '') + '. Confira se o Linear Video está aberto no celular, na tela "Usar o celular como webcam do computador", e se os dois estão no mesmo Wi-Fi.';
  avisar(t);
  if (estava && !vivas().some(j => j.isVisible())) new Notification({ title: 'Linear Video', body: 'A conexão com o celular caiu.' }).show();
});
cel.on('quadro', (jpeg, giro, opcoes, inteiro) => {
  ultimoQuadro = jpeg; giroQuadro = giro; quadrosNoSegundo++;
  if (ponteSock && ponteSock.writableLength < (2 << 20)) ponteSock.write(inteiro);
  const agora = Date.now();
  if (querPrevia && agora - ultimaPrevia >= 80) { ultimaPrevia = agora; mandarEditor('pc:quadro', jpeg, giro); }
});
cel.on('aviso', (f, s) => {
  let a;
  try { a = argumentos(s); } catch (e) { a = [s]; }
  mandarEditor('pc:aviso', f, a);
});
setInterval(() => { if (!ponteViva) { estado.qps = quadrosNoSegundo; } quadrosNoSegundo = 0; }, 1000);

function conectar(ip, porta) {
  semAutomatico = false;
  estado.conectando = true; estado.ip = ip; atualizar();
  cel.conectar(ip, porta || PORTA);
}
function desconectar() {
  semAutomatico = true;
  cel.desconectar();
  estado.conectado = estado.conectando = false; estado.qps = 0; atualizar();
}

// ---------- busca na rede ----------
let sock = null;
function enderecosDeBusca() {
  const lista = new Set(['255.255.255.255']);
  for (const nets of Object.values(os.networkInterfaces())) for (const n of nets || []) {
    if (n.family !== 'IPv4' || n.internal || !n.netmask) continue;
    const a = n.address.split('.').map(Number), m = n.netmask.split('.').map(Number);
    lista.add(a.map((x, i) => (x | (~m[i] & 255)) & 255).join('.'));
  }
  return [...lista];
}
function buscar() {
  if (!sock) return;
  const msg = Buffer.from('CENA-BUSCA 1');
  for (const ip of enderecosDeBusca()) sock.send(msg, PORTA_BUSCA, ip, () => {});
}
function ligarBusca() {
  sock = dgram.createSocket({ type: 'udp4', reuseAddr: true });
  sock.on('message', (m, de) => {
    const r = /^CENA-AQUI 1 (\d+) (.*)$/.exec(m.toString('utf8').trim());
    if (!r) return;
    const novo = !celulares[de.address];
    celulares[de.address] = { ip: de.address, porta: +r[1], nome: r[2] || 'celular', visto: Date.now() };
    if (novo) { atualizar(); if (!estado.conectado) avisar('Achei o celular ' + celulares[de.address].nome + '.'); }
    automatico();
  });
  sock.on('error', () => { /* rede mudou: a busca recomeça no próximo ciclo */ });
  sock.bind(0, () => { try { sock.setBroadcast(true); } catch (e) { /* nada */ } buscar(); });
  setInterval(() => {
    let mudou = false;
    for (const [ip, c] of Object.entries(celulares)) if (Date.now() - c.visto > 8000 && !(estado.conectado && estado.ip === ip)) { delete celulares[ip]; mudou = true; }
    if (mudou) atualizar();
    buscar();
  }, 2000);
}
function automatico() {
  if (!config.automatico || semAutomatico || estado.conectado || estado.conectando) return;
  const lista = Object.values(celulares);
  if (!lista.length) return;
  const u = config.ultimo;
  const escolhido = (u && (lista.find(c => c.ip === u.ip) || lista.find(c => c.nome === u.nome))) || (lista.length === 1 ? lista[0] : null);
  if (escolhido) conectar(escolhido.ip, escolhido.porta);
}

// ---------- janelas ----------
function paginaDoEditor() {
  const junto = path.join(__dirname, 'linear', 'index.html');
  return fs.existsSync(junto) ? junto : path.join(__dirname, '..', 'web', 'index.html');
}
// O Windows não deixa um programa aberto por outro (o instalador, o atalho de quem já estava na bandeja) tomar a frente
// sozinho: a janela ficava atrás das outras, sem foco, e o leitor de tela não falava nada. Por um instante ela fica
// "sempre na frente", pede o foco e volta ao normal.
function mostrar(j) {
  if (!j || j.isDestroyed()) return;
  if (j.isMinimized()) j.restore();
  j.show();
  j.setAlwaysOnTop(true);
  j.moveTop();
  app.focus({ steal: true });
  j.focus();
  j.webContents.focus();
  setTimeout(() => { if (!j.isDestroyed()) { j.setAlwaysOnTop(false); j.focus(); j.webContents.focus(); } }, 700);
}
function protegerNavegacao(j) {
  j.webContents.setWindowOpenHandler(({ url }) => { if (/^https?:/.test(url)) shell.openExternal(url); return { action: 'deny' }; });
  j.webContents.on('will-navigate', (e, url) => { if (!url.startsWith('file:')) { e.preventDefault(); if (/^https?:/.test(url)) shell.openExternal(url); } });
}
function aoFechar(j) {
  j.on('close', e => {
    if (saindo) return;
    e.preventDefault(); j.hide();
    if (!avisouBandeja) {
      avisouBandeja = true;
      new Notification({ title: 'O Linear Video continua ligado', body: 'Ele fica perto do relógio, para a câmera do celular seguir funcionando nas chamadas. Para fechar de vez, use o menu Linear Video, Fechar de vez.' }).show();
    }
  });
}
function menu() {
  return Menu.buildFromTemplate([
    { label: '&Linear Video', submenu: [
      { label: 'Editor de vídeo', accelerator: 'CmdOrCtrl+1', click: () => abrirEditor() },
      { label: 'Conexão com o celular e câmera para chamadas', accelerator: 'CmdOrCtrl+2', click: () => abrirCamera() },
      { label: 'Abrir a pasta dos vídeos prontos', click: () => shell.openPath(pastaVideos()) },
      { type: 'separator' },
      { label: 'Fechar de vez', accelerator: 'CmdOrCtrl+Q', click: sair }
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
function abrirEditor(oculto) {
  if (editor && !editor.isDestroyed()) { if (!oculto) mostrar(editor); return; }
  editor = new BrowserWindow({
    width: 1100, height: 860, show: !oculto, title: 'Linear Video', autoHideMenuBar: true, backgroundColor: '#10131c',
    icon: path.join(__dirname, 'icone.png'),
    webPreferences: { preload: path.join(__dirname, 'estudio', 'android.js'), contextIsolation: false, sandbox: false, nodeIntegration: false, backgroundThrottling: false, spellcheck: false }
  });
  editor.loadFile(paginaDoEditor());
  if (!oculto) editor.once('ready-to-show', () => mostrar(editor));
  editor.on('page-title-updated', e => e.preventDefault());
  protegerNavegacao(editor);
  aoFechar(editor);
  editor.on('closed', () => { editor = null; querPrevia = false; });
}
function abrirCamera() {
  if (janelaCamera && !janelaCamera.isDestroyed()) { mostrar(janelaCamera); return; }
  janelaCamera = new BrowserWindow({
    width: 760, height: 780, title: 'Linear Video: conexão e câmera para chamadas', autoHideMenuBar: true,
    icon: path.join(__dirname, 'icone.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: false, backgroundThrottling: false }
  });
  janelaCamera.loadFile(path.join(__dirname, 'web', 'index.html'));
  janelaCamera.once('ready-to-show', () => mostrar(janelaCamera));
  janelaCamera.on('page-title-updated', e => e.preventDefault());
  protegerNavegacao(janelaCamera);
  janelaCamera.on('closed', () => { janelaCamera = null; });
}
function pastaVideos() { const p = path.join(app.getPath('videos'), 'Linear Video'); fs.mkdirSync(p, { recursive: true }); return p; }
function sair() {
  saindo = true;
  comando('sair');
  cel.desconectar(true);
  const p = ponte;
  setTimeout(() => { try { if (p) p.kill(); } catch (e) { /* já foi */ } app.quit(); }, 600);
}

app.on('second-instance', () => abrirEditor());
app.on('window-all-closed', () => { /* continua na bandeja */ });
// fechar pedido de fora (desligar o Windows, desinstalar): não esconder na bandeja, e desligar a ponte
app.on('before-quit', () => { saindo = true; });
app.on('will-quit', () => { try { if (ponte) ponte.kill(); } catch (e) { /* já foi */ } try { cel.desconectar(true); } catch (e) { /* já foi */ } });

app.whenReady().then(() => {
  Menu.setApplicationMenu(menu());
  abrirEditor(process.argv.includes('--oculto'));
  const icone = nativeImage.createFromPath(path.join(__dirname, 'icone.png')).resize({ width: 16, height: 16 });
  bandeja = new Tray(icone);
  bandeja.setToolTip('Linear Video');
  bandeja.setContextMenu(Menu.buildFromTemplate([
    { label: 'Abrir o editor', click: () => abrirEditor() },
    { label: 'Conexão e câmera para chamadas', click: () => abrirCamera() },
    { type: 'separator' },
    { label: 'Fechar de vez', click: sair }
  ]));
  bandeja.on('click', () => abrirEditor());
  if (app.isPackaged) app.setLoginItemSettings({ openAtLogin: !!config.comWindows, path: process.execPath, args: ['--oculto'] });
  ligarRepasse();
  ligarPonte();
  ligarBusca();
});

// ---------- janela da conexão ----------
ipcMain.handle('tudo', () => tudo());
ipcMain.on('conectar', (e, ip, porta) => conectar(String(ip).trim(), +porta || PORTA));
ipcMain.on('desconectar', () => { desconectar(); avisar('Desconectado do celular.'); });
ipcMain.on('buscar', () => { celulares = {}; atualizar(); buscar(); });
ipcMain.on('religar', () => { ponteErro = ''; reiniciarPonte(); });
ipcMain.on('editor', () => abrirEditor());
ipcMain.on('config', (e, nome, valor) => {
  config[nome] = valor; guardar();
  if (nome === 'tamanho') reiniciarPonte();
  if (nome === 'comWindows' && app.isPackaged) app.setLoginItemSettings({ openAtLogin: !!valor, path: process.execPath, args: ['--oculto'] });
  if (nome === 'automatico' && valor) { semAutomatico = false; automatico(); }
  atualizar();
});
ipcMain.on('sair', () => sair());
ipcMain.handle('versao', () => app.getVersion());

// ---------- editor (estudio/android.js) ----------
function caminhoFfmpeg(nome) {
  const exe = process.platform === 'win32' ? nome + '.exe' : nome;
  const p = recurso(exe);
  return fs.existsSync(p) ? p : nome; // fora do instalador: o do sistema
}
ipcMain.on('pc:inicio', e => {
  e.returnValue = {
    dados: app.getPath('userData'), temp: path.join(app.getPath('temp'), 'linear-video'),
    videos: pastaVideos(), fotos: path.join(app.getPath('pictures'), 'Linear Video'), musica: path.join(app.getPath('music'), 'Linear Video'),
    ffmpeg: caminhoFfmpeg('ffmpeg'), ffprobe: caminhoFfmpeg('ffprobe'),
    versao: app.getVersion(), empacotado: app.isPackaged, plataforma: process.platform,
    celular: { conectado: cel.conectado, nome: estado.nome, versao: cel.versao }
  };
});
ipcMain.on('pc:leitor', e => { e.returnValue = app.accessibilitySupportEnabled; });
ipcMain.on('pc:colar', e => { e.returnValue = clipboard.readText(); });
ipcMain.on('pc:copiar', (e, t) => { clipboard.writeText(String(t)); });
// chamada à câmera do celular que precisa da resposta na hora (a página espera): a janela fica parada até responder
ipcMain.on('pc:celularJa', (e, m, a, padrao) => {
  if (!cel.estudio) { e.returnValue = padrao; return; }
  cel.chamar(m, a, 4000).then(r => { e.returnValue = r === undefined || r === null ? padrao : r; }, () => { e.returnValue = padrao; });
});
ipcMain.handle('pc:celular', (e, m, a) => cel.chamar(m, a, m === '_processar' ? 3600000 : m === 'pararLive' || m === 'comecarLive' || m === '_receber' ? 20000 : 10000));
ipcMain.handle('pc:arquivo', (e, caminho, destino, id) => cel.arquivo(caminho, destino, (feito, total) => mandarEditor('pc:arquivoAndar', id, feito, total)));
ipcMain.on('pc:previa', (e, sim) => { querPrevia = !!sim; });
ipcMain.handle('pc:ultimoQuadro', () => ultimoQuadro ? { jpeg: ultimoQuadro, giro: giroQuadro } : null);
ipcMain.on('pc:conexao', () => abrirCamera());
ipcMain.on('pc:mostrarArquivo', (e, p) => { if (p) shell.showItemInFolder(p); });
ipcMain.on('pc:abrirPasta', (e, p) => { if (p) shell.openPath(p); });
ipcMain.on('pc:abrirLink', (e, url) => { if (/^https?:\/\//.test(url)) shell.openExternal(url); });
ipcMain.handle('pc:escolher', async (e, opcoes) => {
  const j = BrowserWindow.fromWebContents(e.sender);
  const r = await dialog.showOpenDialog(j, opcoes);
  return r.canceled ? [] : r.filePaths;
});
ipcMain.handle('pc:salvarComo', async (e, opcoes) => {
  const j = BrowserWindow.fromWebContents(e.sender);
  const r = await dialog.showSaveDialog(j, opcoes);
  return r.canceled ? '' : r.filePath;
});
ipcMain.on('pc:instalar', (e, exe) => {
  // instalador do electron-builder: /S sem perguntas; --force-run abre o programa de novo no fim
  try {
    spawn(exe, ['/S', '--force-run'], { detached: true, stdio: 'ignore' }).unref();
    setTimeout(sair, 500);
  } catch (x) { mandarEditor('pc:aviso', 'atualizacaoResultado', ['erro', x.message]); }
});
ipcMain.on('pc:conectar', () => { semAutomatico = false; automatico(); if (!estado.conectado) buscar(); });

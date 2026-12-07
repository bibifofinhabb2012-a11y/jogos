// Cena Falada para Windows: o celular (app Cena Falada, tela "Usar o celular como webcam do computador")
// vira a câmera "Cena Falada" do Windows. Este processo acha o celular na rede (UDP), guarda os ajustes
// e comanda a ponte (ponte.exe, C++), que recebe a imagem e entrega à câmera virtual.
const { app, BrowserWindow, ipcMain, Tray, Menu, Notification, nativeImage, shell, powerSaveBlocker } = require('electron');
const path = require('path'), fs = require('fs'), os = require('os'), dgram = require('dgram'), { spawn } = require('child_process');

const PORTA = 47820, PORTA_BUSCA = 47821;
if (!app.requestSingleInstanceLock()) { app.quit(); }
app.setAppUserModelId('br.cenafalada.pc');

let janela = null, bandeja = null, saindo = false, avisouBandeja = false;
let ponte = null, ponteViva = false, ponteErro = '', reiniciando = false;
let celulares = {}; // ip → {ip, porta, nome, visto}
let estado = { conectado: false, conectando: false, nome: '', ip: '', qps: 0, usando: false, pronta: false, largura: 0, altura: 0 };
let semAutomatico = false; // a pessoa desconectou: não reconecta sozinho até ela pedir
let bloqueioEnergia = null;

const arquivoConfig = () => path.join(app.getPath('userData'), 'config.json');
let config = { tamanho: '1280x720', automatico: true, comWindows: false, ultimo: null };
try { config = Object.assign(config, JSON.parse(fs.readFileSync(arquivoConfig(), 'utf8'))); } catch (e) { /* primeira vez */ }
const guardar = () => { try { fs.writeFileSync(arquivoConfig(), JSON.stringify(config)); } catch (e) { /* disco */ } };

const mandar = (canal, dado) => { if (janela && !janela.isDestroyed()) janela.webContents.send(canal, dado); };
const tudo = () => ({ estado, celulares: Object.values(celulares), config, ponteErro, ponteViva });
const atualizar = () => { mandar('tudo', tudo()); if (bandeja) bandeja.setToolTip(textoCurto()); };
function textoCurto() {
  if (!ponteViva) return 'Cena Falada: câmera desligada';
  if (estado.conectado) return 'Cena Falada: conectado ao ' + estado.nome;
  return 'Cena Falada: esperando o celular';
}

// ---------- ponte (C++) ----------
function caminhoPonte() { return app.isPackaged ? path.join(process.resourcesPath, 'ponte.exe') : path.join(__dirname, 'ponte.exe'); }
function ligarPonte() {
  const [w, h] = (config.tamanho || '1280x720').split('x');
  ponteErro = '';
  let p;
  try { p = spawn(caminhoPonte(), [w, h], { windowsHide: true, stdio: ['pipe', 'pipe', 'ignore'] }); }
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
    ponte = null; ponteViva = false;
    estado.conectado = estado.conectando = false; estado.pronta = false;
    if (!saindo && !reiniciando && !ponteErro) ponteErro = 'A ponte da câmera fechou sozinha (código ' + codigo + ').';
    atualizar();
    mandar('aviso', ponteErro || 'Câmera desligada.');
  });
  atualizar();
}
function comando(t) { if (ponte && ponte.stdin.writable) ponte.stdin.write(t + '\n'); }
function evento(linha) {
  let e; try { e = JSON.parse(linha); } catch (x) { return; }
  switch (e.ev) {
    case 'pronta': estado.pronta = true; estado.largura = e.largura; estado.altura = e.altura; atualizar(); break;
    case 'erro': ponteErro = e.texto; atualizar(); mandar('aviso', e.texto); break;
    case 'conectando': estado.conectando = true; estado.ip = e.ip; atualizar(); break;
    case 'conectado':
      estado.conectando = false; estado.conectado = true; estado.nome = e.nome; estado.ip = e.ip;
      config.ultimo = { ip: e.ip, nome: e.nome }; guardar();
      if (!bloqueioEnergia) bloqueioEnergia = powerSaveBlocker.start('prevent-app-suspension');
      atualizar(); mandar('aviso', 'Conectado ao ' + e.nome + '. A câmera Cena Falada já mostra a imagem do celular.');
      if (janela && !janela.isVisible()) new Notification({ title: 'Cena Falada', body: 'Conectado ao ' + e.nome + '.' }).show();
      break;
    case 'caiu':
      estado.conectando = false; const estava = estado.conectado; estado.conectado = false; estado.qps = 0;
      if (bloqueioEnergia !== null) { powerSaveBlocker.stop(bloqueioEnergia); bloqueioEnergia = null; }
      // o celular sumiu da lista até responder de novo
      if (estado.ip) delete celulares[estado.ip];
      atualizar(); mandar('aviso', e.texto + (estava ? ' Vou tentar de novo sozinho quando o celular aparecer.' : ''));
      if (estava && janela && !janela.isVisible()) new Notification({ title: 'Cena Falada', body: 'A conexão com o celular caiu.' }).show();
      break;
    case 'medida':
      estado.qps = e.qps;
      if (e.usando !== estado.usando) { estado.usando = e.usando; mandar('aviso', e.usando ? 'Um programa começou a usar a câmera Cena Falada.' : 'Nenhum programa está usando a câmera Cena Falada agora.'); }
      mandar('tudo', tudo());
      break;
    case 'app':
      if (e.usando !== estado.usando) { estado.usando = e.usando; mandar('aviso', e.usando ? 'Um programa começou a usar a câmera Cena Falada.' : 'Nenhum programa está usando a câmera Cena Falada agora.'); atualizar(); }
      break;
  }
}
function conectar(ip, porta) {
  if (!ponteViva) { mandar('aviso', 'A câmera está desligada. ' + (ponteErro || '')); return; }
  semAutomatico = false;
  estado.conectando = true; estado.ip = ip; atualizar();
  comando('conectar ' + ip + ' ' + (porta || PORTA));
}
function desconectar() {
  semAutomatico = true;
  comando('desconectar');
  estado.conectado = estado.conectando = false; estado.qps = 0; atualizar();
  mandar('aviso', 'Desconectado. A câmera Cena Falada mostra a tela de espera.');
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
    const t = m.toString('utf8');
    const r = /^CENA-AQUI 1 (\d+) (.*)$/.exec(t.trim());
    if (!r) return;
    const novo = !celulares[de.address];
    celulares[de.address] = { ip: de.address, porta: +r[1], nome: r[2] || 'celular', visto: Date.now() };
    if (novo) { atualizar(); mandar('aviso', 'Achei o celular ' + celulares[de.address].nome + '.'); }
    automatico();
  });
  sock.on('error', () => { /* rede mudou: a busca recomeça no próximo ciclo */ });
  sock.bind(0, () => { try { sock.setBroadcast(true); } catch (e) { /* nada */ } buscar(); });
  setInterval(() => {
    // celular que não responde há 8 s some da lista
    let mudou = false;
    for (const [ip, c] of Object.entries(celulares)) if (Date.now() - c.visto > 8000 && !(estado.conectado && estado.ip === ip)) { delete celulares[ip]; mudou = true; }
    if (mudou) atualizar();
    buscar();
  }, 2000);
}
function automatico() {
  if (!config.automatico || semAutomatico || estado.conectado || estado.conectando || !estado.pronta) return;
  const lista = Object.values(celulares);
  if (!lista.length) return;
  const u = config.ultimo;
  const escolhido = (u && (lista.find(c => c.ip === u.ip) || lista.find(c => c.nome === u.nome))) || (lista.length === 1 ? lista[0] : null);
  if (escolhido) conectar(escolhido.ip, escolhido.porta);
}

// ---------- janela e bandeja ----------
function mostrar() {
  if (!janela) return;
  if (janela.isMinimized()) janela.restore();
  janela.show(); janela.focus(); janela.webContents.focus();
}
function criarJanela(oculta) {
  janela = new BrowserWindow({
    width: 760, height: 760, show: !oculta, title: 'Cena Falada', autoHideMenuBar: true,
    icon: path.join(__dirname, 'icone.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: false, backgroundThrottling: false }
  });
  janela.removeMenu();
  janela.loadFile(path.join(__dirname, 'web', 'index.html'));
  janela.on('page-title-updated', e => e.preventDefault());
  janela.on('close', e => {
    if (saindo) return;
    e.preventDefault(); janela.hide();
    if (!avisouBandeja) {
      avisouBandeja = true;
      new Notification({ title: 'O Cena Falada continua ligado', body: 'Ele fica perto do relógio, para a câmera seguir funcionando. Para fechar de vez, use o botão Fechar de vez na janela.' }).show();
    }
  });
  janela.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
  janela.webContents.on('will-navigate', (e, url) => { if (!url.startsWith('file:')) { e.preventDefault(); shell.openExternal(url); } });
}
function sair() {
  saindo = true;
  comando('sair');
  const p = ponte;
  setTimeout(() => { try { if (p) p.kill(); } catch (e) { /* já foi */ } app.quit(); }, 600);
}

app.on('second-instance', () => mostrar());
app.on('window-all-closed', () => { /* continua na bandeja */ });

app.whenReady().then(() => {
  criarJanela(process.argv.includes('--oculto'));
  const icone = nativeImage.createFromPath(path.join(__dirname, 'icone.png')).resize({ width: 16, height: 16 });
  bandeja = new Tray(icone);
  bandeja.setToolTip('Cena Falada');
  bandeja.setContextMenu(Menu.buildFromTemplate([
    { label: 'Abrir o Cena Falada', click: mostrar },
    { type: 'separator' },
    { label: 'Fechar de vez (a câmera para)', click: sair }
  ]));
  bandeja.on('click', mostrar);
  if (app.isPackaged) app.setLoginItemSettings({ openAtLogin: !!config.comWindows, path: process.execPath, args: ['--oculto'] });
  ligarPonte();
  ligarBusca();
});

ipcMain.handle('tudo', () => tudo());
ipcMain.on('conectar', (e, ip, porta) => conectar(String(ip).trim(), +porta || PORTA));
ipcMain.on('desconectar', () => desconectar());
ipcMain.on('buscar', () => { celulares = {}; atualizar(); buscar(); });
ipcMain.on('religar', () => { ponteErro = ''; reiniciarPonte(); });
ipcMain.on('config', (e, nome, valor) => {
  config[nome] = valor; guardar();
  if (nome === 'tamanho') reiniciarPonte();
  if (nome === 'comWindows' && app.isPackaged) app.setLoginItemSettings({ openAtLogin: !!valor, path: process.execPath, args: ['--oculto'] });
  if (nome === 'automatico' && valor) { semAutomatico = false; automatico(); }
  atualizar();
});
ipcMain.on('sair', () => sair());
ipcMain.handle('versao', () => app.getVersion());

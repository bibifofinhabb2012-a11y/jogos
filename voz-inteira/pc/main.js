// Voz Inteira para Windows: a mesma página do app de Android, dentro do Electron.
// Este processo faz o papel do serviço do Android: escuta os recados (ntfy) com a janela fechada,
// toca e mostra a chamada, guarda arquivos e capta o som do computador para compartilhar.
const { app, BrowserWindow, protocol, net, session, ipcMain, Tray, Menu, Notification, clipboard, dialog,
  powerSaveBlocker, desktopCapturer, globalShortcut, nativeImage } = require('electron');
const path = require('path'), fs = require('fs'), { spawn } = require('child_process'), { pathToFileURL } = require('url');

const SERVIDOR = 'https://ntfy.sh/';
const ATALHO_ABRIR = 'CommandOrControl+Alt+Shift+V', ATALHO_ATENDER = 'CommandOrControl+Alt+Shift+A', ATALHO_RECUSAR = 'CommandOrControl+Alt+Shift+R';

protocol.registerSchemesAsPrivileged([{ scheme: 'app', privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true, corsEnabled: true } }]);
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');
if (!app.requestSingleInstanceLock()) { app.quit(); }
app.setAppUserModelId('br.vozinteira.pc');

let janela = null, bandeja = null, saindo = false, pronta = false, avisouBandeja = false;
let avisoChamada = null, fila = [], estado = { meuId: '', contatos: {}, ultimo: '' }, chamador = '', bloqueio = null, captura = null, morreu = '';
const arquivoEstado = () => path.join(app.getPath('userData'), 'escuta.json');
try { estado = Object.assign(estado, JSON.parse(fs.readFileSync(arquivoEstado(), 'utf8'))); } catch (e) { /* primeira vez */ }
const guardarEstado = () => { try { fs.writeFileSync(arquivoEstado(), JSON.stringify(estado)); } catch (e) { /* disco */ } };
const js = codigo => { if (janela && !janela.isDestroyed()) janela.webContents.executeJavaScript(codigo).catch(() => {}); };
const q = t => JSON.stringify(String(t));
const dormir = s => new Promise(r => setTimeout(r, s * 1000));

function mostrar() {
  if (!janela) return;
  if (janela.isMinimized()) janela.restore();
  janela.show();
  janela.setAlwaysOnTop(true, 'screen-saver'); janela.focus(); janela.webContents.focus();
  setTimeout(() => { if (janela) janela.setAlwaysOnTop(false); }, 1500);
}

function criarJanela(oculta) {
  janela = new BrowserWindow({
    width: 900, height: 820, show: !oculta, title: 'Voz Inteira', autoHideMenuBar: true,
    icon: path.join(__dirname, 'icone.png'),
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: false, backgroundThrottling: false }
  });
  janela.removeMenu();
  janela.loadURL('app://voz/index.html');
  janela.on('page-title-updated', e => e.preventDefault());
  janela.on('close', e => {
    if (saindo) return;
    e.preventDefault(); janela.hide();
    if (!avisouBandeja) {
      avisouBandeja = true;
      new Notification({ title: 'O Voz Inteira continua ligado', body: 'Ele fica perto do relógio para as ligações tocarem. Para abrir: Control, Alt, Shift e V.' }).show();
    }
  });
  janela.webContents.on('render-process-gone', (e, d) => {
    morreu = Date.now() + '|' + (d && d.reason || 'motivo desconhecido');
    pronta = false;
    setTimeout(() => { if (janela && !janela.isDestroyed()) janela.loadURL('app://voz/index.html'); }, 1000);
  });
  // links externos abrem no navegador
  janela.webContents.setWindowOpenHandler(({ url }) => { require('electron').shell.openExternal(url); return { action: 'deny' }; });
}

app.on('second-instance', () => mostrar());

app.whenReady().then(() => {
  const raiz = path.join(__dirname, 'web');
  protocol.handle('app', req => {
    let p = decodeURIComponent(new URL(req.url).pathname);
    if (!p || p === '/') p = '/index.html';
    // toques: os do Windows (pasta Media) e o arquivo da pessoa (cópia em userData)
    const w = /^\/som\/windows\/(Ring\d\d\.wav)$/i.exec(p);
    if (w) return net.fetch(pathToFileURL(path.join(pastaSons(), w[1])).toString());
    if (p === '/som/meu') {
      const f = estado.toqueMeu && path.join(app.getPath('userData'), estado.toqueMeu.arquivo);
      if (!f || !fs.existsSync(f)) return new Response('', { status: 404 });
      return net.fetch(pathToFileURL(f).toString());
    }
    const f = path.normalize(path.join(raiz, p));
    if (!f.startsWith(raiz)) return new Response('', { status: 404 });
    return net.fetch(pathToFileURL(f).toString());
  });
  const ses = session.defaultSession;
  ses.setPermissionRequestHandler((wc, perm, ok) => ok(['media', 'display-capture', 'notifications', 'clipboard-read', 'clipboard-sanitized-write'].includes(perm)));
  ses.setPermissionCheckHandler((wc, perm) => ['media', 'display-capture', 'notifications', 'clipboard-read', 'clipboard-sanitized-write'].includes(perm));
  // compartilhar a tela: a tela inteira principal, sem perguntar (o pedido já veio do botão da ligação)
  ses.setDisplayMediaRequestHandler(async (pedido, responder) => {
    try { const fontes = await desktopCapturer.getSources({ types: ['screen'] }); responder(fontes.length ? { video: fontes[0] } : {}); }
    catch (e) { responder({}); }
  });

  const oculta = process.argv.includes('--oculto');
  criarJanela(oculta);

  const icone = nativeImage.createFromPath(path.join(__dirname, 'icone.png')).resize({ width: 16, height: 16 });
  bandeja = new Tray(icone);
  bandeja.setToolTip('Voz Inteira');
  bandeja.setContextMenu(Menu.buildFromTemplate([
    { label: 'Abrir o Voz Inteira', click: mostrar },
    { type: 'separator' },
    { label: 'Fechar de vez (não recebe ligações)', click: sair }
  ]));
  bandeja.on('click', mostrar);
  globalShortcut.register(ATALHO_ABRIR, mostrar);
  if (app.isPackaged) app.setLoginItemSettings({ openAtLogin: true, path: process.execPath, args: ['--oculto'] });
  escutar();
});

function sair() { saindo = true; pararCaptura(); globalShortcut.unregisterAll(); app.quit(); }
app.on('window-all-closed', () => { /* continua na bandeja */ });

// ---------- recados (o papel do serviço Escuta do Android) ----------
async function escutar() {
  let espera = 2;
  for (;;) {
    const id = estado.meuId;
    if (!id) { await dormir(3); continue; }
    try {
      const r = await fetch(SERVIDOR + id + '/json?since=' + (estado.ultimo || '2m'));
      if (!r.ok) throw new Error('erro ' + r.status);
      espera = 2;
      const leitor = r.body.getReader(), dec = new TextDecoder();
      let resto = '', vivo = Date.now();
      // o ntfy manda sinal de vida a cada 45 s; 100 s sem nada é conexão morta
      const vigia = setInterval(() => { if (Date.now() - vivo > 100000 || id !== estado.meuId) leitor.cancel().catch(() => {}); }, 5000);
      try {
        for (;;) {
          const { value, done } = await leitor.read();
          if (done) break;
          vivo = Date.now();
          resto += dec.decode(value, { stream: true });
          let i;
          while ((i = resto.indexOf('\n')) >= 0) {
            const linha = resto.slice(0, i); resto = resto.slice(i + 1);
            if (linha.trim()) await linhaChegou(linha);
          }
        }
      } finally { clearInterval(vigia); }
    } catch (e) { /* sem internet: tenta de novo */ }
    await dormir(espera);
    espera = Math.min(30, espera * 2);
  }
}
async function linhaChegou(linha) {
  let ev; try { ev = JSON.parse(linha); } catch (e) { return; }
  if (ev.event !== 'message') return;
  estado.ultimo = ev.id; guardarEstado();
  const velho = Date.now() / 1000 - ev.time > 120; // ligação que já passou; mensagem do chat vale atrasada
  let corpo = ev.message || '';
  if (ev.attachment && ev.attachment.url) { try { corpo = await (await fetch(ev.attachment.url)).text(); } catch (e) { return; } }
  let env; try { env = JSON.parse(corpo); } catch (e) { return; }
  const doChat = env.tipo === 'msg' || env.tipo === 'msgMinha' || env.tipo === 'recebida';
  if (velho && !doChat) return;
  if (doChat) {
    if (env.tipo !== 'msgMinha' && (!estado.contatos[env.de] || ((estado.regras || {}).bloqueados || []).includes(env.de))) return;
    if (pronta) js('window.sinal && window.sinal(' + q(corpo) + ')'); else fila.push(corpo);
    return;
  }
  const regras = estado.regras || {}, ehContato = !!estado.contatos[env.de];
  // bloqueados não tocam nem deixam pedido; quem não é contato só toca se a pessoa aceitar estranhos
  if ((env.tipo === 'chamada' || env.tipo === 'pedido') && (regras.bloqueados || []).includes(env.de)) return;
  if (env.tipo === 'chamada' && !ehContato && regras.estranhos === false && !pronta) { enviar(env.de, JSON.stringify({ v: 1, tipo: 'recusou', de: estado.meuId, cid: env.cid })); return; }
  if (env.tipo === 'chamada') chamador = estado.contatos[env.de] || 'Alguém fora dos seus contatos';
  if (env.tipo === 'pedido' && !ehContato && !(janela && janela.isVisible() && janela.isFocused())) {
    const aviso = new Notification({ title: 'Pedido de contato', body: 'Alguém te adicionou pelo nome de usuário. Abra o Voz Inteira para ver quem é.' });
    aviso.on('click', mostrar); aviso.show();
  }
  if (pronta) js('window.sinal && window.sinal(' + q(corpo) + ')');
  else fila.push(corpo);
}
async function enviar(topico, texto) {
  try {
    const r = await fetch(SERVIDOR + topico, { method: 'POST', body: texto, headers: { 'Content-Type': 'text/plain; charset=utf-8' } });
    if (r.status === 429) return 'O serviço de recados está recebendo pedidos demais. Espere um minuto.';
    if (r.status >= 400) return 'O serviço de recados respondeu com erro ' + r.status + '.';
    return '';
  } catch (e) { return 'Sem internet ou o serviço de recados não respondeu.'; }
}

// ---------- o que a página pede (o objeto Android do preload) ----------
ipcMain.on('configurar', (e, id, contatos) => {
  let mapa = {}; try { mapa = JSON.parse(contatos || '{}'); } catch (x) { /* nada */ }
  if (id !== estado.meuId) estado.ultimo = '';
  estado.meuId = id; estado.contatos = mapa; guardarEstado();
});
ipcMain.on('regras', (e, json) => { try { estado.regras = JSON.parse(json || '{}'); guardarEstado(); } catch (x) { /* nada */ } });
ipcMain.on('pendentes', e => { pronta = true; e.returnValue = JSON.stringify(fila.splice(0)); });
ipcMain.on('paginaMorreu', e => { e.returnValue = morreu; morreu = ''; });
ipcMain.on('enviar', async (e, id, topico, texto) => { const erro = await enviar(topico, texto); js('window.enviado && window.enviado(' + q(id) + ',' + q(erro) + ')'); });
ipcMain.on('tocar', (e, ligado) => {
  if (ligado) {
    mostrar(); if (janela) janela.flashFrame(true);
    avisoChamada = new Notification({ title: chamador + ' está ligando', body: 'Atender: Control, Alt, Shift e A. Recusar: Control, Alt, Shift e R.', timeoutType: 'never' });
    avisoChamada.on('click', mostrar); avisoChamada.show();
    globalShortcut.register(ATALHO_ATENDER, () => { mostrar(); js('atender()'); });
    globalShortcut.register(ATALHO_RECUSAR, () => js('recusar()'));
  } else {
    if (janela) janela.flashFrame(false);
    if (avisoChamada) { avisoChamada.close(); avisoChamada = null; }
    globalShortcut.unregister(ATALHO_ATENDER); globalShortcut.unregister(ATALHO_RECUSAR);
  }
});
ipcMain.on('emLigacao', (e, ligado, nome) => {
  if (ligado && bloqueio === null) bloqueio = powerSaveBlocker.start('prevent-app-suspension');
  if (!ligado && bloqueio !== null) { powerSaveBlocker.stop(bloqueio); bloqueio = null; }
  if (bandeja) bandeja.setToolTip(ligado ? 'Voz Inteira: em ligação com ' + nome : 'Voz Inteira');
  if (!ligado) pararCaptura();
});
// mensagem do chat que a página já abriu: aviso do Windows se a janela não estiver na frente
const avisosMsg = {};
ipcMain.on('mensagem', (e, contatoId, nome, texto) => {
  if (janela && janela.isVisible() && janela.isFocused()) return;
  if (avisosMsg[contatoId]) { try { avisosMsg[contatoId].close(); } catch (x) { /* nada */ } }
  const aviso = new Notification({ title: 'Mensagem de ' + nome, body: String(texto).slice(0, 300) });
  aviso.on('click', () => { mostrar(); js('window.acaoDoAndroid && window.acaoDoAndroid(' + q(JSON.stringify({ acao: 'conversa', cid: contatoId })) + ')'); });
  aviso.show(); avisosMsg[contatoId] = aviso;
  if (janela && !janela.isFocused()) janela.flashFrame(true);
});
ipcMain.on('limparMensagem', (e, contatoId) => { if (avisosMsg[contatoId]) { try { avisosMsg[contatoId].close(); } catch (x) { /* nada */ } delete avisosMsg[contatoId]; } });
ipcMain.on('versao', e => { e.returnValue = app.getVersion().split('.').slice(0, 2).join('.'); });
ipcMain.on('colar', e => { e.returnValue = clipboard.readText(); });
ipcMain.on('copiar', (e, t) => clipboard.writeText(t));
ipcMain.on('sair', sair);
const pastaSons = () => path.join(process.env.WINDIR || 'C:\\Windows', 'Media');
ipcMain.on('toquesWindows', e => {
  const l = [];
  for (let i = 1; i <= 10; i++) { const n = 'Ring' + String(i).padStart(2, '0'); if (fs.existsSync(path.join(pastaSons(), n + '.wav'))) l.push(n); }
  e.returnValue = JSON.stringify(l);
});
ipcMain.on('toqueMeu', e => {
  const m = estado.toqueMeu;
  e.returnValue = m && fs.existsSync(path.join(app.getPath('userData'), m.arquivo)) ? m.nome : '';
});
ipcMain.on('escolherToque', async () => {
  const r = await dialog.showOpenDialog(janela, { title: 'Escolher o som do toque', defaultPath: app.getPath('music'), properties: ['openFile'],
    filters: [{ name: 'Sons', extensions: ['mp3', 'wav', 'ogg', 'oga', 'opus', 'm4a', 'aac', 'flac', 'webm'] }, { name: 'Todos', extensions: ['*'] }] });
  if (r.canceled || !r.filePaths.length) { js('window.toqueEscolhido && window.toqueEscolhido("", "cancelado")'); return; }
  try {
    const origem = r.filePaths[0];
    if (fs.statSync(origem).size > 30 * 1024 * 1024) throw new Error('arquivo grande demais (mais de 30 MB)');
    const ext = (path.extname(origem) || '.som').toLowerCase();
    if (estado.toqueMeu) { try { fs.unlinkSync(path.join(app.getPath('userData'), estado.toqueMeu.arquivo)); } catch (x) { /* já foi */ } }
    const arquivo = 'toque-meu' + ext;
    fs.copyFileSync(origem, path.join(app.getPath('userData'), arquivo));
    estado.toqueMeu = { arquivo, nome: path.basename(origem, path.extname(origem)) };
    guardarEstado();
    js('window.toqueEscolhido && window.toqueEscolhido(' + q(estado.toqueMeu.nome) + ', "")');
  } catch (x) { js('window.toqueEscolhido && window.toqueEscolhido("", ' + q('Não consegui usar esse arquivo: ' + x.message) + ')'); }
});
ipcMain.on('guardarArquivo', async (e, nome, texto) => {
  const r = await dialog.showSaveDialog(janela, { title: 'Guardar a cópia de segurança', defaultPath: path.join(app.getPath('documents'), nome), filters: [{ name: 'Texto', extensions: ['txt'] }] });
  if (r.canceled || !r.filePath) { js('window.arquivoGuardado && window.arquivoGuardado("cancelado")'); return; }
  try { fs.writeFileSync(r.filePath, texto, 'utf8'); js('window.arquivoGuardado && window.arquivoGuardado("")'); }
  catch (x) { js('window.arquivoGuardado && window.arquivoGuardado(' + q('Não consegui gravar o arquivo: ' + x.message) + ')'); }
});
ipcMain.on('abrirArquivo', async () => {
  const r = await dialog.showOpenDialog(janela, { title: 'Abrir a cópia de segurança', defaultPath: app.getPath('documents'), properties: ['openFile'], filters: [{ name: 'Texto', extensions: ['txt'] }, { name: 'Todos', extensions: ['*'] }] });
  if (r.canceled || !r.filePaths.length) { js('window.arquivoAberto && window.arquivoAberto("", "cancelado")'); return; }
  try {
    if (fs.statSync(r.filePaths[0]).size > 512 * 1024) throw new Error('arquivo grande demais para ser uma cópia');
    js('window.arquivoAberto && window.arquivoAberto(' + q(fs.readFileSync(r.filePaths[0], 'utf8')) + ', "")');
  } catch (x) { js('window.arquivoAberto && window.arquivoAberto("", ' + q('Não consegui ler o arquivo: ' + x.message) + ')'); }
});

// ---------- som do computador (tudo menos o próprio Voz Inteira) ----------
// captura.exe usa a captura por programa do Windows (Windows 11 e Windows 10 mais novos) excluindo
// este processo e os filhos dele: entra o NVDA, a música, o vídeo; não entra a voz da ligação.
const exeCaptura = () => app.isPackaged ? path.join(process.resourcesPath, 'captura.exe') : path.join(__dirname, 'captura.exe');
const PEDACO = 48000 * 4 * 0.04; // 40 ms, 48 kHz, estéreo, 16 bits
function pararCaptura() { if (captura) { try { captura.kill(); } catch (e) { /* já foi */ } captura = null; } }
ipcMain.on('compartilharSom', () => {
  pararCaptura();
  if (!fs.existsSync(exeCaptura())) { js('window.partilhaResposta(' + q('Falta o programa de captura de som.') + ')'); return; }
  const p = spawn(exeCaptura(), [String(process.pid)], { windowsHide: true });
  captura = p;
  let respondeu = false, guardado = Buffer.alloc(0), erroTexto = '';
  const responder = erro => { if (respondeu) return; respondeu = true; js('window.partilhaResposta(' + q(erro) + ')'); };
  p.stderr.on('data', d => {
    const t = d.toString('utf8');
    if (/^OK/m.test(t)) responder('');
    const m = /ERRO: (.*)/.exec(t); if (m) erroTexto = m[1].trim();
  });
  p.stdout.on('data', d => {
    guardado = Buffer.concat([guardado, d]);
    while (guardado.length >= PEDACO) {
      const pedaco = guardado.subarray(0, PEDACO); guardado = guardado.subarray(PEDACO);
      if (janela && !janela.isDestroyed()) janela.webContents.send('partilha', pedaco.toString('base64'));
    }
  });
  p.on('exit', () => {
    if (captura === p) captura = null;
    if (!respondeu) responder(erroTexto || 'O Windows não deixou captar o som.');
    else if (!saindo) js('window.partilhaAcabou && window.partilhaAcabou(' + q(erroTexto || 'a captura de som fechou') + ')');
  });
  p.on('error', x => responder('Não consegui abrir a captura de som: ' + x.message));
  setTimeout(() => responder(erroTexto || ''), 4000);
});
ipcMain.on('pararPartilha', pararCaptura);

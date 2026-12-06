// O mesmo "objeto Android" que a página usa no celular, feito para o Windows.
const { contextBridge, ipcRenderer } = require('electron');

let porta = null, toque = null;
ipcRenderer.on('partilha', (e, b64) => { if (porta) porta.postMessage(b64); });

// toque de chamada: o escolhido em Configurações (CFG.toquePc): 'voz' (feito aqui), 'Ring01'... (do Windows) ou 'meu' (arquivo)
function pararToque() {
  if (!toque) return;
  if (toque.vez) clearInterval(toque.vez);
  if (toque.ctx) { try { toque.ctx.close(); } catch (e) { /* nada */ } }
  if (toque.audio) { toque.audio.onerror = null; toque.audio.pause(); toque.audio.src = ''; }
  toque = null;
}
function escolhaSalva() { try { return JSON.parse(localStorage.getItem('voz.config') || '{}').toquePc || 'voz'; } catch (e) { return 'voz'; } }
function tocarToque(ligar, escolha) {
  pararToque();
  if (!ligar) return;
  escolha = escolha || escolhaSalva();
  if (escolha !== 'voz') {
    const url = escolha === 'meu' ? 'app://voz/som/meu?' + Date.now() : 'app://voz/som/windows/' + escolha + '.wav';
    const a = new Audio(url);
    a.loop = true;
    toque = { audio: a };
    // arquivo sumido ou que não toca: volta para o toque do Voz Inteira
    a.onerror = () => { if (toque && toque.audio === a) { pararToque(); toqueDoApp(); } };
    a.play().catch(() => { if (a.onerror) a.onerror(); });
    return;
  }
  toqueDoApp();
}
function toqueDoApp() {
  const ctx = new AudioContext();
  const tocar = () => {
    const t = ctx.currentTime;
    for (const ini of [0, 0.6]) for (const f of [440, 480]) {
      const o = ctx.createOscillator(), g = ctx.createGain();
      o.frequency.value = f;
      g.gain.setValueAtTime(0, t + ini); g.gain.linearRampToValueAtTime(0.12, t + ini + 0.02);
      g.gain.setValueAtTime(0.12, t + ini + 0.4); g.gain.linearRampToValueAtTime(0, t + ini + 0.45);
      o.connect(g).connect(ctx.destination); o.start(t + ini); o.stop(t + ini + 0.5);
    }
  };
  tocar();
  toque = { ctx, vez: setInterval(tocar, 3000) };
}

contextBridge.exposeInMainWorld('Android', {
  plataforma: () => 'pc',
  versao: () => ipcRenderer.sendSync('versao'),
  configurar: (id, contatos) => ipcRenderer.send('configurar', id, contatos),
  regras: json => ipcRenderer.send('regras', json),
  pendentes: () => ipcRenderer.sendSync('pendentes'),
  acaoInicial: () => '',
  paginaMorreu: () => ipcRenderer.sendSync('paginaMorreu'),
  enviar: (id, topico, texto) => ipcRenderer.send('enviar', id, topico, texto),
  tocar: ligado => { tocarToque(ligado); ipcRenderer.send('tocar', ligado); },
  ouvirToque: (ligar, escolha) => tocarToque(ligar, escolha),
  toquesWindows: () => ipcRenderer.sendSync('toquesWindows'),
  toqueMeu: () => ipcRenderer.sendSync('toqueMeu'),
  escolherToque: () => ipcRenderer.send('escolherToque'),
  emLigacao: (ligado, nome) => ipcRenderer.send('emLigacao', ligado, nome),
  modoAudio: () => {}, altoFalante: () => {}, microfone: () => {},
  temFoneBluetooth: () => false, correcoesDeAudio: () => 0,
  bateria: () => -1, bateriaLivre: () => true, liberarBateria: () => {},
  temMicrofone: () => true, pedirMicrofone: () => {},
  colar: () => ipcRenderer.sendSync('colar'),
  copiar: texto => ipcRenderer.send('copiar', texto),
  compartilhar: texto => ipcRenderer.send('copiar', texto),
  mandarTexto: (assunto, texto) => ipcRenderer.send('copiar', texto),
  manterTela: () => {},
  guardarArquivo: (nome, texto) => ipcRenderer.send('guardarArquivo', nome, texto),
  abrirArquivo: () => ipcRenderer.send('abrirArquivo'),
  partilhaPossivel: () => true,
  compartilharSom: () => {
    const c = new MessageChannel();
    porta = c.port1;
    window.postMessage('partilha', '*', [c.port2]);
    ipcRenderer.send('compartilharSom');
  },
  pararPartilha: () => { ipcRenderer.send('pararPartilha'); if (porta) { porta.close(); porta = null; } },
  notificarMensagem: (id, nome, texto) => ipcRenderer.send('mensagem', id, nome, texto),
  limparAvisoMensagem: id => ipcRenderer.send('limparMensagem', id),
  sair: () => ipcRenderer.send('sair')
});

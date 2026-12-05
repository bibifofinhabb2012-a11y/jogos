// O mesmo "objeto Android" que a página usa no celular, feito para o Windows.
const { contextBridge, ipcRenderer } = require('electron');

let porta = null, toque = null;
ipcRenderer.on('partilha', (e, b64) => { if (porta) porta.postMessage(b64); });

// toque de chamada: duas notas juntas, duas vezes, a cada 3 segundos
function tocarToque(ligar) {
  if (toque) { clearInterval(toque.vez); try { toque.ctx.close(); } catch (e) { /* nada */ } toque = null; }
  if (!ligar) return;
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
  configurar: (id, contatos) => ipcRenderer.send('configurar', id, contatos),
  pendentes: () => ipcRenderer.sendSync('pendentes'),
  acaoInicial: () => '',
  paginaMorreu: () => ipcRenderer.sendSync('paginaMorreu'),
  enviar: (id, topico, texto) => ipcRenderer.send('enviar', id, topico, texto),
  tocar: ligado => { tocarToque(ligado); ipcRenderer.send('tocar', ligado); },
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
  sair: () => ipcRenderer.send('sair')
});

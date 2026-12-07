// O mesmo "objeto Android" que a página usa no celular, feito para o Windows.
const { contextBridge, ipcRenderer } = require('electron');

let tocando = null;
function pararFala() { if (tocando) { tocando.pause(); tocando.src = ''; tocando = null; } }

contextBridge.exposeInMainWorld('Android', {
  plataforma: () => 'pc',
  vozPronta: () => ipcRenderer.sendSync('vozPronta'),
  vozes: () => ipcRenderer.sendSync('vozes'),
  sintetizar: (id, texto, voz, vel, tom) => { ipcRenderer.send('sintetizar', String(id), String(texto), String(voz || ''), +vel || 1, +tom || 1); return true; },
  nvda: (id, texto) => { ipcRenderer.send('nvda', String(id), String(texto)); return true; },
  // testar a voz: gera a frase e toca aqui mesmo
  falar: (texto, voz, vel, tom) => {
    pararFala();
    ipcRenderer.invoke('falar', String(texto), String(voz || ''), +vel || 1, +tom || 1)
      .then(b64 => { pararFala(); tocando = new Audio('data:audio/wav;base64,' + b64); tocando.play().catch(() => {}); })
      .catch(() => {});
  },
  pararFala,
  gemini: (id, chave, modelo, voz, estilo, texto) => { ipcRenderer.send('gemini', String(id), String(chave), String(modelo), String(voz), String(estilo || ''), String(texto)); },
  colar: () => ipcRenderer.sendSync('colar'),
  podeSalvar: () => true,
  pedirArmazenamento: () => {},
  exportarComecar: (nome, formato, taxa, canais) => ipcRenderer.sendSync('exportarComecar', String(nome), String(formato), +taxa, +canais),
  exportarBloco: b64 => ipcRenderer.sendSync('exportarBloco', b64),
  exportarTerminar: () => ipcRenderer.invoke('exportarTerminar'),
  exportarCancelar: () => ipcRenderer.sendSync('exportarCancelar'),
  abrirExportado: () => ipcRenderer.sendSync('abrirExportado'),
  compartilharExportado: () => ipcRenderer.sendSync('mostrarExportado'),
  manterTela: sim => ipcRenderer.sendSync('manterTela', !!sim)
});

// Ponte entre a janela e o processo principal.
const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('cena', {
  tudo: () => ipcRenderer.invoke('tudo'),
  versao: () => ipcRenderer.invoke('versao'),
  conectar: (ip, porta) => ipcRenderer.send('conectar', ip, porta),
  desconectar: () => ipcRenderer.send('desconectar'),
  buscar: () => ipcRenderer.send('buscar'),
  religar: () => ipcRenderer.send('religar'),
  config: (nome, valor) => ipcRenderer.send('config', nome, valor),
  sair: () => ipcRenderer.send('sair'),
  editor: () => ipcRenderer.send('editor'),
  aoMudar: f => ipcRenderer.on('tudo', (e, d) => f(d)),
  aoAvisar: f => ipcRenderer.on('aviso', (e, t) => f(t))
});

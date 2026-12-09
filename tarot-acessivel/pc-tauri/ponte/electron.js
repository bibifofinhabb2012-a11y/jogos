// O pedaço do Electron que a ponte usa (ipcRenderer), agora falando com o Rust.
const { sinc, assinc } = require('./canal');
const ouvintes = {};
// o Rust manda eventos (o celular pelo Wi-Fi) chamando esta função com webview.eval
window.__pcEvento = (canal, ...a) => (ouvintes[canal] || []).forEach((f) => { try { f({}, ...a); } catch (e) { console.error(canal, e); } });
const ipcRenderer = {
  sendSync: (c, ...a) => sinc('ipc', { c, a }),
  // em ordem e sem esperar resposta: as linhas para o celular não podem trocar de lugar
  send: (c, ...a) => { try { sinc('ipc', { c, a }); } catch (e) { console.error(c, e); } },
  invoke: (c, ...a) => assinc('ipc', { c, a }),
  on: (c, f) => { (ouvintes[c] = ouvintes[c] || []).push(f); }
};
module.exports = { ipcRenderer };

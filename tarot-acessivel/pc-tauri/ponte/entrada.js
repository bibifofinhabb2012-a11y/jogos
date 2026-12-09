// A ponte do Ânima para Windows na versão Tauri: o mesmo pc/ponte/android.js do Electron, com electron, fs, crypto,
// adm-zip e rede trocados pelos arquivos desta pasta (veja construir.mjs). Roda antes da página, como o preload.
if (window.top === window && /^anima/.test(location.hostname || location.host) && !window.Android) {
  require('../../pc/ponte/android.js');
  const { ipcRenderer } = require('./electron');
  // Os atalhos do menu. No WebView2 as teclas vão para a página (os atalhos do navegador estão desligados),
  // então quem atende é aqui; o menu da janela só mostra as teclas.
  const ATALHOS = {
    'a:Home': 'inicio', 'a:ArrowLeft': 'voltar',
    'c:KeyN': 'nova', 'c:KeyB': 'baralhos', 'c:KeyL': 'remoto', 'cs:KeyS': 'sincronizar',
    'c:KeyE': 'embaralhar', 'c:KeyK': 'cortar', 'c:KeyT': 'travar', 'c:Enter': 'tirar', 'c:NumpadEnter': 'tirar',
    'c:KeyM': 'ouvirMesa', 'c:KeyR': 'repetir'
  };
  const JANELA = {
    'c:KeyQ': () => ipcRenderer.send('pc:fechar'),
    'c:Equal': () => ipcRenderer.send('pc:zoom', 0.1), 'c:NumpadAdd': () => ipcRenderer.send('pc:zoom', 0.1), 'cs:Equal': () => ipcRenderer.send('pc:zoom', 0.1),
    'c:Minus': () => ipcRenderer.send('pc:zoom', -0.1), 'c:NumpadSubtract': () => ipcRenderer.send('pc:zoom', -0.1),
    'c:Digit0': () => ipcRenderer.send('pc:zoom', 0), 'c:Numpad0': () => ipcRenderer.send('pc:zoom', 0),
    ':F11': () => ipcRenderer.send('pc:telaCheia'), 'cs:KeyR': () => location.reload()
  };
  window.addEventListener('keydown', (e) => {
    if (e.repeat && !/Equal|Minus|Add|Subtract/.test(e.code)) return;
    const k = (e.ctrlKey ? 'c' : '') + (e.altKey ? 'a' : '') + (e.shiftKey ? 's' : '') + ':' + e.code;
    const acao = ATALHOS[k], f = JANELA[k];
    if (!acao && !f) return;
    e.preventDefault(); e.stopPropagation();
    if (f) f(); else if (window.__menu) window.__menu(acao);
  }, true);
}

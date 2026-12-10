// A ponte window.Orfeu da página no Windows (no Android ela é Java). O som toca aqui, na janela;
// o microfone e os arquivos de áudio também são lidos aqui e vão para o main.js já em 24 kHz.
'use strict';
const { ipcRenderer } = require('electron');

const TAXA = 24000;
const volta = (id, ok, dado) => window.orfeuVolta && window.orfeuVolta(id, ok, dado);

// ---------------------------------------------------------------- tocar
let ctx = null, proximo = 0;
function tocar(pcm, taxa) {
  if (!ctx || ctx.state === 'closed') { ctx = new AudioContext(); proximo = 0; }
  const x = pcm instanceof Float32Array ? pcm : Float32Array.from(pcm);
  if (!x.length) return;
  const b = ctx.createBuffer(1, x.length, taxa);
  b.copyToChannel(x, 0);
  const s = ctx.createBufferSource();
  s.buffer = b;
  s.connect(ctx.destination);
  proximo = Math.max(proximo, ctx.currentTime + 0.05);
  s.start(proximo);
  proximo += b.duration;
}
function pararSom() { if (ctx) { try { ctx.close(); } catch (e) { /* nada */ } ctx = null; } }
ipcRenderer.on('som', (e, pcm, taxa) => tocar(pcm, taxa));
ipcRenderer.on('pararSom', pararSom);

// ---------------------------------------------------------------- gravar
let grava = null;
async function gravarComecar() {
  if (grava) gravarFim();
  const fluxo = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false, channelCount: 1 } });
  const c = new AudioContext({ sampleRate: TAXA });
  const fonte = c.createMediaStreamSource(fluxo);
  const proc = c.createScriptProcessor(4096, 1, 1);
  const g = { fluxo, c, proc, pedacos: [], n: 0, nivel: 0, inicio: Date.now() };
  proc.onaudioprocess = (ev) => {
    const d = ev.inputBuffer.getChannelData(0);
    g.pedacos.push(Float32Array.from(d)); g.n += d.length;
    let s = 0;
    for (let i = 0; i < d.length; i++) s += d[i] * d[i];
    g.nivel = Math.sqrt(s / d.length);
  };
  fonte.connect(proc);
  proc.connect(c.destination);
  grava = g;
}
function gravarFim() {
  const g = grava;
  grava = null;
  if (!g) throw new Error('não estava gravando');
  g.proc.disconnect();
  g.fluxo.getTracks().forEach((t) => t.stop());
  const taxa = g.c.sampleRate;
  g.c.close();
  const y = new Float32Array(g.n);
  let o = 0;
  for (const p of g.pedacos) { y.set(p, o); o += p.length; }
  return { pcm: y, taxa };
}

// ---------------------------------------------------------------- abrir áudio (qualquer formato que o Chromium toca)
async function abrirAudio() {
  let bytes;
  try { bytes = await ipcRenderer.invoke('escolherAudio'); }
  catch (e) { throw new Error(String(e.message).replace(/^.*Error: /, '')); }
  if (!bytes) throw new Error('nenhum arquivo escolhido');
  const tmp = new AudioContext();
  let som;
  try { som = await tmp.decodeAudioData(bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength)); }
  catch (e) { throw new Error('não consegui tirar o som deste arquivo. Tente MP4, MOV, MKV, WebM ou um áudio'); }
  finally { tmp.close(); }
  const off = new OfflineAudioContext(1, Math.ceil(som.duration * TAXA), TAXA);
  const s = off.createBufferSource();
  s.buffer = som;
  s.connect(off.destination);
  s.start();
  const r = await off.startRendering();
  return { pcm: r.getChannelData(0), taxa: TAXA };
}

const LOCAIS = {
  async gravarComecar(id) { await gravarComecar(); volta(id, true, null); },
  async treinoGravar(id) { await gravarComecar(); volta(id, true, null); },
  gravarNivel(id) { volta(id, true, { nivel: grava ? grava.nivel : 0, segundos: grava ? (Date.now() - grava.inicio) / 1000 : 0 }); },
  async gravarParar(id, acao, args) { const a = gravarFim(); ipcRenderer.send('pedirAudio', id, acao, args, a.pcm, a.taxa); },
  async treinoParar(id, acao, args) { const a = gravarFim(); ipcRenderer.send('pedirAudio', id, acao, args, a.pcm, a.taxa); },
  async abrirAudio(id, acao, args) { const a = await abrirAudio(); ipcRenderer.send('pedirAudio', id, acao, args, a.pcm, a.taxa); },
  ouvir(id, acao, args) { pararSom(); ipcRenderer.send('pedir', id, acao, args); },
  ouvirAmostra(id, acao, args) { pararSom(); ipcRenderer.send('pedir', id, acao, args); },
  treinoOuvir(id, acao, args) { pararSom(); ipcRenderer.send('pedir', id, acao, args); },
  parar(id, acao, args) { pararSom(); ipcRenderer.send('pedir', id, acao, args); },
};

window.Orfeu = {
  plataforma: () => 'windows',
  pedir(id, acao, args) {
    const f = LOCAIS[acao];
    if (!f) { ipcRenderer.send('pedir', id, acao, args); return; }
    Promise.resolve().then(() => f(id, acao, args)).catch((e) => {
      const m = (e && e.name === 'NotAllowedError') ? 'o Windows não deixou usar o microfone: confira em Configurações, Privacidade, Microfone' : ((e && e.message) || String(e));
      volta(id, false, m);
    });
  },
};

ipcRenderer.on('volta', (e, id, ok, dado) => volta(id, ok, dado));
ipcRenderer.on('evento', (e, tipo, dado) => window.orfeuEvento && window.orfeuEvento(tipo, dado));

// Esc volta uma tela (como o botão voltar do Android)
window.addEventListener('keydown', (e) => {
  if (e.key === 'Escape' && window.orfeuVoltar) { e.preventDefault(); window.orfeuVoltar(); }
});

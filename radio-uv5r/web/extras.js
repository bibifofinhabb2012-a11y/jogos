// Telas de ajustes, rádio virtual e escuta. Usa o que app.js define (dados, falar, mostrar, carregar).
'use strict';

// ---------------------------------------------------------------- ajustes
function montarAjustes() {
  const caixa = $('lista-ajustes');
  caixa.textContent = '';
  const grupos = {};
  for (const a of Ajustes.lista) (grupos[a.grupo] = grupos[a.grupo] || []).push(a);
  for (const [nome, itens] of Object.entries(grupos)) {
    const h = document.createElement('h2');
    h.textContent = nome;
    caixa.appendChild(h);
    for (const a of itens) {
      const rotulo = document.createElement('label');
      rotulo.textContent = a.rotulo;
      rotulo.htmlFor = 'aj-' + a.id;
      const campo = document.createElement(a.texto ? 'input' : 'select');
      campo.id = 'aj-' + a.id;
      if (a.texto) {
        campo.maxLength = a.max;
        campo.autocomplete = 'off';
        campo.value = a.ler(dados);
      } else {
        Ajustes.opcoes(dados, a).forEach((o, i) => campo.add(new Option(o, i)));
        if (a.ler(dados) === null) campo.add(new Option('Desconhecido, não mexer', -1));
        campo.value = a.ler(dados) === null ? -1 : a.ler(dados);
      }
      campo.addEventListener('change', () => {
        try {
          if (a.texto) { a.por(dados, campo.value); campo.value = a.ler(dados); }
          else if (campo.value !== '-1') a.por(dados, Number(campo.value));
        } catch (e) { falar(e.message); campo.value = a.ler(dados); }
      });
      caixa.append(rotulo, campo);
    }
  }
}
$('bt-ajustes').addEventListener('click', () => { montarAjustes(); mostrar('ajustes'); });
$('bt-voltar-ajustes').addEventListener('click', () => { listar(); mostrar('radio', $('bt-ajustes')); });

// ---------------------------------------------------------------- rádio virtual
const virtual = Virtual.criar(() => dados);
let som = null;
function bipar() {
  if (!virtual.bipe()) return;
  try {
    som = som || new AudioContext();
    const o = som.createOscillator(), g = som.createGain();
    o.frequency.value = 1200; g.gain.value = 0.08;
    o.connect(g).connect(som.destination);
    o.start(); o.stop(som.currentTime + 0.05);
  } catch (e) { /* sem áudio, segue mudo */ }
}
function apertar(t) { bipar(); falar(virtual.tecla(t)); }
for (const b of document.querySelectorAll('#teclado button')) b.addEventListener('click', () => apertar(b.dataset.tecla));
$('teclado').addEventListener('keydown', (e) => {
  if (e.ctrlKey || e.altKey || e.metaKey) return;
  const mapa = { ArrowUp: 'cima', ArrowDown: 'baixo', Escape: 'exit', '#': 'potencia' };
  // Enter num botão já clica nele; só vira MENU no teclado em si
  const t = /^\d$/.test(e.key) ? e.key : e.key === 'Enter' && e.target.id === 'teclado' ? 'menu' : mapa[e.key];
  if (!t) return;
  e.preventDefault();
  apertar(t);
});
$('bt-virtual').addEventListener('click', () => { virtual.reiniciar(); mostrar('virtual', $('teclado')); falar(virtual.visor()); });
$('bt-voltar-virtual').addEventListener('click', () => { listar(); mostrar('radio', $('bt-virtual')); });
$('bt-demo').addEventListener('click', () => {
  carregar(Ajustes.demonstracao());
  falar('Rádio de demonstração aberto, sem aparelho. Nada aqui é gravado.');
});

// ---------------------------------------------------------------- ouvir pela entrada de áudio
let escuta = null;
function parar() {
  if (!escuta) return;
  escuta.fluxo.getTracks().forEach((t) => t.stop());
  escuta.som.srcObject = null;
  escuta = null;
  $('bt-escutar').textContent = 'Começar a ouvir';
}
async function listarEntradas(atual) {
  const todas = (await navigator.mediaDevices.enumerateDevices()).filter((x) => x.kind === 'audioinput');
  const s = $('entrada');
  s.textContent = '';
  todas.forEach((x, i) => s.add(new Option(x.label || 'Entrada ' + (i + 1), x.deviceId)));
  if (atual) s.value = atual;
}
async function ouvir() {
  const id = $('entrada').value;
  parar();
  try {
    const fluxo = await navigator.mediaDevices.getUserMedia({ audio: { deviceId: id ? { exact: id } : undefined, echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
    const audio = new Audio();
    audio.srcObject = fluxo;
    await audio.play();
    escuta = { fluxo, som: audio };
    $('bt-escutar').textContent = 'Parar de ouvir';
    const usada = fluxo.getAudioTracks()[0];
    await listarEntradas(usada.getSettings().deviceId);
    falar('Ouvindo pela entrada: ' + (usada.label || 'padrão') + '.');
  } catch (e) { falar('Não consegui abrir a entrada de áudio. Motivo provável: permissão negada no navegador ou nenhuma entrada ligada. ' + e.message); }
}
if (!window.Cabo && navigator.mediaDevices) $('bt-ouvir').hidden = false;
$('bt-ouvir').addEventListener('click', () => { listarEntradas().catch(() => {}); mostrar('ouvir'); });
$('bt-escutar').addEventListener('click', () => { if (escuta) { parar(); falar('Parei.'); } else ouvir(); });
$('entrada').addEventListener('change', () => { if (escuta) ouvir(); });
$('bt-voltar-ouvir').addEventListener('click', () => { parar(); mostrar('inicio', $('bt-ouvir')); });

// Versão 1.16: economia de bateria e tela mais limpa para quem enxerga.

// ---------------------------------------------------------------- Explicações num botão
// Com o TalkBack ligado, tudo continua na tela, como sempre. Sem ele (quem enxerga), cada texto de explicação
// (classe "explica") fica guardado num botão "Explicação", que abre e fecha.
let leitorAtivo = true;
try { leitorAtivo = A.leitorDeTela ? !!A.leitorDeTela() : true; } catch (e) { leitorAtivo = true; }

function telaEnxuta() {
  const modo = CFG.explicacoes || 'auto';
  return modo === 'esconder' || (modo === 'auto' && !leitorAtivo);
}
function aplicarExplicacoes() { document.body.classList.toggle('enxuto', telaEnxuta()); }

document.querySelectorAll('.explica').forEach((p, i) => {
  if (!p.id) p.id = 'explica-' + i;
  const b = document.createElement('button');
  b.type = 'button';
  b.className = 'b-explica';
  b.textContent = 'Explicação';
  b.setAttribute('aria-expanded', 'false');
  b.setAttribute('aria-controls', p.id);
  b.onclick = () => {
    const abrir = !p.classList.contains('aberta');
    p.classList.toggle('aberta', abrir);
    b.setAttribute('aria-expanded', String(abrir));
  };
  p.parentNode.insertBefore(b, p);
});
// ao trocar de tela, as explicações abertas fecham de novo
const irAntesEconomia = ir;
ir = function (...args) {
  document.querySelectorAll('.explica.aberta').forEach((p) => p.classList.remove('aberta'));
  document.querySelectorAll('button.b-explica').forEach((b) => b.setAttribute('aria-expanded', 'false'));
  return irAntesEconomia.apply(this, args);
};

window.leitorMudou = (ligado) => { leitorAtivo = !!ligado; aplicarExplicacoes(); };

const prepararAparenciaAntesEconomia = PREPARAR.aparencia;
PREPARAR.aparencia = () => { if (prepararAparenciaAntesEconomia) prepararAparenciaAntesEconomia(); $('ap-explicacoes').value = CFG.explicacoes || 'auto'; };
$('ap-explicacoes').onchange = () => {
  CFG.explicacoes = $('ap-explicacoes').value; salvarCfg(); aplicarExplicacoes();
  falar(telaEnxuta() ? 'As explicações ficam no botão Explicação.' : 'As explicações aparecem na tela.');
};

// ---------------------------------------------------------------- Economia de bateria
// Liga sozinha. Tela a 60 quadros por segundo (o Android decide se dá), nada se mexendo sem parar na tela,
// vídeo da chamada mais leve (chamada.js) e o monte desenhado no máximo 60 vezes por segundo (anima.js).
if (CFG.economia == null) { CFG.economia = true; salvarCfg(); }
function aplicarEconomia() {
  const sim = CFG.economia !== false;
  document.body.classList.toggle('economia', sim);
  if (A.telaEconomica) A.telaEconomica(sim);
}
const prepararAjustesAntesEconomia = PREPARAR.ajustes;
PREPARAR.ajustes = () => { if (prepararAjustesAntesEconomia) prepararAjustesAntesEconomia(); $('cf-economia').checked = CFG.economia !== false; };
$('cf-economia').onchange = () => { CFG.economia = $('cf-economia').checked; salvarCfg(); aplicarEconomia(); };

// O motor de som do app fica ligado enquanto houver som; 20 segundos depois do último, dorme.
// Ligado em silêncio, ele mantém a saída de som do celular aberta e gasta bateria. Acorda sozinho no próximo som.
let sonoDoAudio = 0;
function agendarSonoDoAudio() {
  clearTimeout(sonoDoAudio);
  sonoDoAudio = setTimeout(() => { if (audio && audio.state === 'running') audio.suspend().catch(() => {}); }, 20000);
}
const ctxAudioAntesEconomia = ctxAudio;
ctxAudio = function () {
  const ac = ctxAudioAntesEconomia();
  if (ac) agendarSonoDoAudio();
  return ac;
};
window.agendarSonoDoAudio = agendarSonoDoAudio;

// Na mesa, o sensor só fica ligado enquanto falta carta; com a tiragem completa, desliga (e religa ao desfazer).
const aoAtualizarMesaAntesEconomia = window.aoAtualizarMesa;
window.aoAtualizarMesa = (l) => {
  if (aoAtualizarMesaAntesEconomia) aoAtualizarMesaAntesEconomia(l);
  if (telaAtual !== 'mesa' || mesaSoLeitura) return;
  const falta = l.cartas.indexOf(null) >= 0;
  if (!falta && sensorLigado) pararSensor();
  else if (falta && !sensorLigado && baralhoDoMonte && CFG.gestos !== false && CFG.gestoTirar !== 'nenhum' && A.temAcelerometro()) ligarSensor('mesa');
};

aplicarExplicacoes();
aplicarEconomia();

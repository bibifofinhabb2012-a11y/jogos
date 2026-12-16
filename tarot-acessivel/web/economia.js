// Versão 1.16: economia de bateria e tela mais limpa para quem enxerga.

// ---------------------------------------------------------------- Explicações num botão
// Com o TalkBack ligado, tudo continua na tela, como sempre. Sem ele (quem enxerga), os textos de explicação
// (classe "explica") ficam escondidos, e cada tela tem um só botão "Ajuda desta tela" ao lado do título (1.27; até a 1.26,
// um botão "Explicação" para cada texto).
let leitorAtivo = true;
try { leitorAtivo = A.leitorDeTela ? !!A.leitorDeTela() : true; } catch (e) { leitorAtivo = true; }

function telaEnxuta() {
  const modo = CFG.explicacoes || 'auto';
  return modo === 'esconder' || (modo === 'auto' && !leitorAtivo);
}
function aplicarExplicacoes() { document.body.classList.toggle('enxuto', telaEnxuta()); }

document.querySelectorAll('section.tela').forEach((sec) => {
  if (!sec.querySelector('.explica')) return;
  const h = sec.querySelector('h2');
  if (!h) return;
  const b = document.createElement('button');
  b.type = 'button';
  b.className = 'b-ajuda-tela';
  b.textContent = 'Ajuda desta tela';
  b.setAttribute('aria-expanded', 'false');
  b.onclick = () => {
    const abrir = !sec.classList.contains('ajuda-aberta');
    sec.classList.toggle('ajuda-aberta', abrir);
    b.setAttribute('aria-expanded', String(abrir));
    b.textContent = abrir ? 'Esconder a ajuda' : 'Ajuda desta tela';
  };
  h.insertAdjacentElement('afterend', b);
});
// ao trocar de tela, a ajuda aberta fecha de novo
const irAntesEconomia = ir;
ir = function (...args) {
  document.querySelectorAll('section.tela.ajuda-aberta').forEach((sec) => sec.classList.remove('ajuda-aberta'));
  document.querySelectorAll('button.b-ajuda-tela').forEach((b) => { b.setAttribute('aria-expanded', 'false'); b.textContent = 'Ajuda desta tela'; });
  return irAntesEconomia.apply(this, args);
};

window.leitorMudou = (ligado) => { leitorAtivo = !!ligado; aplicarExplicacoes(); };

const prepararAparenciaAntesEconomia = PREPARAR.aparencia;
PREPARAR.aparencia = () => { if (prepararAparenciaAntesEconomia) prepararAparenciaAntesEconomia(); $('ap-explicacoes').value = CFG.explicacoes || 'auto'; };
$('ap-explicacoes').onchange = () => {
  CFG.explicacoes = $('ap-explicacoes').value; salvarCfg(); aplicarExplicacoes();
  falar(telaEnxuta() ? 'As explicações ficam no botão Ajuda desta tela.' : 'As explicações aparecem na tela.');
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
  sonoDoAudio = setTimeout(() => { if (window.ambienteTocando) { agendarSonoDoAudio(); return; } if (audio && audio.state === 'running') audio.suspend().catch(() => {}); }, 20000);
}
const ctxAudioAntesEconomia = ctxAudio;
ctxAudio = function () {
  const ac = ctxAudioAntesEconomia();
  if (ac) agendarSonoDoAudio();
  return ac;
};
window.agendarSonoDoAudio = agendarSonoDoAudio;

// Na mesa, o sensor fica ligado enquanto houver gestos (até a 1.25 desligava com a tiragem completa, mas desde então
// o gesto tira da clarificação e da tiragem livre sem número fixo, troca de baralho, e balançar pergunta se recomeça).
const aoAtualizarMesaAntesEconomia = window.aoAtualizarMesa;
window.aoAtualizarMesa = (l) => {
  if (aoAtualizarMesaAntesEconomia) aoAtualizarMesaAntesEconomia(l);
  if (telaAtual !== 'mesa' || mesaSoLeitura) return;
  if (!sensorLigado && baralhoDoMonte && CFG.gestos !== false && A.temAcelerometro()) ligarSensor('mesa');
};

aplicarExplicacoes();
aplicarEconomia();

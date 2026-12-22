// Ânima 1.28: Ajustes da mesa (o que aparece, som ao abrir, som de chamada, teclas de volume), botão de trocar o
// baralho do gesto, abas embaixo e rótulos que não se repetem para o leitor de tela.

// ---------------------------------------------------------------- Rótulos sem repetição
// Um campo com rótulo visível era lido duas vezes: o texto do rótulo (ao arrastar o dedo) e de novo no campo.
// O nome vai só no campo (aria-label) e o rótulo visível fica escondido do leitor de tela. Para quem enxerga, nada muda.
(function rotulos() {
  const textoDe = (el) => el.textContent.replace(/\s+/g, ' ').trim();
  function unir() {
    document.querySelectorAll('label').forEach((lb) => {
      const dentro = lb.querySelector('input, select, textarea');
      if (dentro) {
        // caixa de marcar dentro do rótulo: o texto vai para a caixa, e o texto solto fica escondido
        lb.childNodes.forEach((n) => {
          if (n.nodeType === 3 && n.textContent.trim()) {
            const s = document.createElement('span');
            s.setAttribute('aria-hidden', 'true'); s.className = 'rotulo-texto';
            n.replaceWith(s); s.appendChild(n);
          }
        });
        const t = lb.dataset.rotulo || [...lb.querySelectorAll('.rotulo-texto')].map(textoDe).join(' ').trim();
        if (t && dentro.getAttribute('aria-label') !== t) dentro.setAttribute('aria-label', t);
        return;
      }
      const id = lb.htmlFor, c = id && document.getElementById(id);
      if (!c || c.hasAttribute('aria-labelledby')) return;
      // data-rotulo: nome fixo, para o rótulo que mostra um número (o valor vai em aria-valuetext)
      const t = lb.dataset.rotulo || textoDe(lb);
      if (!t) return;
      if (c.getAttribute('aria-label') !== t) c.setAttribute('aria-label', t);
      if (lb.getAttribute('aria-hidden') !== 'true') lb.setAttribute('aria-hidden', 'true');
    });
  }
  let marcado = false;
  const depois = () => { if (marcado) return; marcado = true; setTimeout(() => { marcado = false; unir(); }, 60); };
  unir();
  new MutationObserver((ms) => {
    // só o que mexe em rótulos (texto trocado ou rótulo novo); as listas da mesa mudam o tempo todo
    if (ms.some((m) => { const el = m.target.nodeType === 3 ? m.target.parentElement : m.target; return (el && el.closest && el.closest('label')) || [...m.addedNodes].some((n) => n.nodeType === 1 && (n.tagName === 'LABEL' || (n.querySelector && n.querySelector('label')))); })) depois();
  }).observe(document.body, { subtree: true, childList: true, characterData: true });
})();

// ---------------------------------------------------------------- O que aparece na mesa
const OPCOES_MESA = [
  ['trocar', 'Botão Trocar o baralho do gesto (quando há baralhos de clarificação)'],
  ['numero', 'Tirar pelo número (quem consulta escolhe um número do monte)'],
  ['todas', 'Tirar todas as que faltam'],
  ['extra', 'Tirar mais uma carta (extra)'],
  ['desfazer', 'Devolver a última carta ao monte'],
  ['clar', 'Clarificação (outros baralhos na mesa)'],
  ['imagem', 'Mandar e guardar a imagem da tiragem'],
  ['ver', 'Mostrar a imagem aqui (para quem enxerga)'],
  ['cliente', 'Nome de quem recebe'],
  ['consulta', 'Dados da consulta (nome completo, datas e pergunta)'],
  ['notas', 'Anotações da leitura'],
  ['pdf', 'Inserir num material em PDF'],
  ['aba-consulente', 'Aba Consulente (link, chamada e conversa)'],
  ['aba-cobranca', 'Aba Cobrança']
];
if (!Array.isArray(CFG.mesaEsconde)) CFG.mesaEsconde = [];
if (CFG.somMesa == null) CFG.somMesa = 'nenhum';
if (CFG.somChamada == null) CFG.somChamada = true;
if (CFG.somEntrou == null) CFG.somEntrou = true;
if (CFG.teclasVolume == null) CFG.teclasVolume = 'nada';

function aplicarMesaEsconde() {
  let st = document.getElementById('estilo-mesa-esconde');
  if (!st) { st = document.createElement('style'); st.id = 'estilo-mesa-esconde'; document.head.appendChild(st); }
  st.textContent = CFG.mesaEsconde.map((k) => '#tela-mesa [data-op="' + k + '"]{display:none!important}').join('\n');
  // a aba escondida não pode ficar aberta
  if (typeof abaMesa !== 'undefined' && CFG.mesaEsconde.includes('aba-' + abaMesa)) mostrarAba('cartas');
  // sem nenhuma outra aba, a barra de abas não serve
  $('mesa-abas').classList.toggle('so-cartas', CFG.mesaEsconde.includes('aba-consulente') && CFG.mesaEsconde.includes('aba-cobranca'));
}
aplicarMesaEsconde();
(function () {
  const st = document.createElement('style');
  st.textContent = '#mesa-abas.so-cartas{display:none!important}';
  document.head.appendChild(st);
})();

function montarAjustesMesa() {
  const caixa = $('am-opcoes');
  caixa.innerHTML = '';
  OPCOES_MESA.forEach(([k, t]) => {
    const lb = document.createElement('label'); lb.className = 'marca';
    const cb = document.createElement('input'); cb.type = 'checkbox'; cb.id = 'am-op-' + k;
    cb.checked = !CFG.mesaEsconde.includes(k);
    cb.onchange = () => {
      CFG.mesaEsconde = CFG.mesaEsconde.filter((x) => x !== k);
      if (!cb.checked) CFG.mesaEsconde.push(k);
      salvarCfg(); aplicarMesaEsconde();
    };
    lb.appendChild(cb); lb.appendChild(document.createTextNode(' ' + t));
    caixa.appendChild(lb);
  });
  // os mesmos sons da abertura, mais "nenhum"
  const sm = $('am-som-mesa');
  sm.innerHTML = $('cf-som-abertura').innerHTML;
  if (![...sm.options].some((o) => o.value === 'nenhum')) sm.add(new Option('Nenhum som', 'nenhum'));
  sm.value = CFG.somMesa;
  $('am-som-chamada').checked = CFG.somChamada !== false;
  $('am-som-entrou').checked = CFG.somEntrou !== false;
  $('am-teclas').value = CFG.teclasVolume;
  // teclas de volume só no celular
  $('am-volume-caixa').hidden = !A.teclasVolume;
}
PREPARAR['ajustes-mesa'] = montarAjustesMesa;
// os sons da mesa ficam em Ajustes, Sons e vibração (1.29)
PREPARAR['aj-sons'] = () => { if (PREPARAR.ajustes) PREPARAR.ajustes(); montarAjustesMesa(); };
$('cf-mesa').onclick = () => ir('ajustes-mesa');
$('am-som-mesa').onchange = () => { CFG.somMesa = $('am-som-mesa').value; salvarCfg(); };
$('am-ouvir-mesa').onclick = () => { if (CFG.somMesa === 'nenhum') falar('Nenhum som escolhido.', true); else tocarSomAbertura(CFG.somMesa); };
$('am-som-chamada').onchange = () => { CFG.somChamada = $('am-som-chamada').checked; salvarCfg(); };
$('am-som-entrou').onchange = () => { CFG.somEntrou = $('am-som-entrou').checked; salvarCfg(); };
$('am-teclas').onchange = () => { CFG.teclasVolume = $('am-teclas').value; salvarCfg(); };

// ---------------------------------------------------------------- Ao abrir a mesa (chamado pelo PREPARAR.mesa)
window.aoAbrirMesa = (leituraNova) => {
  aplicarMesaEsconde();
  if (leituraNova && !mesaSoLeitura && CFG.somMesa && CFG.somMesa !== 'nenhum') tocarSomAbertura(CFG.somMesa);
  if (A.teclasVolume) A.teclasVolume(!mesaSoLeitura && CFG.teclasVolume !== 'nada');
  atualizarBotaoTrocar();
};
window.aoSairDaMesa = () => { if (A.teclasVolume) A.teclasVolume(false); };

// ---------------------------------------------------------------- Trocar o baralho do gesto (botão)
function atualizarBotaoTrocar() {
  const b = $('m-trocar');
  const l = leituraNaMesa;
  if (!l || mesaSoLeitura) { b.hidden = true; return; }
  const cl = clarDe(l);
  b.hidden = !cl.baralhos.length;
  if (b.hidden) return;
  const atual = deckDoGesto() || cl.gesto || 'principal';
  const nome = atual === 'principal' ? l.baralhoNome : ((acharBaralho(atual) || {}).nome || '');
  b.textContent = 'Trocar o baralho do gesto (agora: ' + nome + ')';
}
$('m-trocar').onclick = () => { trocarBaralhoDoGesto(); atualizarBotaoTrocar(); };
// o botão acompanha a lista de clarificação (atualizarClar é de app.js e é chamada pelo nome)
{
  const orig = atualizarClar;
  atualizarClar = function () { const r = orig.apply(this, arguments); try { atualizarBotaoTrocar(); } catch (e) { /* mesa fechada */ } return r; };
}

// ---------------------------------------------------------------- Teclas de volume (Android)
window.teclaVolume = (t) => {
  if (telaAtual !== 'mesa' || mesaSoLeitura || dialogoAberto) return;
  if (CFG.teclasVolume === 'tirar' || t === 'cima') tirarDoGesto();
  else if (CFG.teclasVolume === 'tirar-trocar') { trocarBaralhoDoGesto(); atualizarBotaoTrocar(); }
};

// ---------------------------------------------------------------- Digitando: a barra de abas sai de cima do teclado
document.addEventListener('focusin', (e) => {
  const t = e.target;
  document.body.classList.toggle('digitando-mesa', telaAtual === 'mesa' && !!t.closest && !!t.closest('#tela-mesa') && (t.tagName === 'TEXTAREA' || (t.tagName === 'INPUT' && !/checkbox|radio|range|button/.test(t.type))));
});
document.addEventListener('focusout', () => setTimeout(() => {
  const t = document.activeElement;
  if (!t || !(t.tagName === 'TEXTAREA' || t.tagName === 'INPUT')) document.body.classList.remove('digitando-mesa');
}, 50));

// ---------------------------------------------------------------- Sons da chamada
// Chamando: o tom de chamada do Brasil (425 Hz, 1 segundo tocando e 4 em silêncio), até alguém entrar (no máximo 1 minuto).
const CHAMANDO = { timer: null, ate: 0 };
function tomChamando() {
  const ac = ctxAudio(); if (!ac) return;
  const t = ac.currentTime, o = ac.createOscillator(), g = ac.createGain();
  const vol = 0.25 * Math.max(0.2, Math.min(1, (Number(CFG.volumeAbertura) || 70) / 100));
  o.type = 'sine'; o.frequency.value = 425;
  g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(vol, t + 0.03);
  g.gain.setValueAtTime(vol, t + 0.97); g.gain.exponentialRampToValueAtTime(0.0001, t + 1.0);
  o.connect(g); g.connect(ac.destination); o.start(t); o.stop(t + 1.02);
}
window.chamandoComecar = () => {
  chamandoParar();
  if (CFG.somChamada === false) return;
  CHAMANDO.ate = Date.now() + 60000;
  const tocar = () => { if (Date.now() > CHAMANDO.ate) { chamandoParar(); return; } tomChamando(); };
  // espera a fala "Ligando" terminar um pouco antes do primeiro toque
  CHAMANDO.timer = setTimeout(function laco() { tocar(); if (CHAMANDO.timer) CHAMANDO.timer = setTimeout(laco, 5000); }, 1200);
};
window.chamandoParar = () => { if (CHAMANDO.timer) clearTimeout(CHAMANDO.timer); CHAMANDO.timer = null; };
function chamandoParar() { window.chamandoParar(); }
/** Aviso curto e alegre: alguém entrou na chamada ou mandou mensagem. */
window.somDeAviso = () => {
  if (CFG.somEntrou === false) return;
  bipe(660, 0.12, 0, 0.3); setTimeout(() => bipe(990, 0.18, 0, 0.3), 130);
};

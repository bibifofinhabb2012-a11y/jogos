// Ânima 1.40: visual comum. Três ajustes por perfil, em Ajustes, Aparência e artes:
//   CFG.ornamentos (padrão ligado): traço dourado sob os títulos; some no modo simples.
//   CFG.menuLinhas (padrão ligado): botões de menu com título e descrição em linhas separadas.
//   CFG.densidade ('conforto' ou 'compacto').
// O texto falado não muda: o botão separado ganha aria-label com o texto original e o desenho fica aria-hidden.
// Carregado depois de anima.js. Para tirar: apague este arquivo, visual.css, o link e os três campos ap-* do index.html.
'use strict';

/** Telas cujos botões de menu viram "título + descrição". */
const VIS_MENUS = ['tela-inicio', 'tela-catalogo', 'tela-consultar', 'tela-config', 'tela-mais', 'tela-oraculos', 'tela-calculos', 'tela-ajustes', 'tela-consulentes'];
const VIS_TITULO = /^([^:.]{3,48}): (.{10,})$/;
const VIS_PONTO = /^([^:.]{3,48})\. (.{10,})$/;

/** Separa o texto de um botão em título e descrição. Devolve null se não for o caso. */
function visSeparar(texto) {
  const t = texto.trim().replace(/\s+/g, ' ');
  const m = VIS_TITULO.exec(t) || VIS_PONTO.exec(t);
  return m ? [m[1], m[2]] : null;
}

function visDividirBotao(b) {
  if (b.dataset.btFeito === '1' && b.querySelector(':scope > .bt-texto')) return;
  if (b.dataset.btFeito === '1' && b.dataset.btRotulo === '1') { b.removeAttribute('aria-label'); delete b.dataset.btRotulo; }
  b.dataset.btFeito = '1';
  if (!CFG.menuLinhas && CFG.menuLinhas !== undefined) return;
  if (b.children.length) return; // só botões de texto puro (os com ícone usam CSS, sem filhos)
  const partes = visSeparar(b.textContent);
  if (!partes) return;
  const original = b.textContent.trim().replace(/\s+/g, ' ');
  if (!b.hasAttribute('aria-label')) { b.setAttribute('aria-label', original); b.dataset.btRotulo = '1'; }
  const caixa = document.createElement('span'); caixa.className = 'bt-texto'; caixa.setAttribute('aria-hidden', 'true');
  const a = document.createElement('span'); a.className = 'bt-titulo'; a.textContent = partes[0];
  const s = document.createElement('span'); s.className = 'bt-sub'; s.textContent = partes[1];
  caixa.appendChild(a); caixa.appendChild(s);
  b.textContent = ''; b.appendChild(caixa);
}

/** Desfaz a separação (quando a pessoa desliga "menus em linhas"). */
function visDesfazer() {
  document.querySelectorAll('button[data-bt-feito]').forEach((b) => {
    const caixa = b.querySelector(':scope > .bt-texto');
    if (caixa) { b.textContent = b.getAttribute('aria-label') || (caixa.textContent); }
    if (b.dataset.btRotulo === '1') { b.removeAttribute('aria-label'); delete b.dataset.btRotulo; }
    delete b.dataset.btFeito;
  });
}

let visObs = null;
function visProcessar() {
  if (CFG.menuLinhas === false) return;
  VIS_MENUS.forEach((id) => { const t = document.getElementById(id); if (t) t.querySelectorAll('button:not(.voltar):not(.topico)').forEach(visDividirBotao); });
}

function aplicarVisual() {
  const corpo = document.body.classList;
  corpo.toggle('ornamentos', CFG.ornamentos !== false && !CFG.simples);
  corpo.toggle('compacto', CFG.densidade === 'compacto');
  const antes = corpo.contains('menu-linhas');
  corpo.toggle('menu-linhas', CFG.menuLinhas !== false);
  if (CFG.menuLinhas === false) { if (antes) visDesfazer(); return; }
  visProcessar();
  if (!visObs) {
    visObs = new MutationObserver(() => { if (CFG.menuLinhas !== false) visProcessar(); });
    VIS_MENUS.forEach((id) => { const t = document.getElementById(id); if (t) visObs.observe(t, { childList: true, subtree: true, characterData: true }); });
  }
}

// liga ao aplicarAparencia do anima.js, que roda ao abrir, ao trocar de perfil e a cada mudança de aparência
const visAplicarAntes = aplicarAparencia;
aplicarAparencia = function () { visAplicarAntes(); aplicarVisual(); };

// campos na tela Aparência e artes
const visPrepararAntes = PREPARAR.aparencia;
PREPARAR.aparencia = () => {
  if (visPrepararAntes) visPrepararAntes();
  $('ap-ornamentos').checked = CFG.ornamentos !== false;
  $('ap-menu-linhas').checked = CFG.menuLinhas !== false;
  $('ap-densidade').value = CFG.densidade || 'conforto';
};
$('ap-ornamentos').onchange = () => { CFG.ornamentos = $('ap-ornamentos').checked; salvarCfg(); aplicarAparencia(); };
$('ap-menu-linhas').onchange = () => { CFG.menuLinhas = $('ap-menu-linhas').checked; salvarCfg(); aplicarAparencia(); falar(CFG.menuLinhas ? 'Menus com título e descrição em linhas separadas.' : 'Menus com o texto numa linha só.'); };
$('ap-densidade').onchange = () => { CFG.densidade = $('ap-densidade').value; salvarCfg(); aplicarAparencia(); };
aplicarAparencia();
if (typeof snrFontes === 'function') snrFontes(); // deixa as letras das imagens prontas antes do primeiro desenho

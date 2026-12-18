// Ânima: troca todo <details>/<summary> da página por um botão acessível (aria-expanded/aria-controls),
// no mesmo jeito que ajuda.js já usa em Como usar. O marcador nativo do <summary> é lido pelo TalkBack
// como "triângulo de divulgação" na WebView; o botão evita isso.
// Roda uma vez, ao carregar a página, sobre os <details> que já estão no HTML.
'use strict';
const csDetalhes = {};
function detalhesAbrir(id, sim) {
  const d = csDetalhes[id];
  if (!d) return;
  d.botao.setAttribute('aria-expanded', String(!!sim));
  d.corpo.hidden = !sim;
}
function detalhesAberto(id) { const d = csDetalhes[id]; return !!d && d.botao.getAttribute('aria-expanded') === 'true'; }
(() => {
  Array.from(document.querySelectorAll('details')).forEach((det, k) => {
    const resumo = det.querySelector(':scope > summary');
    if (!resumo) return;
    const id = det.id || ('det-' + k);
    const abertoInicial = det.hasAttribute('open');
    const corpo = document.createElement('div');
    corpo.id = id + '-corpo';
    corpo.hidden = !abertoInicial;
    if (det.dataset.op) corpo.dataset.op = det.dataset.op;
    let n = resumo.nextSibling;
    while (n) { const prox = n.nextSibling; corpo.appendChild(n); n = prox; }
    const b = document.createElement('button');
    b.type = 'button'; b.className = 'topico';
    if (det.id) b.id = det.id;
    if (det.dataset.op) b.dataset.op = det.dataset.op;
    b.setAttribute('aria-expanded', String(abertoInicial));
    b.setAttribute('aria-controls', corpo.id);
    b.textContent = resumo.textContent;
    b.onclick = () => detalhesAbrir(id, !detalhesAberto(id));
    det.replaceWith(b, corpo);
    csDetalhes[id] = { botao: b, corpo };
  });
})();

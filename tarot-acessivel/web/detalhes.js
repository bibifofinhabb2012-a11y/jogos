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
// Converte um <details> (do HTML ou criado por JavaScript, solto ou não) em botão + corpo.
// Devolve { botao, corpo }; quem chama coloca os dois no lugar do <details>.
function detalhesConverter(det, id) {
  const resumo = det.querySelector(':scope > summary');
  if (!resumo) return null;
  const abertoInicial = det.hasAttribute('open');
  const corpo = document.createElement('div');
  corpo.id = id + '-corpo';
  corpo.hidden = !abertoInicial;
  if (det.dataset.op) corpo.dataset.op = det.dataset.op;
  let n = resumo.nextSibling;
  while (n) { const prox = n.nextSibling; corpo.appendChild(n); n = prox; }
  const b = document.createElement('button');
  b.type = 'button'; b.className = 'topico';
  b.id = id;
  if (det.dataset.op) b.dataset.op = det.dataset.op;
  b.setAttribute('aria-expanded', String(abertoInicial));
  b.setAttribute('aria-controls', corpo.id);
  b.textContent = resumo.textContent;
  b.onclick = () => detalhesAbrir(id, !detalhesAberto(id));
  csDetalhes[id] = { botao: b, corpo };
  return { botao: b, corpo };
}
// Para <details> montado por JavaScript (somLinha, csDesenharItem): devolve um <div> com o botão e o corpo.
// O id do <details> vira o id do botão; sem id, usa o `id` dado. A classe do <details> passa para o <div>.
function detalhesCriar(det, id) {
  const r = detalhesConverter(det, det.id || id);
  if (!r) return det;
  const raiz = document.createElement('div');
  raiz.className = det.className;
  raiz.appendChild(r.botao); raiz.appendChild(r.corpo);
  return raiz;
}
// Ids dos botões recolhíveis que estão abertos dentro de `raiz` (para refazer uma lista sem fechar tudo).
function detalhesAbertosEm(raiz) {
  return Array.from(raiz.querySelectorAll('button.topico[aria-expanded="true"]')).map((b) => b.id);
}
(() => {
  Array.from(document.querySelectorAll('details')).forEach((det, k) => {
    const r = detalhesConverter(det, det.id || ('det-' + k));
    if (r) det.replaceWith(r.botao, r.corpo);
  });
})();

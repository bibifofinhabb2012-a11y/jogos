// Barra de ações padrão (Ânima 1.41): em cada resultado de oráculo, os botões ficam sempre na mesma ordem,
// sob o título "Ações do resultado": mandar o texto, mandar a imagem, guardar a imagem, depois os extras
// (minha lista, PDF). Não há botão Ouvir: o resultado está na tela e se percorre com o leitor de tela.
// Só reordena botões que já existem (os cliques continuam os mesmos). Para tirar: apague este arquivo e a linha em index.html.
(function () {
  const GRUPOS = [
    ['ic-mandar', 'ic-guardar'],
    ['cl-mandar'],
    ['mp-mandar', 'mp-mandar-roda', 'mp-guardar-roda'],
    ['sn-mandar-capa', 'sn-guardar-capa', 'sn-mandar-roda', 'sn-guardar-roda'],
    ['cb-mandar', 'cb-mandar-img', 'cb-guardar-img'],
    ['or-mandar'],
    ['ms-mandar-texto', 'ms-mandar-img', 'ms-guardar-img', 'ms-guardar-lista', 'ms-apagar', 'ms-guardar-pdf', 'ms-mandar-pdf']
  ];
  GRUPOS.forEach((ids) => {
    const bs = ids.map((i) => document.getElementById(i)).filter(Boolean);
    if (!bs.length) return;
    const pai = bs[0].parentNode;
    if (!bs.every((b) => b.parentNode === pai)) return;
    const caixa = document.createElement('div');
    caixa.className = 'acoes-padrao'; caixa.setAttribute('role', 'group'); caixa.setAttribute('aria-label', 'Ações do resultado');
    const h = document.createElement('h3'); h.textContent = 'Ações do resultado'; caixa.appendChild(h);
    pai.insertBefore(caixa, bs[0]);
    bs.forEach((b) => caixa.appendChild(b));
  });
})();

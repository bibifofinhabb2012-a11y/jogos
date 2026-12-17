// Barra de ações padrão (Ânima 1.41): em cada resultado de oráculo, os botões ficam sempre na mesma ordem,
// sob o título "Ações do resultado": mandar o texto, mandar a imagem, guardar a imagem, depois os extras
// (minha lista, PDF). A imagem fica fechada atrás do botão Mostrar a imagem. Não há botão Ouvir: o resultado está na tela e se percorre com o leitor de tela.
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
  // Imagens dos resultados: fechadas até a pessoa tocar em Mostrar a imagem (ou ligar o ajuste em Aparência)
  const IMAGENS = [['ic-mandar', ['ic-canvas']], ['ms-mandar-texto', ['ms-canvas']], ['mp-mandar', ['mp-roda']], ['sn-mandar-capa', ['sn-capa', 'sn-roda']], ['cb-mandar', ['cb-arvore']]];
  const marcarAbertas = () => document.body.classList.toggle('imagens-abertas', !!(window.CFG && CFG.imagensAbertas));
  marcarAbertas();
  const caixaAb = document.getElementById('cf-imagens-abertas');
  if (caixaAb) {
    caixaAb.checked = !!(window.CFG && CFG.imagensAbertas);
    caixaAb.addEventListener('change', () => { CFG.imagensAbertas = caixaAb.checked; if (typeof salvarCfg === 'function') salvarCfg(); marcarAbertas(); });
  }
  const botoesImagem = {};
  IMAGENS.forEach(([primeiro, ids]) => {
    const els = ids.map((i) => document.getElementById(i)).filter(Boolean);
    els.forEach((e) => e.classList.add('img-fechada'));
    const b = document.createElement('button');
    b.textContent = 'Mostrar a imagem'; botoesImagem[primeiro] = b;
    b.onclick = () => { const abrir = !els[0].classList.contains('img-aberta'); els.forEach((e) => e.classList.toggle('img-aberta', abrir)); b.textContent = abrir ? 'Esconder a imagem' : 'Mostrar a imagem'; };
  });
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
    if (botoesImagem[ids[0]]) caixa.appendChild(botoesImagem[ids[0]]);
  });
})();

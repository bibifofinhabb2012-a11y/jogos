// Ânima para Windows: ajustes da página quando ela roda no computador (A.pc), pensados para o NVDA.
// No celular este arquivo não faz nada.
(() => {
  if (!A.pc) return;
  document.documentElement.classList.add('no-pc');
  document.title = 'Ânima';

  // ---------- textos: no computador não se toca na tela ----------
  const TROCAS = [
    [/\btoque duas vezes em\b/g, 'ative'], [/\bToque duas vezes em\b/g, 'Ative'],
    [/\btoque em\b/g, 'ative'], [/\bToque em\b/g, 'Ative'],
    [/\btocar em\b/g, 'ativar'], [/\bTocar em\b/g, 'Ativar'],
    [/\btoque de novo em\b/g, 'ative de novo'],
    [/\bna galeria\b/g, 'na pasta Imagens'], [/\bda galeria\b/g, 'do computador'],
    [/\bo compartilhar\b/g, 'a pasta'],
    [/\bpassar o dedo\b/g, 'navegar']
  ];
  const trocar = (t) => { let s = String(t); for (const [a, b] of TROCAS) s = s.replace(a, b); return s; };
  const falarAntes = window.falar;
  window.falar = function (t, u) { return falarAntes(trocar(t), u); };
  // as funções do app chamam falar pelo nome global: a declaração é global, então trocar window.falar basta
  function trocarNoDom(raiz) {
    const w = document.createTreeWalker(raiz, NodeFilter.SHOW_TEXT);
    const nos = [];
    while (w.nextNode()) nos.push(w.currentNode);
    for (const n of nos) { const t = trocar(n.nodeValue); if (t !== n.nodeValue) n.nodeValue = t; }
    raiz.querySelectorAll && raiz.querySelectorAll('[aria-label],[placeholder],[title]').forEach((e) => {
      for (const at of ['aria-label', 'placeholder', 'title']) { const v = e.getAttribute(at); if (v) { const t = trocar(v); if (t !== v) e.setAttribute(at, t); } }
    });
  }
  trocarNoDom(document.body);
  let pendente = false;
  new MutationObserver(() => {
    if (pendente) return;
    pendente = true;
    setTimeout(() => { pendente = false; trocarNoDom(document.body); }, 50);
  }).observe(document.body, { childList: true, subtree: true, characterData: true });

  // ---------- o que só o celular faz ----------
  const esconder = (id) => { const e = document.getElementById(id); if (e) e.hidden = true; };
  ['bd-sozinha', 'b-remoto-cel'].forEach(esconder);
  const sozinha = document.getElementById('nb-jeito-sozinha');
  if (sozinha && sozinha.closest('label')) sozinha.closest('label').hidden = true;
  const bdVis = document.getElementById('bd-visivel');
  if (bdVis) {
    const p = document.createElement('p');
    p.className = 'ajuda explica';
    p.textContent = 'No computador, as fotos das cartas vêm do celular ligado como baralho (Ctrl L), ou de arquivos de imagem. Para fotografar sem ajuda visual, use o Ânima no celular: o baralho passa para cá sozinho.';
    bdVis.parentNode.insertBefore(p, bdVis);
  }
  const bdSeq = document.getElementById('bd-sequencia');
  if (bdSeq) bdSeq.textContent = 'Fotografar as cartas sem foto, uma depois da outra (pela câmera do celular ligado, ou escolhendo arquivos)';
  const bRem = document.getElementById('b-remoto');
  if (bRem) bRem.textContent = 'Celular como baralho e sincronia dos baralhos (Ctrl L)';

  // ---------- atualização: no computador, baixa e instala sozinho ----------
  const baixadaAntes = window.atualizacaoBaixada;
  window.atualizacaoBaixada = (ok, erro) => {
    if (!ok) { baixadaAntes(ok, erro); return; }
    document.getElementById('at-estado').textContent = 'Baixado. O Ânima vai fechar, instalar e abrir de novo sozinho.';
    falar('Baixado. Em alguns segundos o Ânima fecha, instala a versão nova e abre de novo sozinho. Os baralhos, as tiragens e os ajustes continuam.', true);
  };

  // ---------- teclado e menu ----------
  const clicar = (...ids) => {
    for (const id of ids) {
      const e = document.getElementById(id);
      if (e && !e.disabled && e.offsetParent !== null) { e.click(); return true; }
    }
    return false;
  };
  const naTela = (t) => telaAtual === t;
  const ACOES = {
    inicio: () => { pilha.length = 0; ir('inicio', true); },
    nova: () => { if (!naTela('inicio')) { pilha.length = 0; ir('inicio', true); } clicar('b-nova'); },
    baralhos: () => clicar('b-baralhos') || ir('baralhos'),
    remoto: () => ir('remoto'),
    sincronizar: () => { if (!clicar('rm-sincronizar')) falar('Para sincronizar, ligue o celular primeiro: Control L.', true); },
    embaralhar: () => {
      if (naTela('embaralhar')) { if (!clicar('emb-uma', 'emb-de-novo')) falar('Nada para embaralhar agora.'); }
      else if (!clicar('b-continuar')) falar('Comece uma tiragem com Control N.', true);
    },
    cortar: () => { if (!clicar('emb-cortar-mexendo', 'emb-cortar')) falar('Cortar só no embaralhar.'); },
    travar: () => { if (!clicar('emb-parar', 'emb-mesa')) falar('Travar só no embaralhar.'); },
    tirar: () => { if (!clicar('m-proxima', 'emb-mesa')) falar('Tirar carta só na mesa.'); },
    ouvirMesa: () => {
      const r = document.querySelector('#tela-' + telaAtual + ' h1, #tela-' + telaAtual + ' h2');
      if (r) r.focus();
      const est = document.getElementById('m-estado') || document.getElementById('emb-instrucao');
      if (est && est.textContent.trim()) falar(est.textContent.trim(), true);
    },
    repetir: () => { if (ultimaFalaPc) falarAntes(ultimaFalaPc, true); else falar('Nada para repetir.', true); },
    voltar: () => { if (!voltar()) falar('Já está no início.'); }
  };
  let ultimaFalaPc = '';
  const falarGuardando = window.falar;
  window.falar = function (t, u) { ultimaFalaPc = trocar(t); return falarGuardando(t, u); };
  window.__menu = (acao) => { const f = ACOES[acao]; if (f) f(); };

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && !e.ctrlKey && !e.altKey) {
      // Esc fecha o diálogo ou volta uma tela (o diálogo nativo já fecha sozinho)
      if (document.querySelector('dialog[open]')) return;
      e.preventDefault();
      ACOES.voltar();
    }
  });
})();

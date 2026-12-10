// Ânima para Windows: ajustes da página quando ela roda no computador (A.pc), pensados para o NVDA.
// No celular este arquivo não faz nada.
(() => {
  if (!A.pc) return;
  document.documentElement.classList.add('no-pc');
  document.title = 'Ânima';

  // ---------- textos: no computador não se toca na tela ----------
  const TROCAS = [
    // o que no celular é "deste aparelho", no computador é do computador
    [/Este celular não tem o sensor de movimento\. Toque em Embaralhar sem mexer quantas vezes quiser e depois em Travar o monte\./g,
      'O celular não está ligado como baralho. Ative Embaralhar sem mexer (Control E) quantas vezes quiser e depois Travar o monte (Control T). Para embaralhar sacudindo, ligue o celular: Control L.'],
    [/\bneste celular\b/g, 'neste computador'], [/\bdeste celular\b/g, 'deste computador'], [/\bNeste celular\b/g, 'Neste computador'],
    [/\b([Ii])magem escolhida do celular\b/g, '$1magem escolhida do computador'], [/\b([Ii])magem do celular\b/g, '$1magem do computador'],
    [/\bescolhido do celular\b/g, 'escolhido do computador'], [/\barquivo de som do celular\b/g, 'arquivo de som do computador'],
    [/\bpara trocar de celular\b/g, 'para trocar de computador'], [/\bpara outro celular\b/g, 'para outro aparelho'],
    [/\b([Ll])etra comum do celular\b/g, '$1etra comum do sistema'], [/\bo celular não (abriu|gravou)\b/g, 'o computador não $1'],
    [/\bpasta Download\b/g, 'pasta Downloads'],
    [/\btoque duas vezes em\b/g, 'ative'], [/\bToque duas vezes em\b/g, 'Ative'],
    [/\btoque em\b/g, 'ative'], [/\bToque em\b/g, 'Ative'],
    [/\btocar em\b/g, 'ativar'], [/\bTocar em\b/g, 'Ativar'],
    [/\btoque de novo em\b/g, 'ative de novo'],
    [/\bna galeria\b/g, 'na pasta Imagens'], [/\bda galeria\b/g, 'do computador'],
    [/\bo compartilhar\b/g, 'a pasta'],
    [/\bpassar o dedo\b/g, 'navegar']
  ];
  const trocar = (t) => { let s = String(t); for (const [a, b] of TROCAS) s = s.replace(a, b); return s; };
  // As funções do app chamam falar pelo nome global (a declaração é global), então trocar window.falar basta.
  // Com o NVDA aberto, a fala vai direto para ele (as regiões de aviso da página nem sempre chegam); senão, as regiões.
  const falarAntes = window.falar;
  let ultimaFalaPc = '', relogioAviso = 0;
  window.falar = function (t, u) {
    const texto = trocar(t);
    ultimaFalaPc = texto;
    if (A.falarLeitor && A.falarLeitor(texto, !!u)) {
      const av = document.getElementById('avisos');
      av.textContent = texto;
      clearTimeout(relogioAviso); relogioAviso = setTimeout(() => { if (av.textContent === texto) av.textContent = ''; }, 9000);
      return;
    }
    return falarAntes(texto, u);
  };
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

  // o celular ligou ou caiu com o embaralhar aberto: a instrução muda (o sensor agora é o do celular)
  setInterval(() => {
    if (telaAtual !== 'embaralhar' || !baralhoDoMonte || !monte) return;
    const t = A.temAcelerometro() ? instrucaoEmbaralhar(monte.ordem.length + ' cartas de ' + baralhoDoMonte.nome) : trocar('Este celular não tem o sensor de movimento. Toque em Embaralhar sem mexer quantas vezes quiser e depois em Travar o monte.');
    const e = document.getElementById('emb-instrucao');
    if (e.textContent !== trocar(t)) { e.textContent = trocar(t); if (A.temAcelerometro()) ligarSensorDeNovo(); }
  }, 1500);
  function ligarSensorDeNovo() { if (typeof leitura !== 'undefined' && leitura && !leitura.travado) { sensorLigado = false; ligarSensor('embaralhar'); } }

  // ---------- o que só o celular faz ----------
  const esconder = (id) => { const e = document.getElementById(id); if (e) e.hidden = true; };
  ['bd-sozinha', 'b-remoto-cel', 'cs-mandar'].forEach(esconder);
  // Bateria (Economizar bateria) é coisa do celular: some no computador, junto com o título da seção
  const eco = document.getElementById('cf-economia');
  if (eco && eco.closest('label')) {
    const rot = eco.closest('label');
    let t = rot.previousElementSibling;
    if (t && t.tagName === 'H3' && /Bateria/.test(t.textContent)) t.hidden = true;
    rot.hidden = true;
    const ex = rot.nextElementSibling;
    if (ex && ex.classList.contains('explica')) ex.remove();
    const bSis = document.querySelector('#aj-menu [data-ir="aj-sistema"]');
    if (bSis) bSis.textContent = 'Atualização';
    const tSis = document.getElementById('aj-sistema-titulo');
    if (tSis) tSis.textContent = 'Atualização';
    const hAt = Array.from(document.querySelectorAll('#tela-aj-sistema h3')).find((h) => /Atualização/.test(h.textContent));
    if (hAt) hAt.hidden = true;
  }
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

  // créditos do que só o programa do computador usa
  const cred = document.getElementById('como-creditos-artes');
  if (cred) {
    const p = document.createElement('p');
    p.textContent = 'No computador, as falas vão direto para o NVDA pela biblioteca NVDA Controller Client, da NV Access (licença LGPL 2.1).';
    cred.parentNode.insertBefore(p, cred);
  }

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
    sincronizar: () => document.getElementById('bar-sincronizar').click(),
    embaralhar: () => {
      if (naTela('embaralhar')) { if (!clicar('emb-uma', 'emb-de-novo')) falar('Nada para embaralhar agora.'); }
      else if (!clicar('b-continuar')) falar('Comece uma tiragem com Control N.', true);
    },
    cortar: () => { if (!clicar('emb-cortar-mexendo', 'emb-cortar')) falar('Cortar só no embaralhar.'); },
    travar: () => { if (!clicar('emb-parar', 'emb-mesa')) falar('Travar só no embaralhar.'); },
    tirar: () => { if (!(telaAtual === 'mesa' && !mesaSoLeitura ? tirarDoGesto() : clicar('emb-mesa'))) falar('Tirar carta só na mesa.'); },
    ouvirMesa: () => {
      const r = document.querySelector('#tela-' + telaAtual + ' h1, #tela-' + telaAtual + ' h2');
      if (r) r.focus();
      const est = document.getElementById('m-estado') || document.getElementById('emb-instrucao');
      if (est && est.textContent.trim()) falar(est.textContent.trim(), true);
    },
    repetir: () => { if (ultimaFalaPc) window.falar(ultimaFalaPc, true); else window.falar('Nada para repetir.', true); },
    voltar: () => { if (!voltar()) falar('Já está no início.'); }
  };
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

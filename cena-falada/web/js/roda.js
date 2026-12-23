'use strict';
// ---------- roda de ações ----------
// Um botão só, "Ações", com o que a tela atual sabe fazer. No app é um botão nativo (RodaAcoes.java), que põe a lista
// no menu de ações do TalkBack; tocar nele (ou no botão da página, no navegador) abre a mesma lista em círculo.
// As ações de cena, trecho, faixa e projeto são as mesmas de acoes.js: aqui só "capturamos" a lista que iria para a janela.
(() => {
  const nativa = !!(A && A.rodaAtualizar);
  const TELAS = ['projeto', 'clipe', 'audio'];
  const ligada = () => CFG.roda !== false;
  const visivel = el => !!el && !el.disabled && !el.closest('[hidden]') && el.getClientRects().length > 0;

  function capturar(fn) {
    const original = janelaAcoes;
    let pego = null;
    janelaAcoes = (titulo, acoes) => { pego = acoes; };
    try { fn(); } finally { janelaAcoes = original; }
    return pego || [];
  }

  let ultimaCena = null, ultimaBarra = null, passo = 1;
  document.addEventListener('focusin', e => {
    const m = /^clipe-(.+?)(-acoes)?$/.exec(e.target.id || '');
    if (m) ultimaCena = m[1];
    if (e.target.type === 'range' && !e.target.dataset.propria) ultimaBarra = e.target;
    else if (!e.target.closest('#roda-dialogo, #roda-btn')) ultimaBarra = null;
    volume();
  });
  document.addEventListener('focusout', () => setTimeout(volume, 60));
  const barraFocada = () => { const e = document.activeElement; return e && e.type === 'range' && !e.dataset.propria && visivel(e) ? e : null; };
  let volumeLigado = false;
  function volume() {
    const v = ligada() && !!barraFocada() && TELAS.includes(telaAtual);
    if (v !== volumeLigado && A && A.rodaVolume) { volumeLigado = v; A.rodaVolume(v); }
  }

  // ---- barras ----
  const PASSOS = [1, 2, 5, 10];
  const base = el => +el.step > 0 ? +el.step : 1;
  const valor = el => el.getAttribute('aria-valuetext') || String(el.value);
  const nomeBarra = el => (el.getAttribute('aria-label') || (el.labels && el.labels[0] && el.labels[0].textContent) || 'barra').trim().slice(0, 50);
  function mudar(el, dir) {
    const antes = el.value;
    if (dir > 0) el.stepUp(passo); else el.stepDown(passo);
    if (el.value !== antes) { el.dispatchEvent(new Event('input', { bubbles: true })); el.dispatchEvent(new Event('change', { bubbles: true })); }
    anunciar(el.value === antes ? (dir > 0 ? 'No máximo, ' : 'No mínimo, ') + valor(el) + '.' : valor(el));
  }
  function irAoFim(el, fim) {
    el.value = fim ? (el.max || 100) : (el.min || 0);
    el.dispatchEvent(new Event('input', { bubbles: true })); el.dispatchEvent(new Event('change', { bubbles: true }));
    anunciar(valor(el));
  }
  function mudarPasso(dir) {
    const i = PASSOS.indexOf(passo) + dir;
    if (i >= 0 && i < PASSOS.length) passo = PASSOS[i];
    anunciar('A barra anda ' + passo + (passo === 1 ? ' passo' : ' passos') + ' por vez.');
  }
  window.rodaVolume = dir => { const b = barraFocada(); if (b) mudar(b, dir); };

  // ---- Tela limpa: o que se usa de vez em quando sai da tela e entra aqui. Sem o botão Ações, tudo volta para a tela ----
  // no modo enxuto (enxuto.js), a tela do projeto tem o botão Ações dela: aqui a roda e o recolhimento não valem
  const enxuta = () => telaAtual === 'projeto' && !!window.Enxuto && Enxuto.ligado();
  const limpa = () => ligada() && !!CFG.limpa && !enxuta();
  // cada botão ocasional e o título que recebe o foco no lugar dele quando está recolhido
  const OCASIONAIS = { 'b-multi-cenas': 'h-linha', 'b-lista-falada': 'h-linha', 'b-aud-ferramentas': 'h-audio', 'b-emendas': 'h-video', 'b-emenda-ant': 't-clipe', 'b-emenda-prox': 't-clipe' };
  for (const [id, titulo] of Object.entries(OCASIONAIS)) {
    const b = $(id);
    b.classList.add('ocasional');
    b.focus = function (o) {
      const alvo = visivel(b) ? b : [$(titulo), $('t-' + telaAtual)].find(visivel);
      if (alvo) HTMLElement.prototype.focus.call(alvo, o);
    };
  }

  // ---- o que cada tela oferece ----
  function acoesAgora() {
    const l = [];
    const por = (id, nome, fazer, fica) => l.push({ id, nome, fazer, fica: !!fica });
    const botao = (id, nome) => { const b = $(id); if (visivel(b)) por('b-' + id, nome || b.textContent.trim().slice(0, 70), () => b.click()); };
    const b = ultimaBarra && ultimaBarra.isConnected && visivel(ultimaBarra) ? ultimaBarra : null;
    if (b) {
      const n = nomeBarra(b);
      por('barra-mais', 'Avançar a barra ' + n, () => mudar(b, 1), true);
      por('barra-menos', 'Voltar a barra ' + n, () => mudar(b, -1), true);
      por('passo-mais', 'Passo maior na barra (agora ' + passo + ')', () => mudarPasso(1), true);
      por('passo-menos', 'Passo menor na barra (agora ' + passo + ')', () => mudarPasso(-1), true);
      por('barra-max', 'Barra no máximo', () => irAoFim(b, true), true);
      por('barra-min', 'Barra no mínimo', () => irAoFim(b, false), true);
    }
    const recolhido = (id, nome) => { const x = $(id); if (limpa() && !x.hidden && !x.disabled) por('oc-' + id, nome || x.textContent.trim(), () => x.click()); };
    if (telaAtual === 'projeto' && P) {
      if (limpa() && window.Visual && Visual.ligado()) Visual.ferramentas().forEach(a => por('fe-' + a.id, a.nome, a.fazer));
      const f = faixaAberta();
      if (f) {
        const k = idxFaixa(abaAtual);
        if (trechoAberto && trechoDe(f, trechoAberto))
          capturar(() => acoesDoTrecho(f, trechoAberto)).slice(1).forEach((a, i) => por('tr-' + i, 'Trecho: ' + a[0], a[1]));
        capturar(() => acoesDaFaixa(f.id)).slice(1).forEach((a, i) => por('fx-' + i, 'Faixa ' + (k + 1) + ': ' + a[0], a[1]));
      } else {
        const i = P.clipes.findIndex(c => c.id === ultimaCena);
        if (i >= 0 && abaAtual === 'linha') capturar(() => acoesDaCena(ultimaCena)).forEach((a, k) => por('cena-' + k, 'Cena ' + (i + 1) + ': ' + a[0], a[1]));
      }
      // apagar o projeto fica de fora: a um deslize de distância, é perigoso demais
      capturar(() => $('b-pr-acoes').onclick()).forEach((a, i) => { if (!a[2] && !/^Onde estou/.test(a[0])) por('pr-' + i, a[0], a[1]); });   // Onde estou já está no fim da lista
      if (P.clipes.length > 1) recolhido('b-emendas');
      recolhido('b-aud-ferramentas');
    } else if (telaAtual === 'clipe') {
      ['b-tocar', 'b-cursor-clipe', 'b-dividir', 'b-comecar-aqui', 'b-terminar-aqui', 'b-cena-ant', 'b-cena-prox', 'b-juntar-ant', 'b-juntar-prox', 'b-duplicar-cena', 'b-desc-clipe'].forEach(id => botao(id));
      recolhido('b-emenda-ant'); recolhido('b-emenda-prox');
      por('cl-desfazer', 'Desfazer a última mudança', () => { if (desfazer()) abrirClipe(iClipe); });
    } else if (telaAtual === 'audio') {
      document.querySelectorAll('#tela-audio button.principal, #tela-audio button.grande').forEach((el, i) => { if (i < 4 && el.id) botao(el.id); });
    }
    por('nav-onde', 'Onde estou', () => ondeEstou());
    por('nav-voltar', 'Tela anterior', () => window.voltarAndroid());
    return l;
  }

  // ---- a roda na página ----
  const css = document.createElement('style');
  css.textContent = [
    '#roda-btn { position: fixed; right: 12px; bottom: var(--roda-baixo, 132px); z-index: 6; width: 58px; height: 58px; min-height: 0; margin: 0; padding: 0; border-radius: 50%; display: none; align-items: center; justify-content: center; font-size: 1.6rem; color: var(--destaque); border: 2px solid var(--destaque); }',
    'body.roda-pagina #roda-btn { display: flex; }',
    'body.roda-esq #roda-btn { right: auto; left: 12px; }',
    '#roda-dialogo { width: min(96vw, 380px); padding: 10px 6px 16px; text-align: center; background: var(--fundo); color: var(--texto); border: 2px solid var(--borda); border-radius: 22px; }',
    '#roda-dialogo::backdrop { background: rgba(0,0,0,0.65); }',
    '#roda-anel { position: relative; width: min(84vw, 340px); aspect-ratio: 1; margin: 0 auto; }',
    '#roda-dialogo .roda-item, #roda-dialogo .roda-centro { position: absolute; width: 28%; height: auto; aspect-ratio: 1; min-height: 0; margin: 0; padding: 4px; border-radius: 50%; transform: translate(-50%, -50%); display: flex; align-items: center; justify-content: center; text-align: center; font-size: 0.66rem; line-height: 1.1; overflow: hidden; background: var(--botao); color: var(--texto); }',
    '#roda-dialogo .roda-item span { display: -webkit-box; -webkit-line-clamp: 4; -webkit-box-orient: vertical; overflow: hidden; }',
    '#roda-dialogo .roda-centro { left: 50%; top: 50%; width: 24%; font-size: 0.85rem; border-color: var(--destaque); }'
  ].join('\n');
  document.head.appendChild(css);
  const btn = document.createElement('button');
  btn.id = 'roda-btn'; btn.type = 'button'; btn.setAttribute('aria-label', 'Ações'); btn.setAttribute('aria-haspopup', 'dialog');
  btn.innerHTML = '<span aria-hidden="true">★</span>';
  const dlg = document.createElement('dialog');
  dlg.id = 'roda-dialogo'; dlg.setAttribute('aria-labelledby', 'roda-titulo');
  dlg.innerHTML = '<h2 id="roda-titulo" tabindex="-1">Ações</h2><div id="roda-anel"></div>';
  document.body.append(btn, dlg);
  const anel = dlg.querySelector('#roda-anel');
  let lista = [], pagina = 0;

  function desenhar(foco) {
    const porPagina = lista.length > 8 ? 7 : 8, paginas = Math.max(1, Math.ceil(lista.length / porPagina));
    pagina %= paginas;
    const itens = lista.slice(pagina * porPagina, (pagina + 1) * porPagina);
    if (paginas > 1) itens.push({ id: 'mais', nome: 'Mais ações (parte ' + (pagina + 1) + ' de ' + paginas + ')', fica: true, fazer: () => { pagina++; } });
    anel.textContent = '';
    itens.forEach((a, i) => {
      const ang = (-90 + 360 / itens.length * i) * Math.PI / 180;
      const x = document.createElement('button'), t = document.createElement('span');
      x.type = 'button'; x.className = 'roda-item'; x.dataset.id = a.id; t.textContent = a.nome; x.appendChild(t);
      x.style.left = (50 + 36 * Math.cos(ang)).toFixed(1) + '%'; x.style.top = (50 + 36 * Math.sin(ang)).toFixed(1) + '%';
      x.onclick = () => {
        if (a.fica) { a.fazer(); if (a.id !== 'mais') lista = acoesAgora(); desenhar(a.id); return; }
        dlg.close(); setTimeout(a.fazer, 140);
      };
      anel.appendChild(x);
    });
    const c = document.createElement('button');
    c.type = 'button'; c.className = 'roda-centro'; c.textContent = 'Fechar';
    c.onclick = () => { dlg.close(); if (!nativa) btn.focus(); };
    anel.appendChild(c);
    const alvo = foco && anel.querySelector('[data-id="' + foco + '"]');
    if (alvo) alvo.focus();
  }
  function abrir() {
    if (dlg.open) return;
    lista = acoesAgora(); pagina = 0;
    desenhar();
    dlg.showModal();
    setTimeout(() => $('roda-titulo').focus(), 80);
  }
  btn.onclick = abrir;
  const voltarDeAntes = window.voltarAndroid;
  window.voltarAndroid = () => { if (dlg.open) { dlg.close(); return true; } return voltarDeAntes(); };

  // ---- botão nativo e ajustes ----
  let ultimoEnvio = '';
  function aplicar() {
    // fora das telas da roda, ou com qualquer janela aberta, o botão some (não pode cobrir diálogo)
    const mostra = ligada() && TELAS.includes(telaAtual) && !enxuta() && !document.querySelector('dialog[open]');
    document.body.classList.toggle('roda-pagina', mostra && !nativa);
    document.body.classList.toggle('roda-esq', !!CFG.rodaEsq);
    document.body.classList.toggle('tela-limpa', limpa());
    // logo acima da barra de baixo do projeto, que muda de altura com as ferramentas e o tamanho da letra
    const baixo = Math.max(132, telaAtual === 'projeto' ? $('pr-barra').offsetHeight + 14 : 0);
    document.body.style.setProperty('--roda-baixo', baixo + 'px');
    volume();
    if (!nativa) return;
    const cs = getComputedStyle(document.documentElement);
    const j = JSON.stringify({ ligada: mostra, esq: !!CFG.rodaEsq, baixo, cor: cs.getPropertyValue('--botao'), borda: cs.getPropertyValue('--destaque'),
      acoes: mostra ? acoesAgora().map(a => ({ id: a.id, nome: a.nome })) : [] });
    if (j !== ultimoEnvio) { ultimoEnvio = j; A.rodaAtualizar(j); }
  }
  if (CFG.limpa === undefined) CFG.limpa = leitorLigado;   // com leitor de tela, começa recolhida
  $('cf-limpa').checked = !!CFG.limpa;
  $('cf-limpa').onchange = () => {
    CFG.limpa = $('cf-limpa').checked; salvar(); aplicar();
    anunciar(!CFG.limpa ? 'Tela limpa desligada: os botões voltaram.' : ligada() ? 'Tela limpa ligada: o que se usa de vez em quando fica no botão Ações.' : 'Tela limpa só funciona com o botão Ações ligado, em Roda de ações.');
  };
  $('cf-roda').checked = ligada(); $('cf-roda-esq').checked = !!CFG.rodaEsq;
  $('cf-roda').onchange = () => { CFG.roda = $('cf-roda').checked; salvar(); aplicar(); anunciar(CFG.roda ? 'Botão Ações ligado.' : 'Botão Ações desligado.'); };
  $('cf-roda-esq').onchange = () => { CFG.rodaEsq = $('cf-roda-esq').checked; salvar(); aplicar(); anunciar(CFG.rodaEsq ? 'Do lado esquerdo.' : 'Do lado direito.'); };
  aplicar();
  setInterval(() => { try { aplicar(); } catch (e) { console.error(e); } }, 700);

  window.Roda = {
    abrir, aplicar,
    acoes: () => acoesAgora().map(a => ({ id: a.id, nome: a.nome })),
    /** Chamado pelo botão nativo (menu de ações do TalkBack). */
    fazer: id => { const a = acoesAgora().find(x => x.id === id); if (a) a.fazer(); else anunciar('Essa ação não está mais disponível aqui.'); }
  };
})();

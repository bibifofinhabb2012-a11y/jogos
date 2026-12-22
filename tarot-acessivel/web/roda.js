// Roda de ações (Experimentos, chave "roda"): um botão só, "Ações", que junta o que cada tela sabe fazer.
// Quem enxerga toca e vê a roda em círculo. No TalkBack, o botão nativo do Android (RodaAcoes.java) tem as mesmas
// ações no menu de ações do leitor (passar o dedo para cima ou para baixo no botão). Aqui no navegador, e se o nativo
// faltar, o botão fica na página.
// Barra (input range): Avançar, Voltar, passo maior e menor, ir ao fim; botões de volume andam a barra enquanto ela
// tem o foco. O passo de cada barra fica guardado em CFG.lab.rodaDados.
(() => {
  const lab = (k) => !!(window.labAtivo && window.labAtivo(k));
  const nativa = !!(A.rodaNativa && A.rodaNativa());
  const dd = () => {
    if (!CFG.lab) CFG.lab = {};
    if (!CFG.lab.rodaDados) CFG.lab.rodaDados = { passos: {} };
    if (!CFG.lab.rodaDados.passos) CFG.lab.rodaDados.passos = {};
    return CFG.lab.rodaDados;
  };
  const limpa = (s) => String(s || '').replace(/\s+/g, ' ').trim();

  // ------------------------------------------------------------ passo das barras
  const casas = (n) => { const s = String(n), i = s.indexOf('.'); return i < 0 ? 0 : s.length - i - 1; };
  const num = (v, padrao) => { const n = parseFloat(v); return isFinite(n) ? n : padrao; };
  function baseDe(el) { const b = num(el.step, 1); return b > 0 ? b : 1; }
  /** Lista de passos que a pessoa percorre: o passo da barra e seus múltiplos, sem passar de um quarto do intervalo. */
  function passosDe(el) {
    const min = num(el.min, 0), max = num(el.max, 100), base = baseDe(el), lim = Math.max(base, (max - min) / 4), c = casas(base);
    const l = [];
    [1, 2, 5, 10, 20, 50].forEach((m) => { const v = Number((base * m).toFixed(c)); if (v <= lim && l.indexOf(v) < 0) l.push(v); });
    return l.length ? l : [base];
  }
  function idBarra(el) { return el.id || el.getAttribute('name') || ('barra' + [...document.querySelectorAll('input[type=range]')].indexOf(el)); }
  function passoAtual(el) {
    const l = passosDe(el), g = dd().passos[idBarra(el)];
    return l.indexOf(g) >= 0 ? g : l[0];
  }
  function nomeDaBarra(el) {
    const al = limpa(el.getAttribute('aria-label')); if (al) return al;
    const l = el.labels && el.labels[0];
    if (l) return limpa(l.getAttribute('data-rotulo') || l.textContent).slice(0, 60);
    return 'Barra';
  }
  const textoValor = (el) => limpa(el.getAttribute('aria-valuetext')) || String(el.value);
  let eu = false; // evento criado por nós: não falar duas vezes
  function colocar(el, valor) {
    eu = true;
    try { el.value = String(valor); el.dispatchEvent(new Event('input', { bubbles: true })); el.dispatchEvent(new Event('change', { bubbles: true })); } finally { eu = false; }
  }
  /** Anda a barra um passo (dir 1 ou -1) e fala o valor novo e o passo. */
  function mudar(el, dir) {
    const min = num(el.min, 0), max = num(el.max, 100), p = passoAtual(el), c = Math.max(casas(baseDe(el)), casas(p));
    const antes = num(el.value, min);
    const v = Math.max(min, Math.min(max, Number((antes + dir * p).toFixed(c))));
    if (v === antes) { falar(dir > 0 ? 'No máximo, ' + textoValor(el) + '.' : 'No mínimo, ' + textoValor(el) + '.', true); return; }
    colocar(el, v);
    falar(textoValor(el) + ', passo ' + p, true);
  }
  function irAoFim(el, fim) {
    const alvo = fim ? num(el.max, 100) : num(el.min, 0);
    if (num(el.value, alvo) === alvo) { falar((fim ? 'Já está no máximo, ' : 'Já está no mínimo, ') + textoValor(el) + '.', true); return; }
    colocar(el, alvo); falar((fim ? 'No máximo, ' : 'No mínimo, ') + textoValor(el) + '.', true);
  }
  function mudarPasso(el, dir) {
    const l = passosDe(el), i = Math.max(0, l.indexOf(passoAtual(el))), j = i + dir;
    if (j < 0 || j >= l.length) { falar(dir > 0 ? 'Este já é o maior passo, ' + l[i] + '.' : 'Este já é o menor passo, ' + l[i] + '.', true); return; }
    dd().passos[idBarra(el)] = l[j]; salvarCfg();
    falar('Passo ' + l[j], true);
  }

  // ------------------------------------------------------------ o que cada tela oferece
  // Botões que já existem na página e viram ação. esconde: some da página quando "Esconder botões que já estão na roda" está ligado.
  const TABELA = [
    { tela: 'inicio', id: 'b-combo', ic: 'estrela' },
    { tela: 'mesa', id: 'm-proxima', ic: 'carta' },
    { tela: 'mesa', id: 'm-todas', ic: 'cartas' },
    { tela: 'mesa', id: 'm-trocar', ic: 'troca', esconde: true },
    { tela: 'mesa', id: 'lab-grav', ic: 'mic' },
    { tela: 'mesa', id: 'm-mandar', ic: 'enviar' },
    { tela: 'mesa', id: 'm-guardar', ic: 'salvar' },
    { tela: 'mesa', id: 'm-nova', ic: 'refazer', esconde: true },
    { sel: '.lab-desfazer', k: 'desfazer', ic: 'desfazer', esconde: true }
  ];
  const ICONES = {
    mais: '<path d="M12 5v14M5 12h14"/>', menos: '<path d="M5 12h14"/>',
    avancar: '<path d="M5 12h14M13 6l6 6-6 6"/>', voltar: '<path d="M19 12H5M11 6l-6 6 6 6"/>',
    fim: '<path d="M6 6l6 6-6 6M13 6l6 6-6 6"/>', inicio: '<path d="M18 6l-6 6 6 6M11 6l-6 6 6 6"/>',
    casa: '<path d="M4 11l8-7 8 7v9H4z"/>', voz: '<path d="M5 10v4h4l5 4V6l-5 4zM18 9a4 4 0 010 6"/>',
    carta: '<rect x="7" y="4" width="10" height="16" rx="2"/>', cartas: '<rect x="4" y="6" width="9" height="14" rx="2"/><rect x="11" y="4" width="9" height="14" rx="2"/>',
    troca: '<path d="M5 8h13l-3-3M19 16H6l3 3"/>', mic: '<rect x="9" y="4" width="6" height="10" rx="3"/><path d="M6 11a6 6 0 0012 0M12 17v3"/>',
    enviar: '<path d="M4 12l16-8-6 16-3-7z"/>', salvar: '<path d="M12 4v10M7 10l5 5 5-5M5 19h14"/>',
    refazer: '<path d="M5 12a7 7 0 112 5M5 6v6h6"/>', desfazer: '<path d="M9 8H5V4M5 8a8 8 0 11-1 8"/>',
    pontos: '<circle cx="6" cy="12" r="1.6"/><circle cx="12" cy="12" r="1.6"/><circle cx="18" cy="12" r="1.6"/>',
    fechar: '<path d="M6 6l12 12M18 6L6 18"/>', estrela: '<path d="M12 3l2.5 5.3 5.7.8-4.1 4 1 5.7-5.1-2.7-5.1 2.7 1-5.7-4.1-4 5.7-.8z"/>'
  };
  const svg = (ic) => '<svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true" focusable="false">' + (ICONES[ic] || ICONES.estrela) + '</svg>';

  // disponível = a pessoa poderia usar o botão agora (mesmo que a roda o esteja escondendo da página)
  function disponivel(el) {
    if (!el || el.disabled) return false;
    const b = document.body, tinha = b.classList.contains('roda-esconde');
    if (tinha) b.classList.remove('roda-esconde');
    const ok = !el.closest('[hidden]') && (el.getClientRects().length > 0 || !!el.closest('dialog:not([open])'));
    if (tinha) b.classList.add('roda-esconde');
    return ok;
  }
  let ultimaBarra = null;
  function barraAtual() {
    const e = document.activeElement;
    if (e && e.type === 'range' && disponivel(e)) ultimaBarra = e;
    return ultimaBarra && ultimaBarra.isConnected && disponivel(ultimaBarra) ? ultimaBarra : null;
  }
  const barraFocada = () => { const e = document.activeElement; return e && e.type === 'range' && disponivel(e) ? e : null; };

  function acoesAgora() {
    const l = [], tela = $('tela-' + telaAtual);
    const b = barraAtual();
    if (b) {
      const p = passoAtual(b), ps = passosDe(b), ctx = nomeDaBarra(b);
      l.push({ id: 'barra-mais', nome: 'Avançar ' + p, ctx, ic: 'avancar', fica: true, fazer: () => mudar(b, 1) });
      l.push({ id: 'barra-menos', nome: 'Voltar ' + p, ctx, ic: 'voltar', fica: true, fazer: () => mudar(b, -1) });
      if (ps.length > 1) {
        l.push({ id: 'passo-mais', nome: 'Passo maior (agora ' + p + ')', ctx, ic: 'mais', fica: true, fazer: () => mudarPasso(b, 1) });
        l.push({ id: 'passo-menos', nome: 'Passo menor (agora ' + p + ')', ctx, ic: 'menos', fica: true, fazer: () => mudarPasso(b, -1) });
      }
      l.push({ id: 'barra-max', nome: 'Ir ao máximo', ctx, ic: 'fim', fica: true, fazer: () => irAoFim(b, true) });
      l.push({ id: 'barra-min', nome: 'Ir ao mínimo', ctx, ic: 'inicio', fica: true, fazer: () => irAoFim(b, false) });
    }
    const vistos = new Set();
    const botao = (el, id, ic) => {
      if (!el || vistos.has(el) || !disponivel(el)) return;
      const nome = limpa(el.textContent).slice(0, 70);
      if (!nome) return;
      vistos.add(el);
      l.push({ id, nome, ic, fazer: () => el.click() });
    };
    TABELA.forEach((t) => {
      if (t.tela && t.tela !== telaAtual) return;
      const el = t.id ? $(t.id) : (tela && tela.querySelector(t.sel));
      botao(el, 't-' + (t.id || t.k), t.ic);
    });
    // os botões principais da tela (até 3), para qualquer tela
    if (tela) [...tela.querySelectorAll('button.principal')].filter((el) => !el.closest('dialog')).slice(0, 3).forEach((el, i) => botao(el, 'p-' + i, 'estrela'));
    if (telaAtual !== 'inicio') {
      l.push({ id: 'nav-voltar', nome: 'Tela anterior', ic: 'voltar', fazer: () => voltar() });
      l.push({ id: 'nav-inicio', nome: 'Ir para o início', ic: 'casa', fazer: () => ir('inicio') });
    }
    l.push({ id: 'nav-onde', nome: 'Ouvir onde estou', ic: 'voz', fazer: () => {
      const h = tela && tela.querySelector('h1, h2');
      falar('Você está em ' + (h ? limpa(h.textContent) : telaAtual) + '.', true);
    } });
    return l;
  }

  // ------------------------------------------------------------ a roda na página
  const css = document.createElement('style');
  css.textContent = [
    'body.roda-ligada { padding-bottom: 5rem; }',
    '#roda-btn { position: fixed; right: 0.8rem; bottom: calc(4.6rem + env(safe-area-inset-bottom, 0px)); z-index: 7; width: 3.6rem; height: 3.6rem; min-height: 0; margin: 0; padding: 0; border-radius: 50%; display: none; align-items: center; justify-content: center; background: var(--botao); color: var(--texto); border: 2px solid var(--borda); box-shadow: 0 3px 10px rgba(0,0,0,0.45); }',
    'body.roda-esq #roda-btn { right: auto; left: 0.8rem; }',
    'body.roda-ligada:not(.roda-nativa) #roda-btn { display: flex; }',
    'body.roda-esconde .na-roda { display: none !important; }',
    '#roda-dialogo { padding: 0.6rem 0.4rem 1rem; text-align: center; }',
    '#roda-dialogo::backdrop { background: rgba(0,0,0,0.62); }',
    '#roda-titulo { margin: 0.2rem 0 0.4rem; font-size: 1.1rem; }',
    '#roda-anel { position: relative; width: min(84vw, 340px); aspect-ratio: 1; margin: 0 auto; border-radius: 50%; border: 1px dashed color-mix(in srgb, var(--borda) 50%, transparent); }',
    '#roda-dialogo .roda-item { position: absolute; width: 27%; aspect-ratio: 1; min-height: 0; margin: 0; padding: 0.15rem; border-radius: 50%; flex-direction: column; justify-content: center; align-items: center; gap: 0.1rem; text-align: center; font-size: 0.66rem; line-height: 1.05; transform: translate(-50%, -50%); background: var(--botao); color: var(--texto); }',
    '#roda-dialogo .roda-item span { display: -webkit-box; -webkit-line-clamp: 3; -webkit-box-orient: vertical; overflow: hidden; }',
    '#roda-dialogo .roda-centro { position: absolute; left: 50%; top: 50%; width: 22%; aspect-ratio: 1; min-height: 0; margin: 0; padding: 0; border-radius: 50%; transform: translate(-50%, -50%); justify-content: center; background: var(--botao2); }',
    '#roda-legenda { min-height: 2.6em; margin: 0.6rem 0.4rem 0; font-size: 0.95rem; }'
  ].join('\n');
  document.head.appendChild(css);

  const btn = document.createElement('button');
  btn.id = 'roda-btn'; btn.type = 'button'; btn.setAttribute('aria-label', 'Ações'); btn.setAttribute('aria-haspopup', 'dialog');
  btn.innerHTML = svg('estrela').replace('width="24" height="24"', 'width="28" height="28"');
  document.body.appendChild(btn);

  const dlg = document.createElement('dialog');
  dlg.id = 'roda-dialogo'; dlg.setAttribute('aria-labelledby', 'roda-titulo');
  dlg.innerHTML = '<h2 id="roda-titulo" tabindex="-1">Ações</h2><div id="roda-anel"></div><p id="roda-legenda" aria-hidden="true"></p>';
  document.body.appendChild(dlg);
  const anel = dlg.querySelector('#roda-anel'), legenda = dlg.querySelector('#roda-legenda');
  let lista = [], pagina = 0, anterior = null;

  function desenhar(foco) {
    const total = lista.length, porPag = total > 8 ? 7 : 8, paginas = Math.max(1, Math.ceil(total / porPag));
    pagina = ((pagina % paginas) + paginas) % paginas;
    const itens = lista.slice(pagina * porPag, pagina * porPag + porPag).slice();
    if (paginas > 1) itens.push({ id: 'mais-acoes', nome: 'Mais ações (parte ' + (pagina + 1) + ' de ' + paginas + ')', ic: 'pontos', fica: true, fazer: () => { pagina += 1; desenhar('mais-acoes'); } });
    anel.innerHTML = '';
    const b = barraAtual();
    dlg.querySelector('#roda-titulo').textContent = b ? 'Ações: ' + nomeDaBarra(b) : 'Ações';
    itens.forEach((a, i) => {
      const ang = (-90 + (360 / itens.length) * i) * Math.PI / 180;
      const x = document.createElement('button'); x.type = 'button'; x.className = 'roda-item'; x.dataset.id = a.id;
      x.style.left = (50 + 37 * Math.cos(ang)).toFixed(2) + '%'; x.style.top = (50 + 37 * Math.sin(ang)).toFixed(2) + '%';
      x.innerHTML = svg(a.ic) + '<span></span>'; x.querySelector('span').textContent = a.nome;
      x.setAttribute('aria-label', a.ctx ? a.nome + ', ' + a.ctx : a.nome);
      const mostrar = () => { legenda.textContent = a.ctx ? a.nome + ' (' + a.ctx + ')' : a.nome; };
      x.addEventListener('focus', mostrar); x.addEventListener('pointerenter', mostrar);
      x.onclick = () => executar(a);
      anel.appendChild(x);
    });
    const c = document.createElement('button'); c.type = 'button'; c.className = 'roda-centro'; c.innerHTML = svg('fechar'); c.setAttribute('aria-label', 'Fechar as ações');
    c.onclick = () => dlg.close('fechar');
    anel.appendChild(c);
    if (foco) { const alvo = anel.querySelector('[data-id="' + foco + '"]'); if (alvo) alvo.focus(); }
  }
  function executar(a) {
    if (a.fica) { a.fazer(); lista = acoesAgora(); desenhar(a.id); return; }
    dlg.close('feito');
    setTimeout(a.fazer, 140);
  }
  function abrir() {
    if (dlg.open) return;
    lista = acoesAgora(); pagina = 0;
    anterior = dialogoAberto;
    desenhar();
    dlg.returnValue = '';
    dlg.onclose = () => { dialogoAberto = anterior; const b = barraAtual(); if (b && dlg.returnValue === 'feito') try { b.focus(); } catch (e) { /* sumiu */ } else if (dlg.returnValue === 'fechar' || !dlg.returnValue) btn.focus(); };
    dialogoAberto = dlg;
    dlg.showModal();
    setTimeout(() => { dlg.querySelector('#roda-titulo').focus(); }, 80);
    falar(lista.length + (lista.length === 1 ? ' ação' : ' ações') + '.');
  }
  btn.onclick = abrir;
  dlg.addEventListener('click', (e) => { if (e.target === dlg) dlg.close('fechar'); }); // toque fora fecha

  // ------------------------------------------------------------ botão nativo do Android (menu de ações do TalkBack)
  let ultimoEnvio = '';
  function enviarNativo() {
    if (!A.rodaAtualizar) return;
    const cs = getComputedStyle(document.documentElement);
    const dados = {
      ligada: lab('roda'), esq: lab('rodaEsquerda'),
      cor: limpa(cs.getPropertyValue('--botao')), borda: limpa(cs.getPropertyValue('--borda')),
      acoes: lab('roda') ? acoesAgora().slice(0, 16).map((a) => ({ id: a.id, nome: a.ctx ? a.nome + ', ' + a.ctx : a.nome })) : []
    };
    const j = JSON.stringify(dados);
    if (j === ultimoEnvio) return;
    ultimoEnvio = j; try { A.rodaAtualizar(j); } catch (e) { /* ponte velha */ }
  }

  // ------------------------------------------------------------ classes, volume, fala das barras, dica
  function aplicar() {
    const b = document.body, liga = lab('roda');
    b.classList.toggle('roda-ligada', liga);
    b.classList.toggle('roda-nativa', nativa);
    b.classList.toggle('roda-esq', liga && lab('rodaEsquerda'));
    b.classList.toggle('roda-esconde', liga && lab('rodaEsconde'));
    TABELA.forEach((t) => {
      if (!t.esconde) return;
      const el = t.id ? $(t.id) : document.querySelector(t.sel);
      if (el) el.classList.add('na-roda');
    });
    document.querySelectorAll('.lab-desfazer').forEach((el) => el.classList.add('na-roda'));
    sincronizarVolume();
    enviarNativo();
  }
  let volumeEnviado = null; // null: não mexemos no volume (a mesa manda sozinha)
  function sincronizarVolume() {
    if (!A.teclasVolume) return;
    const ligada = lab('roda');
    if (!ligada && volumeEnviado === null) return;
    const mesa = telaAtual === 'mesa' && !mesaSoLeitura && CFG.teclasVolume !== 'nada';
    const v = mesa || (ligada && !!barraFocada());
    A.teclasVolume(v);
    volumeEnviado = ligada ? v : null;
  }
  const volumeOriginal = window.teclaVolume;
  window.teclaVolume = (t) => {
    const b = lab('roda') ? barraFocada() : null;
    if (b) { mudar(b, t === 'cima' ? 1 : -1); return; }
    if (volumeOriginal) volumeOriginal(t);
  };

  let falaRelogio = 0;
  document.addEventListener('input', (e) => {
    const el = e.target;
    if (eu || !lab('roda') || !el || el.type !== 'range') return;
    clearTimeout(falaRelogio);
    falaRelogio = setTimeout(() => falar(textoValor(el) + ', passo ' + passoAtual(el)), 160);
  });
  document.addEventListener('focusin', (e) => {
    const el = e.target;
    if (!lab('roda')) return;
    sincronizarVolume();
    if (!el || el.type !== 'range') return;
    ultimaBarra = el;
    enviarNativo();
    if (!dd().dicaVista) {
      setTimeout(() => {
        if (document.activeElement !== el) return;
        dd().dicaVista = true; salvarCfg();
        falar('Esta barra tem ações. Use os botões de volume para mudar o valor, ou o botão Ações para passo maior, menor e ir ao fim. Esta dica não repete.');
      }, 350);
    }
  });
  document.addEventListener('focusout', () => setTimeout(sincronizarVolume, 60));
  document.addEventListener('change', (e) => { if (e.target && /^lab-/.test(e.target.id || '')) aplicar(); });

  const irOriginal = ir;
  ir = function () { const r = irOriginal.apply(this, arguments); setTimeout(aplicar, 150); return r; };
  setInterval(aplicar, 1200);
  aplicar();

  window.Roda = {
    abrir, fechar: () => { if (dlg.open) dlg.close('fechar'); },
    acoes: () => acoesAgora().map((a) => ({ id: a.id, nome: a.nome, ctx: a.ctx || '' })),
    /** Chamado pelo botão nativo (menu de ações do TalkBack). */
    fazer: (id) => { const a = acoesAgora().find((x) => x.id === id); if (a) a.fazer(); else falar('Essa ação não está mais disponível aqui.', true); },
    passosDe, passoAtual, mudar, mudarPasso
  };
})();

'use strict';
// ---------- prévia fixa e linha do tempo desenhada, na tela do projeto ----------
// A agulha é um ponto no tempo do vídeo (ms) e a cena selecionada é sempre a que está embaixo dela.
// O desenho é escondido do leitor de tela. O que o leitor encontra são duas peças: a prévia (toca e pausa, com ações) e a
// linha do tempo (controle ajustável). No app elas são nativas (PecasVisuais.java); no navegador e no computador, são o
// botão #vp-previa e a barra #vp-agulha. Todo gesto (arrastar, pinça) tem o mesmo caminho por botão ou ação.
window.Visual = (() => {
  const nativa = !!(A && A.pecasAtualizar);
  const PASSOS = [100, 1000, 5000, 10000, 30000, 60000];
  const FOTOS_POR_CENA = 4, LADO_FOTO = 52;
  let agulha = 0, dentro = 0, selId = null, projId = null, ultimoNav = null, passoMs = 1000, zoom = 1;
  let porMs = 0;                 // pixels por ms no desenho atual
  let cenaMandada = '', abriuTocador = false, semEfeitos = false, erroFalado = '';
  let gesto = null, pintura = 0;

  const ligado = () => CFG.imagem === 'sim' && telaAtual === 'projeto' && !!P && P.clipes.length > 0;
  // no modo enxuto (enxuto.js) a agulha, o pedacinho de som e os cortes valem mesmo com a Imagem na tela desligada, sem desenho
  const enxuto = () => !!window.Enxuto && Enxuto.ligado();
  const ativo = () => ligado() || (enxuto() && telaAtual === 'projeto' && !!P && P.clipes.length > 0);
  const total = () => Math.round(duracaoProjeto(P));
  const indice = id => P.clipes.findIndex(c => c.id === id);
  const iSel = () => Math.max(0, indice(selId));
  const cenaSel = () => P.clipes[iSel()];
  const tocandoJa = () => projetoTocandoAgora && !emendaTocando && !projetoPausado;

  // ---------- agulha ----------
  function porAgulha(ms) {
    agulha = Math.max(0, Math.min(total(), Math.round(+ms || 0)));
    const o = cenaNoTempo(P, agulha);
    selId = P.clipes[o.i].id; dentro = o.dentro;
  }
  /** O projeto mudou (corte, cena movida, desfazer) ou a lista de cenas andou: a agulha acompanha a cena dela. */
  function acertar() {
    if (projId !== P.id) { projId = P.id; agulha = dentro = 0; selId = ultimoNav = null; zoom = 1; erroFalado = ''; semEfeitos = false; }
    const nav = navCenas.atualId, k = indice(nav);
    if (k >= 0 && nav !== ultimoNav && nav !== selId) porAgulha(Math.ceil(inicioDaCena(P, k)));
    else {
      const i = indice(selId);
      if (i >= 0) agulha = Math.ceil(inicioDaCena(P, i) + Math.min(dentro, duracaoFinal(P.clipes[i]) - (i === P.clipes.length - 1 ? 0 : 1)));
      porAgulha(agulha);
    }
    ultimoNav = nav;
  }
  /** A lista de cenas mostra a cena da agulha. Nunca mexe no foco: ele está na prévia ou na linha do tempo. */
  let sincronizando = false;
  function mostrarNaLista() {
    if (navCenas.sel || navCenas.atualId === selId) { ultimoNav = navCenas.atualId; return; }
    navCenas.atual(selId); ultimoNav = selId;
    if (abaAtual !== 'linha') return;
    sincronizando = true;
    try { navCenas.render(); } finally { sincronizando = false; }
  }
  /** Leva a agulha para ms. som: toca o pedacinho. arrastando: ainda não atualiza a lista. */
  function ir(ms, { som, arrastando } = {}) {
    if (!P || !P.clipes.length) return;
    porAgulha(ms);
    if (projetoTocandoAgora) {
      const alvo = agulha;
      if (tocandoJa() && A && A.projetoIrPara) { posProjeto = alvo; A.projetoIrPara(alvo); atualizarMini(); }
      else { posProjeto = alvo; pararProjetoInteiro(); porAgulha(alvo); }
    }
    if (!arrastando) mostrarNaLista();
    mostrarCena(som);
    pintar();
  }
  const falaPosicao = () => falarTempo(agulha) + ', cena ' + (iSel() + 1) + ' de ' + P.clipes.length;
  /** No navegador quem fala o valor novo é a própria barra; no app, a peça nativa não fala sozinha. */
  function irFalando(ms) {
    if (!ativo()) return;
    const antes = selId, alvo = Math.max(0, Math.min(total(), Math.round(ms))), parada = alvo === agulha;
    ir(alvo, { som: true });
    if (nativa) anunciar(falarTempo(agulha) + (selId !== antes ? ', cena ' + (iSel() + 1) : '') + (parada || agulha === 0 || agulha === total() ? ', limite' : '') + '.');
  }
  const passo = d => irFalando(agulha + d * passoMs);
  function mudarPasso(d) {
    const i = PASSOS.indexOf(passoMs) + d;
    if (i < 0 || i >= PASSOS.length) { anunciar('Já é o ' + (d > 0 ? 'maior' : 'menor') + ' passo, ' + nomePassoCorte(passoMs) + '.'); return; }
    passoMs = PASSOS[i]; pintar();
    anunciar('Passo de ' + nomePassoCorte(passoMs) + '.');
  }
  function irCena(d) {
    const j = iSel() + d;
    if (j < 0 || j >= P.clipes.length) { anunciar(d < 0 ? 'Já é a primeira cena.' : 'Já é a última cena.'); return; }
    ir(Math.ceil(inicioDaCena(P, j)), { som: true });
    anunciar('Cena ' + (j + 1) + ' de ' + P.clipes.length + ', ' + falarTempo(duracaoFinal(P.clipes[j])) + '.');
  }

  // ---------- a cena na prévia ----------
  /** Música, narração e faixas que soam em pos: arquivo, ponto do arquivo e volume (de 0 a 1). */
  function sonsAqui(pos) {
    const r = [];
    for (const s of sonsDoCursor(P)) {
      const t = s.trechos.find(x => pos >= x.entra && pos < x.entra + x.ocupa);
      if (!t || !t.uri) continue;
      const len = t.fim > t.ini ? t.fim - t.ini : t.ocupa;
      const baixo = (s.abaixar || []).some(a => pos >= a[0] && pos < a[1]);
      const volume = Math.min(1, s.volume / 100) * (baixo ? s.nivel : 1);
      if (volume > 0 && len > 0) r.push({ uri: t.uri, ms: Math.round(t.ini + (pos - t.entra) % len), volume });
    }
    return r.slice(0, 4);
  }
  const fotosGrandes = {};
  function mostrarCena(som) {
    if (!ativo() || projetoTocandoAgora || (!som && !ligado())) return;
    const c = cenaSel(), foto = !!c.imagem, caixa = $('vp-foto');
    caixa.hidden = !foto && !!A;
    caixa.lastChild.textContent = foto || !A ? (foto ? 'Foto, cena ' : 'Cena ') + (iSel() + 1) : '';
    if (foto && ligado() && A && A.miniaturaGaleria && fotosGrandes[c.uri] === undefined) fotosGrandes[c.uri] = A.miniaturaGaleria(c.uri, 640) || '';
    const src = foto ? fotosGrandes[c.uri] || '' : '';
    caixa.firstChild.hidden = !src; if (src && caixa.firstChild.src !== src) caixa.firstChild.src = src;
    if (src) caixa.lastChild.textContent = '';
    if (!A || ouvindoTrecho || !A.abrirTocador) return;   // o tocador está com um trecho de áudio: volta quando ele acabar
    const q = Math.round(dentro * vel(c)), efeitos = foto || semEfeitos || !ligado() ? '' : pedidoEfeitos(c);
    const chave = [c.id, c.uri, c.ini, c.fim, c.volume, vel(c), q, efeitos].join('|');
    if (!som && chave === cenaMandada) return;
    const mesma = cenaMandada.startsWith([c.id, c.uri, c.ini, c.fim].join('|') + '|');
    cenaMandada = chave; abriuTocador = true;
    const volume = c.temAudio === false ? 0 : Math.min(1, (c.volume === undefined ? 100 : c.volume) / 100);
    if (A.cenaPrevia) {
      A.cenaPrevia(JSON.stringify({ foto, uri: c.uri, ini: c.ini, fim: c.fim, vel: vel(c), volume, q, efeitos, tocar: !!som, sons: som ? sonsAqui(agulha) : [] }));
    } else if (foto) A.pausar();
    else {   // computador: só a cena, sem as faixas
      if (!mesma) { A.abrirTocador(c.uri, c.ini, c.fim, volume); A.velocidadeTocador(vel(c)); if (A.efeitosPrevia) A.efeitosPrevia(efeitos); }
      if (som) A.trecho(q, Math.min(duracaoClipe(c), q + 450 * vel(c))); else A.irPara(q);
    }
  }
  /** Ao sair da tela do projeto, o tocador da prévia fecha (a tela da cena abre o dela sozinha). */
  function largarTocador() {
    if (abriuTocador && telaAtual !== 'clipe' && A && A.fecharTocador) A.fecharTocador();
    abriuTocador = false; cenaMandada = '';
  }

  // ---------- ações ----------
  function tocar() {
    if (!ativo()) return;
    $('b-mini-tocar').onclick();
  }
  function parado() { if (projetoTocandoAgora) pararProjetoInteiro(); }
  function mexer(acao) {
    if (!ativo()) return;
    parado();
    const i = iSel(), n = P.clipes.length, r = mexerNoCursor(acao, agulha);
    desenharProjeto();
    if (acao === 'dividir' && P.clipes.length > n) ir(Math.ceil(inicioDaCena(P, i + 1)));   // fica na segunda parte
    else if (acao === 'terminar') ir(Math.min(r.pos, inicioDaCena(P, i) + duracaoFinal(P.clipes[i]) - 1));
    else ir(r.pos);
  }
  function onde() {
    const c = cenaSel(), sons = sonsAqui(agulha).length, mudo = c.imagem || c.temAudio === false || c.volume === 0;
    const m = marcadoresDe(P).find(x => Math.abs(x.pos - agulha) < 300);
    const textos = (c.textos || []).filter(t => { const q = dentro * vel(c); return q >= t.ini && (!t.dur || q < t.ini + t.dur); });
    anunciar('Agulha aos ' + falarTempo(agulha) + ' de ' + falarTempo(total()) + '. ' + descreverCena(iSel()) + ', a ' + falarTempo(dentro) + ' do começo dela. ' +
      'Aqui toca: ' + (mudo ? 'a cena não tem som' : 'som da cena') + (sons ? ' e ' + (sons === 1 ? '1 faixa de áudio' : sons + ' faixas de áudio') : ', nenhuma faixa de áudio') + '.' +
      (textos.length ? ' Texto na tela: ' + textos.map(t => t.texto).join('; ') + '.' : '') + (m ? ' ' + m.nome + ' aqui.' : ''));
  }
  /** Devolve o foco à ferramenta; recolhida pela Tela limpa, não mexe (o foco volta para o botão Ações, que é nativo). */
  const voltaPara = id => () => { const b = $(id); if (b && b.getClientRects().length) focarId(id); };
  function cortar() {
    parado();
    const i = iSel(), c = cenaSel(), falta = Math.max(0, duracaoFinal(c) - dentro);
    janelaAcoes('Cortar a cena ' + (i + 1) + ', com a agulha a ' + falarTempo(dentro) + ' do começo dela', [
      ['Começar a cena aqui (tira ' + falarTempo(dentro) + ' do começo)', () => mexer('comecar')],
      ['Terminar a cena aqui (tira ' + falarTempo(falta) + ' do fim)', () => mexer('terminar')],
      [c.imagem ? 'Mudar o tempo da foto' : 'Ajustar o começo e o fim por passos, ouvindo', () => abrirClipe(i, c.imagem ? 'b-foto-menos' : 'b-ini-menos')],
      ['Apagar a cena (o botão Desfazer traz de volta)', () => apagarCena(c.id), true]
    ], voltaPara('vp-cortar'));
  }
  function editar(foco, oque) {
    parado();
    if (oque && cenaSel().imagem) { anunciar('A cena ' + (iSel() + 1) + ' é uma foto, e foto não tem ' + oque + '.'); return; }
    abrirClipe(iSel(), foco);
  }
  function texto() {
    parado();
    const q = Math.min(Math.round(dentro * vel(cenaSel())), Math.max(0, duracaoClipe(cenaSel()) - 500));
    abrirClipe(iSel()); if (A && !C().imagem) A.irPara(q);
    abrirTexto(-1); textoEm = q;
    $('tx-quando').textContent = 'Começa em ' + falarTempo(q) + ' da cena.';
  }
  const FERRAMENTAS = [
    ['cortar', 'Cortar a cena', cortar], ['dividir', 'Dividir a cena na agulha', () => mexer('dividir')],
    ['volume', 'Volume da cena', () => editar('cl-volume', 'som')], ['velocidade', 'Velocidade da cena', () => editar('cl-velocidade', 'velocidade')],
    ['texto', 'Colocar um texto na agulha', texto], ['efeito', 'Efeitos da cena', () => editar('cl-filtro')]
  ];
  for (const [id, , fazer] of FERRAMENTAS) $('vp-' + id).onclick = () => { if (ligado()) fazer(); };

  const ACOES_PREVIA = () => [
    ['tocar', !projetoTocandoAgora ? 'Tocar' : projetoPausado ? 'Continuar' : 'Pausar', tocar],
    ['cena-ant', 'Cena anterior', () => irCena(-1)], ['cena-prox', 'Próxima cena', () => irCena(1)],
    ['dividir', 'Dividir aqui', () => mexer('dividir')], ['marcar', 'Pôr marcador', () => mexer('marcar')], ['onde', 'Onde estou', onde]
  ];
  const ACOES_LINHA = () => [
    ['passo-mais', 'Passo maior, agora ' + nomePassoCorte(passoMs), () => mudarPasso(1)], ['passo-menos', 'Passo menor', () => mudarPasso(-1)],
    ['zoom-mais', 'Aproximar o desenho da linha', () => mudarZoom(1)], ['zoom-menos', 'Afastar o desenho da linha', () => mudarZoom(-1)]
  ];
  const fazer = id => {
    if (!ativo()) return;
    const a = [...ACOES_PREVIA(), ...ACOES_LINHA()].find(x => x[0] === id);
    if (a) a[2]();
  };
  const janela = (titulo, acoes, foco) => janelaAcoes(titulo, acoes.map(a => [a[1], a[2]]), () => focarId(foco));

  // ---------- zoom ----------
  const largura = () => $('vp-rolagem').clientWidth || 1;
  const zoomMax = () => Math.max(4, total() * 0.12 / largura());   // até 120 pixels por segundo
  /** Muda o zoom mantendo parado na tela o instante que está em x (padrão: a agulha). */
  function porZoom(z, x) {
    const r = $('vp-rolagem');
    const ms = x === undefined ? agulha : (r.scrollLeft + x) / porMs;
    if (x === undefined) x = Math.max(0, Math.min(largura(), agulha * porMs - r.scrollLeft));
    zoom = Math.max(1, Math.min(zoomMax(), z));
    desenhar();
    r.scrollLeft = ms * porMs - x;
  }
  function mudarZoom(d) {
    const antes = zoom;
    porZoom(d > 0 ? zoom * 1.6 : zoom / 1.6);
    anunciar(zoom === antes ? (d > 0 ? 'Já está no mais perto.' : 'A linha já aparece inteira.') : zoom === 1 ? 'Linha inteira na tela.' : 'Linha ' + String(Math.round(zoom * 10) / 10).replace('.', ',') + ' vezes maior.');
  }

  // ---------- desenho ----------
  const el = (classe, x, w, texto) => {
    const d = document.createElement('div'); d.className = classe;
    if (x !== undefined) d.style.left = x.toFixed(1) + 'px';
    if (w !== undefined) d.style.width = Math.max(2, w).toFixed(1) + 'px';
    if (texto) d.textContent = texto;
    return d;
  };
  const tipoFaixa = f => f.origemLegado === 'musica' ? 'musica' : f.origemLegado === 'narracao' || f.abaixar ? 'narracao' : 'sons';
  const chaveMini = c => 'linha:' + chaveFotos(c);
  function linhas() {
    const t = total(), faixas = faixasDe(P).map(f => ({ f, vaos: vaosFaixa(f, t).filter(v => v.ocupa > 20) })).filter(x => x.vaos.length);
    return { faixas, textos: P.clipes.some(c => (c.textos || []).length) };
  }
  function desenhar() {
    if (!ligado()) return;
    const cx = $('vp-conteudo'), t = Math.max(1, total()), W = largura() * zoom;
    porMs = W / t;
    cx.textContent = ''; cx.style.width = W + 'px';
    // régua
    const reg = el('vp-regua'), de = [500, 1000, 2000, 5000, 10000, 15000, 30000, 60000, 120000, 300000, 600000, 1800000].find(p => p * porMs >= 56) || 3600000;
    for (let m = 0; m < t && (m === 0 || (t - m) * porMs > 30); m += de) reg.appendChild(el('vp-traco', m * porMs, undefined, de < 1000 && m % 1000 ? '' : relogio(m)));
    for (const m of marcadoresDe(P)) if (m.pos <= t) reg.appendChild(el('vp-marca', m.pos * porMs));
    cx.appendChild(reg);
    // cenas
    const cenas = el('vp-cenas'), pista = el('vp-pista vp-textos'); let x = 0;
    P.clipes.forEach((c, i) => {
      const w = duracaoFinal(c) * porMs, d = el('vp-cena' + (c.imagem ? ' vp-foto' : '') + (c.id === selId ? ' sel' : ''), x, w);
      d.dataset.i = i;
      const fotos = c.imagem ? [miniFoto(c)] : miniFotos[chaveMini(c)] || [], n = Math.min(40, Math.max(1, Math.round(w / LADO_FOTO)));
      if (fotos.some(Boolean)) for (let k = 0; k < n; k++) {
        const im = document.createElement('img'), src = fotos[Math.min(fotos.length - 1, Math.floor(k * fotos.length / n))];
        im.alt = ''; if (src) im.src = src; d.appendChild(im);
      }
      if (w > 16) d.appendChild(el('vp-num', undefined, undefined, String(i + 1)));
      if (w > 66) d.appendChild(el('vp-dur', undefined, undefined, relogio(duracaoFinal(c))));
      if (c.id === selId) for (const b of ['ini', 'fim']) { const a = el('vp-borda ' + b); a.dataset.borda = b; d.appendChild(a); }
      cenas.appendChild(d);
      for (const tx of c.textos || []) {
        const a = Math.max(0, tx.ini) / vel(c), f = tx.dur ? Math.min(duracaoFinal(c), a + tx.dur / vel(c)) : duracaoFinal(c);
        if (f > a) pista.appendChild(el('vp-barra', x + a * porMs, (f - a) * porMs, tx.texto));
      }
      x += w;
    });
    cx.appendChild(cenas);
    const { faixas, textos } = linhas();
    if (textos) cx.appendChild(pista);
    for (const { f, vaos } of faixas) {
      const p = el('vp-pista vp-' + tipoFaixa(f));
      for (const v of vaos) { const fo = fonteDe(P, v.t.fonte); p.appendChild(el('vp-barra', (v.t.entra || 0) * porMs, v.ocupa * porMs, f.nome || (fo ? fo.nome : ''))); }
      cx.appendChild(p);
    }
    cx.appendChild(el('vp-agulha-desenho'));
    pedirMiniaturas();
    pintar();
  }
  /** Só o que muda com a agulha: posição, tempo, cena marcada e as peças do leitor de tela. */
  function pintar() {
    if (!ligado()) { mandarPecas(); return; }
    const cx = $('vp-conteudo'), ag = cx.querySelector('.vp-agulha-desenho'), x = agulha * porMs, r = $('vp-rolagem'), t = total();
    if (ag) ag.style.transform = 'translateX(' + x.toFixed(1) + 'px)';
    if (zoom > 1 && !gesto && (x < r.scrollLeft + 24 || x > r.scrollLeft + largura() - 24)) r.scrollLeft = x - largura() * (tocandoJa() ? 0.15 : 0.5);
    const marcada = cx.querySelector('.vp-cena.sel'), i = iSel();
    if (!marcada || +marcada.dataset.i !== i) {
      if (marcada) { marcada.classList.remove('sel'); marcada.querySelectorAll('.vp-borda').forEach(b => b.remove()); }
      const nova = cx.querySelector('.vp-cena[data-i="' + i + '"]');
      if (nova) { nova.classList.add('sel'); for (const b of ['ini', 'fim']) { const a = el('vp-borda ' + b); a.dataset.borda = b; nova.appendChild(a); } }
    }
    $('vp-tempo').textContent = relogio(agulha) + ' / ' + relogio(t);
    $('pl-play').hidden = tocandoJa();
    // peças da página (navegador e computador)
    const s = $('vp-agulha');
    s.max = t; s.value = agulha; s.setAttribute('aria-valuetext', falaPosicao());
    $('vp-previa').setAttribute('aria-label', nomePrevia());
    $('vp-previa').dataset.icone = '';
    mandarPecas();
  }
  const nomePrevia = () => 'Prévia, cena ' + (iSel() + 1) + ' de ' + P.clipes.length + ', ' + falarTempo(tocandoJa() ? Math.round(agulha / 1000) * 1000 : agulha) + (tocandoJa() ? ', tocando' : projetoTocandoAgora && projetoPausado ? ', pausada' : '');

  // ---------- miniaturas: uma cena por vez, porque o app só atende o último pedido ----------
  let pedindo = null, esperaMini = 0;
  function miniFoto(c) {
    const k = 'foto:' + c.uri;
    if (miniFotos[k] === undefined && A && A.miniaturaGaleria) miniFotos[k] = [A.miniaturaGaleria(c.uri, 160) || ''];
    return (miniFotos[k] || [''])[0];
  }
  function pedirMiniaturas() {
    if (pedindo || !ligado() || !A || !A.miniaturas) return;
    const c = P.clipes.find(x => !x.imagem && x.uri && !miniFotos[chaveMini(x)]);
    if (!c) return;
    pedindo = chaveMini(c);
    clearTimeout(esperaMini);
    esperaMini = setTimeout(() => { if (pedindo) { miniFotos[pedindo] = miniFotos[pedindo] || ['']; pedindo = null; pedirMiniaturas(); } }, 6000);   // sem resposta: segue sem foto
    A.miniaturas(pedindo, c.uri, c.ini, c.fim, FOTOS_POR_CENA);
  }
  {
    const antes = window.miniaturas;
    window.miniaturas = (k, lista) => { antes(k, lista); if (k !== pedindo) return; pedindo = null; clearTimeout(esperaMini); if (!gesto) desenhar(); };
  }

  // ---------- peças nativas do TalkBack ----------
  let ultimasPecas = '', faladoEm = 0;
  function mandarPecas() {
    const en = enxuto();
    if (en) Enxuto.pintar();
    if (!nativa) return;
    let j = '';
    if (en) { if (!document.querySelector('dialog[open]')) j = Enxuto.pecas(); }
    else if (ligado() && !document.querySelector('dialog[open]')) {   // janela aberta: as peças saem de cima dela
      // tocando, o texto só muda na troca de cena ou a cada 5 segundos, para o leitor não ficar relendo
      const chaveCena = selId + tocandoJa();
      if (tocandoJa() && ultimasPecas && mandarPecas.cena === chaveCena && Date.now() - faladoEm < 5000) return;
      mandarPecas.cena = chaveCena; faladoEm = Date.now();
      const d = window.devicePixelRatio || 1;
      const area = e => { const r = e.getBoundingClientRect(); return { x: Math.round(r.left * d), y: Math.round(r.top * d), w: Math.round(r.width * d), h: Math.round(r.height * d) }; };
      const lista = l => l.map(a => ({ id: a[0], nome: a[1] }));
      const acoes = ACOES_PREVIA();
      j = JSON.stringify({
        previa: Object.assign(area($('vp-previa')), { nome: nomePrevia(), clique: acoes[0][1].toLowerCase(), acoes: lista(acoes) }),
        linha: Object.assign(area($('vp-faixa')), { nome: 'Linha do tempo, cena ' + (iSel() + 1) + ' de ' + P.clipes.length, estado: falarTempo(agulha) + ' de ' + falarTempo(total()),
          clique: 'ver as ações da cena', max: total(), pos: agulha, acoes: lista(ACOES_LINHA()) })
      });
    }
    if (j !== ultimasPecas) { ultimasPecas = j; A.pecasAtualizar(j); }
  }

  // ---------- dedo e mouse na linha ----------
  const rol = $('vp-rolagem'), dedosLinha = new Map();
  const tempoEm = x => (x - rol.getBoundingClientRect().left + rol.scrollLeft) / porMs;
  function comecarPinca() {
    const [a, b] = [...dedosLinha.values()];
    if (gesto && gesto.tipo === 'borda') desenhar();
    gesto = { tipo: 'pinca', d: Math.max(20, Math.abs(a - b)), z: zoom, x: (a + b) / 2 - rol.getBoundingClientRect().left };
  }
  rol.addEventListener('pointerdown', e => {
    if (!ligado() || (e.pointerType === 'mouse' && e.button)) return;
    dedosLinha.set(e.pointerId, e.clientX);
    try { rol.setPointerCapture(e.pointerId); } catch (x) { /* dedo já saiu */ }
    if (dedosLinha.size === 2) { comecarPinca(); return; }
    if (dedosLinha.size > 2) return;
    gesto = { tipo: 'toque', x0: e.clientX, borda: e.target.dataset ? e.target.dataset.borda : '' };
  });
  rol.addEventListener('pointermove', e => {
    if (!dedosLinha.has(e.pointerId) || !gesto) return;
    dedosLinha.set(e.pointerId, e.clientX);
    if (gesto.tipo === 'pinca') {
      if (dedosLinha.size < 2) return;
      const [a, b] = [...dedosLinha.values()];
      porZoom(gesto.z * Math.max(20, Math.abs(a - b)) / gesto.d, gesto.x);
      return;
    }
    if (gesto.tipo === 'toque') {
      if (Math.abs(e.clientX - gesto.x0) < 7) return;
      if (gesto.borda) { parado(); const c = cenaSel(); gesto = { tipo: 'borda', qual: gesto.borda, x0: gesto.x0, id: c.id, ini: c.ini, fim: c.fim }; }
      else gesto.tipo = 'agulha';
    }
    if (gesto.tipo === 'agulha') {
      const r = rol.getBoundingClientRect();
      if (zoom > 1) { if (e.clientX > r.right - 24) rol.scrollLeft += 10; else if (e.clientX < r.left + 24) rol.scrollLeft -= 10; }
      if (Date.now() - (gesto.quando || 0) < 60) { gesto.falta = e.clientX; return; }   // a imagem não acompanha mais que isso
      gesto.quando = Date.now(); gesto.falta = 0;
      ir(tempoEm(e.clientX), { arrastando: true });
    } else if (gesto.tipo === 'borda') moverBorda(e.clientX - gesto.x0);
  });
  /** Quanto a borda pode andar, já com os limites da gravação, e a cena desenhada do tamanho novo. */
  function moverBorda(dx) {
    const c = cenaSel(), delta = dx / porMs * vel(c), g = gesto;
    if (c.imagem) { g.v = Math.round(Math.max(500, Math.min(600000, g.fim - g.ini + (g.qual === 'ini' ? -delta : delta)))); g.dur = g.v; }
    else {
      g.v = Math.round(g.qual === 'ini' ? Math.max(0, Math.min(g.fim - 500, g.ini + delta)) : Math.min(Math.max(c.fonteDur || 0, g.fim), Math.max(g.ini + 500, g.fim + delta)));
      g.dur = (g.qual === 'ini' ? g.fim - g.v : g.v - g.ini) / vel(c);
    }
    const d = rol.querySelector('.vp-cena.sel'); if (!d) return;
    const x0 = inicioDaCena(P, iSel()) * porMs, w0 = duracaoFinal(c) * porMs, w = g.dur * porMs;
    d.style.width = w + 'px'; d.style.left = (g.qual === 'ini' ? x0 + w0 - w : x0) + 'px'; d.style.zIndex = 2;
    $('vp-tempo').textContent = 'Cena ' + (iSel() + 1) + ': ' + falarFino(g.dur);
  }
  function soltarBorda(g) {
    const i = indice(g.id), c = P.clipes[i];
    if (g.v === undefined || !c) { desenhar(); return; }
    const inicio = inicioDaCena(P, i), antes = duracaoFinal(c);
    let mudou;
    if (c.imagem) {
      mudou = g.v !== duracaoClipe(c);
      if (mudou) { lembrar('mudar o tempo da foto da cena ' + (i + 1)); c.fim = c.ini + g.v; c.fonteDur = c.fim; moverTextos(c, 0, g.v); salvar(); }
    } else mudou = cortarBorda(c, g.qual, g.v);
    if (!mudou) { desenhar(); return; }
    // o que vem depois anda junto, com os marcadores
    const dif = antes - duracaoFinal(c), ponto = g.qual === 'ini' && !c.imagem ? inicio : inicio + Math.min(antes, duracaoFinal(c));
    if (dif > 0) puxarMarcadores(ponto, dif); else for (const m of marcadoresDe(P)) if (m.pos > ponto) m.pos -= dif;
    salvar(); desenharProjeto();
    ir(g.qual === 'ini' ? Math.ceil(inicio) : inicio + duracaoFinal(c) - 40, { som: true });
    anunciar('Cena ' + (i + 1) + ' agora tem ' + falarFino(duracaoFinal(c)) + '. Desfazer volta.');
  }
  function soltar(e, cancelou) {
    if (!dedosLinha.delete(e.pointerId) || !gesto) return;
    const g = gesto;
    if (g.tipo === 'pinca') { if (!dedosLinha.size) gesto = null; return; }
    gesto = null;
    if (cancelou || !ligado()) { desenhar(); return; }
    if (g.tipo === 'borda') soltarBorda(g);
    else ir(tempoEm(e.clientX), { som: true });   // toque (seleciona a cena) ou fim do arrasto
  }
  rol.addEventListener('pointerup', e => soltar(e, false));
  rol.addEventListener('pointercancel', e => soltar(e, true));
  rol.addEventListener('wheel', e => {
    if (!ligado()) return;
    if (e.ctrlKey) { e.preventDefault(); porZoom(zoom * (e.deltaY < 0 ? 1.2 : 1 / 1.2), e.clientX - rol.getBoundingClientRect().left); }
    else if (zoom > 1) { e.preventDefault(); rol.scrollLeft += e.deltaY || e.deltaX; }
  }, { passive: false });
  $('vp-zoom').addEventListener('click', e => { const d = e.target.dataset.zoom; if (d) mudarZoom(+d); });

  // ---------- peças da página: teclado e NVDA ----------
  const barra = $('vp-agulha'), previa = $('vp-previa');
  if (nativa) { barra.tabIndex = previa.tabIndex = -1; $('vp').setAttribute('aria-hidden', 'true'); $('vp').removeAttribute('role'); }
  previa.onclick = tocar;
  previa.oncontextmenu = e => { e.preventDefault(); janela(nomePrevia(), ACOES_PREVIA(), 'vp-previa'); };
  barra.oncontextmenu = e => { e.preventDefault(); janela('Ações da linha do tempo', [['cena', 'Ações da cena ' + (iSel() + 1), () => acoesDaCena(selId)], ...ACOES_LINHA()], 'vp-agulha'); };
  barra.addEventListener('keydown', e => {
    if (e.altKey || e.ctrlKey || e.metaKey) return;
    const k = e.key;
    if (k === 'ArrowRight' || k === 'ArrowUp') passo(1);
    else if (k === 'ArrowLeft' || k === 'ArrowDown') passo(-1);
    else if (k === 'PageUp') irCena(1);
    else if (k === 'PageDown') irCena(-1);
    else if (k === 'Home') irFalando(0);
    else if (k === 'End') irFalando(total());
    else if (k === '+' || k === '=') mudarZoom(1);
    else if (k === '-') mudarZoom(-1);
    else if (k === ' ') tocar();
    else return;
    e.preventDefault();
  });
  // leitor de tela que mexe na barra sem tecla (TalkBack no navegador): um ajuste pequeno vale um passo
  barra.addEventListener('input', () => { const d = +barra.value - agulha; if (d) irFalando(Math.abs(d) < passoMs ? agulha + Math.sign(d) * passoMs : +barra.value); });

  // ---------- ligação com o resto da página ----------
  /** Chamada por atualizarPalco, antes de medir a prévia: liga ou desliga o desenho e reserva a altura dele. */
  function arrumar() {
    const sim = ligado(), raiz = document.documentElement;
    raiz.classList.toggle('com-linha', sim);
    raiz.classList.toggle('sem-app', !A);
    $('vp').hidden = !sim;
    if (!sim) { $('vp-foto').hidden = true; if (!ativo()) largarTocador(); mandarPecas(); return; }
    if (projetoTocandoAgora) { $('vp-foto').hidden = !!A; cenaMandada = ''; }
    const { faixas, textos } = linhas();
    raiz.classList.toggle('faixas-finas', faixas.length > 3);
    raiz.style.setProperty('--vp-h', (84 + (textos ? 17 : 0) + faixas.length * (faixas.length > 3 ? 9 : 17)) + 'px');
    pedirDesenho();
  }
  /** Junta os pedidos do mesmo instante num desenho só. */
  function pedirDesenho() { clearTimeout(pintura); pintura = setTimeout(() => { if (ligado() && !gesto) { desenhar(); mostrarCena(false); } }, 0); }
  function projetoMudou() {
    if (!P) return;
    if (P.clipes.length) acertar();
    if (telaAtual === 'projeto') atualizarPalco();   // também desliga, quando a última cena sai
  }
  {
    // toda mudança de cena ou de faixa passa por desenharAbas
    const antes = desenharAbas, marcasAntes = desenharMarcadores;
    desenharAbas = function () { antes.apply(this, arguments); projetoMudou(); };
    desenharMarcadores = function () { marcasAntes.apply(this, arguments); pedirDesenho(); };
    const lista = navCenas.render;
    navCenas.render = () => { lista(); if (!sincronizando && ativo() && navCenas.atualId !== ultimoNav && projId === P.id) { const era = selId; acertar(); if (selId !== era) { parado(); mostrarCena(false); } pedirDesenho(); } };
    const posAntes = window.projetoPosicao;
    window.projetoPosicao = ms => { posAntes(ms); if (tocandoJa() && ativo()) { porAgulha(ms); pintar(); } };
    const fimAntes = window.projetoAcabou;
    window.projetoAcabou = () => { if (!emendaTocando && P) posProjeto = total(); fimAntes(); };
    const pararAntes = pararProjetoInteiro;
    pararProjetoInteiro = function () {
      const era = projetoTocandoAgora && !emendaTocando, p = posProjeto, r = pararAntes.apply(this, arguments);
      if (era && P && P.clipes.length && (CFG.imagem === 'sim' || enxuto())) { porAgulha(p); if (ativo()) { mostrarNaLista(); mostrarCena(false); pintar(); } }
      return r;
    };
    // a prévia parada usa o mesmo tocador da tela da cena: o fim e o erro dele não são falados como se fossem dela
    const daPrevia = () => ativo() && abriuTocador && !ouvindoTrecho && !projetoTocandoAgora;
    const acabouAntes = window.clipeAcabou, erroAntes = window.tocadorErro, falhouAntes = window.previaFalhou, trechoAntes = window.trechoAcabou;
    window.clipeAcabou = () => { if (!daPrevia()) acabouAntes(); };
    window.trechoAcabou = () => { if (!daPrevia()) trechoAntes(); };
    window.previaFalhou = m => { if (ligado()) semEfeitos = true; falhouAntes(m); };
    window.tocadorErro = m => {
      if (!daPrevia()) { erroAntes(m); return; }
      registrarErro('prévia', m);
      if (erroFalado === selId) return;   // uma vez por cena
      erroFalado = selId; anunciar('A cena ' + (iSel() + 1) + ' não abriu na prévia: ' + m);
    };
    window.previaSomFalhou = m => { registrarErro('som da prévia', m); if (erroFalado !== 'som') { erroFalado = 'som'; anunciar('Uma faixa de áudio não tocou na prévia: ' + m); } };
  }
  // janela aberta ou fechada: as peças nativas saem e voltam na hora
  if (nativa) new MutationObserver(() => mandarPecas()).observe(document.body, { subtree: true, attributes: true, attributeFilter: ['open'] });
  // volta a imagem depois que um trecho de áudio usou o tocador
  let trechoTocava = false;
  setInterval(() => {
    if (!ativo()) { if (enxuto()) mandarPecas(); return; }
    if (ouvindoTrecho) { trechoTocava = true; return; }
    if (trechoTocava) { trechoTocava = false; cenaMandada = ''; mostrarCena(false); }
    mandarPecas();
  }, 500);

  return {
    ligado, ativo, arrumar, pintar, ir, irFalando, passo, tocar, fazer, mexer,
    posicao: () => agulha, inicioParaTocar: () => (agulha >= total() - 50 ? 0 : agulha),
    acoesDaCena: () => { if (ativo()) acoesDaCena(selId); },
    ferramentas: () => FERRAMENTAS.map(([id, nome, f]) => ({ id, nome, fazer: () => { if (ativo()) f(); } })),
    /** Para os testes. */
    estado: () => ({ agulha, cena: iSel(), zoom, passo: passoMs, pecas: ultimasPecas ? JSON.parse(ultimasPecas) : null })
  };
})();

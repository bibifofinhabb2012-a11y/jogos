'use strict';
// ---------- modo enxuto (experimental): a tela do projeto em poucos itens ----------
// Vem desligado (CFG.enxuto). Ligado, a tela do projeto fica com: nome, linha do tempo falante, item embaixo da agulha, Voltar,
// Avançar e quatro botões fixos (Tocar, Adicionar, Exportar, Ações). O resto continua existindo, dentro de Adicionar e Ações;
// as listas grandes (cenas, faixas, fotos) abrem o painel antigo, sozinho, com um botão para voltar.
// A agulha é a de visual.js, a mesma do desenho; cortes, mover, apagar e desfazer são as funções de sempre, nos mesmos projetos.
// No app, o nome e a linha são peças nativas (PecasVisuais.java), porque só elas têm ações no menu do TalkBack e botões de
// volume; no navegador e no computador, são o título e uma barra da página.
window.Enxuto = (() => {
  const nativa = !!(A && A.pecasAtualizar);
  const ligado = () => CFG.enxuto === true;
  const aqui = () => ligado() && telaAtual === 'projeto' && !!P;
  let painel = false;                       // um painel antigo está aberto no lugar da linha
  const principal = () => aqui() && !painel;
  const vazio = () => !P.clipes.length;
  const total = () => Math.round(duracaoProjeto(P));
  const agulha = () => (vazio() ? 0 : Visual.posicao());
  const onde = () => cenaNoTempo(P, agulha());
  const noFim = () => agulha() >= total() - 20;
  const mudo = c => !!c.imagem || c.temAudio === false;

  // ---------- o que se fala ----------
  const nomeSom = (f, t) => {
    const fo = fonteDe(P, t.fonte);
    return f.origemLegado === 'musica' ? 'música' : f.origemLegado === 'narracao' ? 'narração' : (f.nome || (fo && fo.nome) || 'som').slice(0, 40);
  };
  /** Trechos de áudio que soam durante a cena i: { f: faixa, k, t: trecho, nome }. */
  function sonsDaCena(i) {
    const ini = inicioDaCena(P, i), fim = ini + duracaoFinal(P.clipes[i]), r = [];
    faixasDe(P).forEach((f, k) => {
      for (const v of vaosFaixa(f, total())) {
        const a = v.t.entra || 0;
        if (v.ocupa > 20 && a < fim - 20 && a + v.ocupa > ini + 20) r.push({ f, k, t: v.t, nome: nomeSom(f, v.t) });
      }
    });
    return r;
  }
  function junto(i) {
    const n = [...new Set(sonsDaCena(i).map(s => s.nome))];
    return !n.length ? '' : n.length > 2 ? n.length + ' sons juntos' : n.join(' e ') + (n.length > 1 ? ' juntos' : ' junto');
  }
  function falaCena(i) {
    const c = P.clipes[i], j = junto(i);
    return 'Cena ' + (i + 1) + ' de ' + P.clipes.length + ', ' + (ehFotoClipe(c) ? 'foto' : 'vídeo') + ', ' + falarTempo(duracaoFinal(c)) + (j ? ', ' + j : '');
  }
  function estadoLinha() {
    if (vazio()) return 'Vazia, sem cenas';
    if (noFim()) return 'Fim do vídeo, depois da cena ' + P.clipes.length + ' de ' + P.clipes.length;
    const o = onde();
    return falaCena(o.i) + (o.dentro > 50 ? ', a ' + falarTempo(o.dentro) + ' do começo dela' : '');
  }
  function textoItem() {
    if (vazio()) return 'Projeto vazio. Tocar para adicionar a primeira cena';
    const i = onde().i, c = P.clipes[i], ef = resumoEfeitos(c), n = (c.textos || []).length;
    return (ehFotoClipe(c) ? 'Foto' : 'Vídeo') + (c.nome ? ' ' + c.nome : '') + ', cena ' + (i + 1) + (n ? ', ' + (n === 1 ? '1 texto' : n + ' textos') : '') +
      (!mudo(c) && c.volume !== 100 ? ', som em ' + c.volume + ' por cento' : '') + (ef ? ', ' + ef : '') + '.' + ponto(descricaoCurta(c)) + ' Tocar para ver as opções';
  }
  const ponto = t => (t && !/[.!?…]\s*$/.test(t) ? t + '.' : t);
  const titulo = () => P.nome + (vazio() ? ', vazio' : ', ' + falarTempo(total()) + ', ' + (P.clipes.length === 1 ? '1 cena' : P.clipes.length + ' cenas'));

  // ---------- a tela ----------
  const mk = (tag, id, texto, classe) => { const e = document.createElement(tag); e.id = id; if (tag === 'button') e.type = 'button'; if (texto) e.textContent = texto; if (classe) e.className = classe; return e; };
  const corpo = mk('div', 'en'), linha = mk('div', 'en-linha'), desenho = mk('div', 'en-desenho'), texto = mk('div', 'en-texto'), barra = mk('input', 'en-barra'), dica = mk('p', 'en-dica', 'Setas andam, mais e menos mudam o passo, Enter abre as opções.');
  barra.type = 'range'; barra.dataset.propria = '1'; barra.min = 0; barra.step = 1; barra.setAttribute('aria-label', 'Linha do tempo'); barra.setAttribute('aria-describedby', 'en-dica');
  desenho.setAttribute('aria-hidden', 'true'); texto.setAttribute('aria-hidden', 'true'); dica.hidden = true;
  linha.append(barra, desenho, texto, dica);
  const item = mk('button', 'en-item'), voltar = mk('button', 'en-voltar', 'Voltar'), avancar = mk('button', 'en-avancar', 'Avançar');
  corpo.append(linha, item, voltar, avancar);   // a ordem de leitura; o CSS põe Voltar e Avançar ao lado da linha
  const fixos = mk('div', 'en-fixos'), tocar = mk('button', 'en-tocar', 'Tocar'), adicionar = mk('button', 'en-adicionar', 'Adicionar'), exportar = mk('button', 'en-exportar', 'Exportar'), acoes = mk('button', 'en-acoes', 'Ações');
  fixos.append(tocar, adicionar, exportar, acoes);
  const fechar = mk('button', 'en-fechar', 'Voltar à linha do tempo', 'voltar-projeto');
  const enfeites = [[tocar, '▶'], [adicionar, '＋'], [exportar, '⤴'], [acoes, '★'], [fechar, '←']];
  for (const [b, i] of enfeites) b.dataset.icone = i;
  if (nativa) { linha.setAttribute('aria-hidden', 'true'); barra.tabIndex = -1; }

  /** Põe ou tira a tela enxuta. Desligado, nada dela fica na página. */
  function aplicar() {
    const sim = ligado(), tela = $('tela-projeto');
    if (!sim) painel = false;
    document.body.classList.toggle('enxuto', sim);
    document.body.classList.toggle('enxuto-painel', sim && painel);
    if (sim && !corpo.isConnected) { $('t-projeto').after(corpo, fechar); $('pr-barra').appendChild(fixos); }
    if (!sim) for (const e of [corpo, fechar, fixos]) e.remove();
    // o que quem enxerga usa (prévia, desenho da linha e ferramentas) sai do caminho do leitor de tela
    const vp = $('vp'), ferr = $('vp-ferramentas');
    if (sim || nativa) vp.setAttribute('aria-hidden', 'true'); else vp.removeAttribute('aria-hidden');
    for (const id of ['vp-previa', 'vp-agulha']) $(id).tabIndex = sim || nativa ? -1 : 0;
    if (sim) ferr.setAttribute('aria-hidden', 'true'); else ferr.removeAttribute('aria-hidden');
    for (const b of ferr.querySelectorAll('button')) if (sim) b.tabIndex = -1; else b.removeAttribute('tabindex');
    const h = $('t-projeto');
    if (principal() && nativa) h.setAttribute('aria-hidden', 'true'); else h.removeAttribute('aria-hidden');
    if (window.Roda) Roda.aplicar();
    if (!sim) desenhado = '';
  }
  let desenhado = '';
  /** Chamada por visual.js toda vez que a agulha ou o projeto muda. Só mexe no que mudou. */
  function pintar() {
    if (!aqui()) return;
    const por = (e, t) => { if (e.textContent !== t) e.textContent = t; }, rot = (e, t) => { if (e.getAttribute('aria-label') !== t) e.setAttribute('aria-label', t); };
    por($('t-projeto'), titulo());
    if (painel) return;
    const t = total(), estado = estadoLinha(), p = nomePasso();
    barra.max = Math.max(1, t); barra.value = agulha();
    if (barra.getAttribute('aria-valuetext') !== estado) barra.setAttribute('aria-valuetext', estado);
    por(item, textoItem());
    rot(voltar, 'Voltar, passo ' + p); rot(avancar, 'Avançar, passo ' + p);
    por(tocar, $('b-mini-tocar').textContent);
    por(texto, vazio() ? 'Sem cenas' : relogio(agulha()) + ' / ' + relogio(t) + ' · ' + estado);
    const chave = P.clipes.map(c => c.id + ':' + Math.round(duracaoFinal(c))).join() + '|' + t;
    if (chave !== desenhado) {
      desenhado = chave; desenho.textContent = '';
      P.clipes.forEach((c, i) => { const s = document.createElement('span'); s.style.flexGrow = Math.max(1, duracaoFinal(c)); s.textContent = i + 1; if (ehFotoClipe(c)) s.className = 'foto'; desenho.appendChild(s); });
      desenho.appendChild(document.createElement('i'));
    }
    const i = vazio() ? -1 : onde().i;
    [...desenho.querySelectorAll('span')].forEach((s, k) => s.classList.toggle('sel', k === i));
    desenho.lastChild.style.left = (t ? agulha() / t * 100 : 0) + '%';
  }
  /** As duas peças nativas (nome e linha), em pixels da tela, ou '' fora da tela enxuta. */
  function pecas() {
    if (!principal()) return '';
    const d = window.devicePixelRatio || 1, alto = $('tela-projeto').getBoundingClientRect().top, topo = Math.max(0, alto);
    // rolada para fora, a peça fica encostada na borda, fininha, e continua ao alcance do deslizar
    const area = e => {
      const r = e.getBoundingClientRect(), a = Math.min(Math.max(r.top, topo), innerHeight - 4), b = Math.max(a + 4, Math.min(r.bottom, innerHeight));
      return { x: Math.round(r.left * d), y: Math.round(a * d), w: Math.round(r.width * d), h: Math.round((b - a) * d) };
    };
    // tocando, o texto muda na troca de cena ou a cada 5 segundos, para o leitor não ficar relendo
    const toca = projetoTocandoAgora && !projetoPausado, pos = toca ? Math.floor(agulha() / 5000) * 5000 : agulha();
    return JSON.stringify({
      titulo: Object.assign(area($('t-projeto')), { nome: titulo() }),
      linha: Object.assign(area(linha), { nome: 'Linha do tempo', estado: vazio() ? estadoLinha() : toca ? falaCena(onde().i) + ', tocando' : estadoLinha(), clique: vazio() ? 'adicionar' : 'ver as opções',
        max: Math.max(1, total()), pos, acoes: ACOES().map(a => ({ id: a[0], nome: a[1] })) })
    });
  }

  // ---------- andar pela linha ----------
  const ESCADA = [100, 1000, 5000, 10000, 30000, 60000, 'cena', 'marcador'];   // a escada do cursor, mais cena e marcador
  let iPasso = ESCADA.indexOf('cena');
  const nomePasso = () => (typeof ESCADA[iPasso] === 'string' ? ESCADA[iPasso] : nomePassoCorte(ESCADA[iPasso]));
  function mudarPasso(d) {
    const j = iPasso + d;
    if (j < 0 || j >= ESCADA.length) { anunciar('Já é o ' + (d > 0 ? 'maior' : 'menor') + ' passo, ' + nomePasso() + '.'); return; }
    iPasso = j; Visual.pintar();
    anunciar('Passo: ' + nomePasso() + '.');
  }
  const AVISO_VAZIO = 'O projeto está vazio. Use Adicionar para trazer a primeira cena.';
  /** Leva a agulha, toca o pedacinho e fala. No navegador, com o foco na barra, quem fala o valor novo é ela. */
  function levar(ms, frase) {
    const antes = agulha();
    Visual.ir(ms, { som: true });
    if (nativa || document.activeElement !== barra || agulha() === antes) anunciar(frase());
  }
  function levarTempo(ms) {
    const cenaAntes = onde().i, alvo = Math.max(0, Math.min(total(), Math.round(ms)));
    levar(alvo, () => falarTempo(agulha()) + (noFim() ? ', fim do vídeo' : onde().i !== cenaAntes ? ', ' + falaCena(onde().i) : '') + (alvo === 0 ? ', começo do vídeo' : '') + '.');
  }
  const levarCena = (i, antes) => levar(Math.ceil(inicioDaCena(P, i)), () => (antes || '') + falaCena(i) + '.');
  function porCena(d) {
    const o = onde(), n = P.clipes.length;
    if (d > 0) {
      if (o.i < n - 1) levarCena(o.i + 1);
      else levar(total(), () => 'Fim do vídeo, ' + falarTempo(total()) + '.');
    } else if (noFim() || o.dentro > 300) levarCena(o.i, noFim() ? '' : 'Começo da ');
    else if (o.i > 0) levarCena(o.i - 1);
    else levarCena(0, 'Já é o começo do vídeo. ');
  }
  function porMarcador(d) {
    const ms = marcadoresDe(P).filter(m => (d > 0 ? m.pos > agulha() + 20 : m.pos < agulha() - 20) && m.pos <= total()).sort((a, b) => a.pos - b.pos);
    const m = d > 0 ? ms[0] : ms[ms.length - 1];
    if (!m) { anunciar(marcadoresDe(P).length ? 'Nenhum marcador ' + (d > 0 ? 'daqui para a frente.' : 'antes daqui.') : 'O projeto não tem marcadores. Para colocar um aqui, use Ações, Projeto.'); return; }
    levar(m.pos, () => m.nome + ', aos ' + falarTempo(m.pos) + ', ' + falaCena(onde().i) + '.');
  }
  function andar(d) {
    if (vazio()) { anunciar(AVISO_VAZIO); return; }
    const p = ESCADA[iPasso];
    if (p === 'cena') porCena(d); else if (p === 'marcador') porMarcador(d); else levarTempo(agulha() + d * p);
  }
  const ACOES = () => [
    ['en-avancar', 'Avançar', () => andar(1)], ['en-voltar', 'Voltar', () => andar(-1)],
    ['en-passo-mais', 'Aumentar o passo, agora ' + nomePasso(), () => mudarPasso(1)], ['en-passo-menos', 'Diminuir o passo', () => mudarPasso(-1)]
  ];

  // ---------- foco ----------
  const focoDeVerdade = HTMLElement.prototype.focus;
  const PECAS = { tocar, adicionar, exportar, acoes, item, fechar };
  function focar(qual) {
    if (nativa && (qual === 'titulo' || qual === 'linha')) { if (A.pecasFocar) A.pecasFocar(qual); return; }
    focoDeVerdade.call(qual === 'titulo' ? $('t-projeto') : qual === 'linha' ? barra : PECAS[qual]);
  }
  /** O código de sempre devolve o foco para botões que aqui não aparecem: cada um tem o seu lugar na tela enxuta. */
  function lugarDoFoco(e) {
    const id = e.id;
    if (painel) return e.getClientRects().length ? '' : 'fechar';
    if (id === 't-projeto') return 'titulo';
    if (e.getClientRects().length) return '';
    if (/^b-(mini-|ver-projeto)/.test(id)) return 'tocar';
    if (/exportar$/.test(id)) return 'exportar';
    if (/^b-(pr-(importar|gravar|foto|album|ia|montagem)|yt-abrir|musica|audio-gravar-voz|nova-faixa|aud-adicionar|fo-adicionar|vd-criar|ir-cenas)/.test(id)) return 'adicionar';
    if (id.startsWith('b-') && !id.startsWith('b-faixa')) return 'acoes';
    return 'linha';
  }
  HTMLElement.prototype.focus = function (o) {
    const q = aqui() && this.closest('#tela-projeto') ? lugarDoFoco(this) : '';
    if (q) focar(q); else focoDeVerdade.call(this, o);
  };
  for (const id of ['b-multi-cenas', 'b-lista-falada', 'b-aud-ferramentas', 'b-emendas']) {   // roda.js dá um foco próprio a eles
    const b = $(id), antes = b.focus;
    b.focus = function (o) { if (principal()) focar('acoes'); else antes.call(b, o); };
  }

  // ---------- fazer, falar depois do foco e poder repetir ----------
  /** Roda fn e devolve o que ela falaria. */
  function ouvir(fn) {
    const antes = anunciar, depoisAntes = anunciarDepois, t = [];
    let tarde = '';   // como em anunciarDepois: outra fala no meio cancela a que esperava
    anunciar = x => { tarde = ''; if (x) t.push(String(x)); };
    anunciarDepois = x => { tarde = String(x || ''); };
    try { fn(); } finally { anunciar = antes; anunciarDepois = depoisAntes; }
    return t.concat(tarde || []).join(' ');
  }
  let falaMarcada = 0;
  /** Como anunciarDepois, e a frase nova também cancela a anterior que ainda não saiu. */
  function dizer(t, ms) {
    const n = numAnuncio;
    clearTimeout(falaMarcada);
    falaMarcada = setTimeout(() => { if (numAnuncio === n) anunciar(t); }, ms);
  }
  function fazer(fn, foco) {
    const t = ouvir(fn);
    if (principal()) { Visual.pintar(); setTimeout(() => { if (principal() && !document.querySelector('dialog[open]')) focar(foco || 'linha'); }, 90); }
    if (t) dizer(t, 500);
  }
  let ultima = null;   // { nome, fn }: vale para a cena e o ponto em que a agulha estiver
  function agir(nome, fn, foco) {
    const antes = JSON.stringify(P);
    fazer(fn, foco);
    if (JSON.stringify(P) !== antes) ultima = { nome, fn };
  }
  const cena = () => P.clipes[onde().i];
  const mudou = frase => { salvar(); desenharProjeto(); anunciar(frase + ' Desfazer volta.'); };
  /** Janela com a lista pronta do código antigo, sem abrir: devolve [[rótulo, função, perigosa]]. */
  function capturar(fn) {
    const antes = janelaAcoes; let r = [];
    janelaAcoes = (t, l) => { r = l; };
    try { fn(); } finally { janelaAcoes = antes; }
    return r;
  }
  const doProjeto = re => { const a = capturar(() => $('b-pr-acoes').onclick()).find(x => re.test(x[0])); if (a) a[1](); };
  let origem = 'linha';   // de onde a janela foi aberta: é para lá que o Cancelar volta
  const janela = (t, l) => { const de = origem; janelaAcoes(t, l, () => focar(de)); };

  // ---------- opções do item embaixo da agulha ----------
  const cortes = {
    dividir: ['Dividir aqui', () => agir('dividir', () => Visual.mexer('dividir'))],
    comeco: () => ['Cortar o começo, até aqui' + (onde().dentro >= 100 ? ' (tira ' + falarTempo(onde().dentro) + ')' : ''), () => agir('cortar o começo', () => Visual.mexer('comecar'))],
    fim: () => ['Cortar o fim, daqui em diante' + (onde().dentro >= 100 && !noFim() ? ' (tira ' + falarTempo(onde().dur - onde().dentro) + ')' : ''), () => agir('cortar o fim', () => Visual.mexer('terminar'))]
  };
  const apagar = () => ['Apagar a cena (Desfazer traz de volta)', () => agir('apagar a cena', () => apagarCena(cena().id)), true];
  const duplicar = () => ['Duplicar', () => agir('duplicar a cena', () => duplicarCena(cena().id))];

  const VOLUMES = [0, 10, 25, 50, 75, 100, 125, 150, 200], nomeVolume = v => (v === 0 ? 'Mudo' : v + ' por cento');
  function escolherVolume(oque, atual, por) {
    janela('Volume ' + oque + ', agora ' + nomeVolume(atual).toLowerCase(), VOLUMES.map(v => [nomeVolume(v), () => por(v)]).concat([['Outro valor', async () => {
      const r = await perguntar('Volume ' + oque + ', de 0 a 200 por cento', String(atual), 'numeric');
      if (r === null) { focar('linha'); return; }
      const v = Math.round(parseFloat(String(r).replace(',', '.')) / 5) * 5;
      if (!(v >= 0 && v <= 200)) { fazer(() => anunciar('Use um número de 0 a 200. Nada foi mudado.')); return; }
      por(v);
    }]]));
  }
  const ouvirDeNovo = () => Visual.ir(agulha(), { som: true });
  function volume() {
    const c = cena();
    if (mudo(c)) { fazer(() => anunciar('Esta cena não tem som próprio.')); return; }
    escolherVolume('da cena ' + (onde().i + 1), c.volume, v => agir('volume da cena em ' + nomeVolume(v).toLowerCase(), () => {
      const x = cena(), n = onde().i + 1;
      if (mudo(x)) { anunciar('Esta cena não tem som próprio.'); return; }
      lembrar('volume da cena ' + n); x.volume = v;
      mudou('Som da cena ' + n + ': ' + nomeVolume(v).toLowerCase() + '.'); ouvirDeNovo();
    }));
  }
  function velocidade() {
    if (cena().imagem) { fazer(() => anunciar('Foto não tem velocidade. Mude o tempo dela na tela.')); return; }
    const atual = vel(cena());
    janela('Velocidade da cena ' + (onde().i + 1), [...$('cl-velocidade').options].map(o => [o.text + (+o.value === atual ? ' (agora)' : ''), () => agir('velocidade, ' + o.text.toLowerCase(), () => {
      const c = cena(), n = onde().i + 1;
      if (c.imagem) { anunciar('Foto não tem velocidade.'); return; }
      lembrar('velocidade da cena ' + n); c.efeitos = Object.assign({}, c.efeitos || {}, { velocidade: +o.value });
      mudou('Cena ' + n + ': ' + o.text.toLowerCase() + '. Agora dura ' + falarTempo(duracaoFinal(c)) + '.');
    })]));
  }
  function tempoDaFoto() {
    const por = ms => agir('foto por ' + falarTempo(ms), () => {
      const c = cena(), n = onde().i + 1;
      if (!c.imagem) { anunciar('A cena ' + n + ' é um vídeo: use os cortes.'); return; }
      lembrar('mudar o tempo da foto da cena ' + n); c.fim = c.ini + ms; c.fonteDur = c.fim; moverTextos(c, 0, ms);
      mudou('A foto fica ' + falarTempo(ms) + ' na tela.');
    });
    janela('Tempo da foto na tela, agora ' + falarTempo(duracaoClipe(cena())), [...$('cl-foto-dur').options].map(o => [o.text, () => por(+o.value)]).concat([['Outro tempo', async () => {
      const ms = lerTempo(await perguntar('Tempo da foto na tela, em segundos', String(duracaoClipe(cena()) / 1000).replace('.', ','), 'decimal'));
      if (ms === null) { focar('linha'); return; }
      if (ms < 500 || ms > 600000) { fazer(() => anunciar('Use de meio segundo a 10 minutos. Nada foi mudado.')); return; }
      por(ms);
    }]]));
  }
  function mover(comDuplicar) {
    const id = () => cena().id, pontas = capturadas => acoesGrupoCenas([id()])[capturadas][1]();
    janela((comDuplicar ? 'Mover ou duplicar' : 'Mover') + ' a cena ' + (onde().i + 1) + ' de ' + P.clipes.length, [
      ['Mover para antes', () => agir('mover para antes', () => moverCena(id(), -1))],
      ['Mover para depois', () => agir('mover para depois', () => moverCena(id(), 1))],
      ['Levar para o começo do vídeo', () => agir('levar para o começo', () => pontas(0))],
      ['Levar para o fim do vídeo', () => agir('levar para o fim', () => pontas(1))]
    ].concat(comDuplicar ? [duplicar()] : []));
  }
  function juntar() {
    const j = d => agir(d < 0 ? 'juntar com a anterior' : 'juntar com a próxima', () => juntarPelaLista(cena().id, d));
    janela('Juntar a cena ' + (onde().i + 1), [['Com a cena anterior', () => j(-1)], ['Com a próxima cena', () => j(1)]]);
  }
  const descreverCenaAgora = () => fazer(() => { iClipe = onde().i; descrever('clipe'); });
  let voltaDoTexto = false;
  function escreverTexto() {
    if (vazio()) { fazer(() => anunciar('Texto entra numa cena, e o projeto está vazio.'), 'adicionar'); return; }
    Visual.ferramentas().find(f => f.id === 'texto').fazer();
    voltaDoTexto = true;
  }
  function doSom(s) {
    const { f, k, t, nome } = s, vivo = () => faixasDe(P).includes(f) && f.trechos.includes(t);
    const seVivo = fn => () => { if (vivo()) fn(); else anunciar('Esse som não está mais no projeto.'); };
    const vol = f.volume === undefined ? 100 : f.volume;
    janela(nome + ', entra ' + (t.entra ? 'aos ' + falarTempo(t.entra) : 'no começo') + ' do vídeo, ' + nomeVolume(vol).toLowerCase(), [
      ['Volume', () => escolherVolume('da faixa ' + (k + 1) + ', ' + nome, vol, v => fazer(seVivo(() => {
        lembrar('volume da faixa ' + (k + 1)); f.volume = v;
        mudou(nome + ': ' + nomeVolume(v).toLowerCase() + '.' + (f.trechos.length > 1 ? ' Vale para os ' + f.trechos.length + ' trechos da faixa.' : '')); ouvirDeNovo();
      })))],
      ['Mover', () => janela('Mover ' + nome, [
        ['Entrar na agulha, aos ' + falarTempo(agulha()), () => fazer(seVivo(() => moverTrecho(f, t, agulha() - (t.entra || 0))))],
        ['Entrar 1 segundo antes', () => fazer(seVivo(() => moverTrecho(f, t, -1000)))],
        ['Entrar 1 segundo depois', () => fazer(seVivo(() => moverTrecho(f, t, 1000)))]
      ])],
      ['Tirar do vídeo (Desfazer traz de volta)', () => fazer(seVivo(() => tirarTrechoDaFaixa(f, t))), true],
      ['Abrir a faixa, com todos os controles', () => abrirPainel('faixa-' + k)]
    ]);
  }
  function sonsAqui() {
    const l = vazio() ? [] : sonsDaCena(onde().i);
    if (!l.length) { fazer(() => anunciar('Nenhuma música, voz ou som toca junto com esta cena.')); return; }
    if (l.length === 1) { doSom(l[0]); return; }
    janela('Sons junto da cena ' + (onde().i + 1), l.map(s => [s.nome + ', entra ' + (s.t.entra ? 'aos ' + falarTempo(s.t.entra) : 'no começo'), () => doSom(s)]));
  }
  /** Seis opções no máximo, sempre nos mesmos lugares. Com som junto, duas delas dividem uma linha para caber "Sons aqui". */
  function opcoesDoItem() {
    const c = cena(), sons = sonsDaCena(onde().i).length;
    if (c.imagem) return [['Tempo na tela', tempoDaFoto], ['Descrever a foto', descreverCenaAgora]]
      .concat(sons ? [['Mover ou duplicar', () => mover(true)]] : [['Mover', () => mover(false)], duplicar()])
      .concat([['Texto', escreverTexto]], sons ? [['Sons aqui', sonsAqui]] : [], [apagar()]);
    return [cortes.dividir, cortes.comeco(), cortes.fim()]
      .concat(sons ? [['Volume e velocidade', () => janela('Volume e velocidade da cena ' + (onde().i + 1), [['Volume', volume], ['Velocidade', velocidade]])], ['Sons aqui', sonsAqui]] : [['Volume', volume], ['Velocidade', velocidade]])
      .concat([apagar()]);
  }
  function abrirItem(de) {
    origem = de;
    if (vazio()) { abrirAdicionar(); return; }
    if (projetoTocandoAgora) pararProjetoInteiro();
    janela(noFim() ? 'Cena ' + P.clipes.length + ', a última. A agulha está no fim do vídeo' : estadoLinha(), opcoesDoItem());
  }

  // ---------- adicionar, no ponto da agulha ----------
  // As funções de sempre põem a cena no fim. Aqui o pedido guarda o ponto, e a cena que chega é levada para ele.
  let pedido = null, segurando = false;   // { tipo, projeto, ids, faixas, quando, cena, dentro, pos, depois }
  function pedir(tipo) {
    const o = vazio() ? null : onde();
    pedido = { tipo, projeto: P.id, ids: new Set(P.clipes.map(c => c.id)), faixas: new Set(faixasDe(P).map(f => f.id)), quando: Date.now(), cena: o && P.clipes[o.i].id, dentro: o ? o.dentro : 0, pos: agulha() };
  }
  /** Leva as cenas novas para o ponto pedido. Devolve a frase, ou '' se não chegou nada. */
  function encaixar() {
    if (!ligado() || !pedido || segurando || !P || P.id !== pedido.projeto) return '';
    const novas = P.clipes.filter(c => !pedido.ids.has(c.id) && (c.quando || 0) >= pedido.quando);
    if (!novas.length) return '';
    const l = P.clipes.filter(c => !novas.includes(c));
    let i = l.length, dividida = 0;
    if (pedido.depois) i = l.findIndex(c => c.id === pedido.depois) + 1 || l.length;
    else {
      const k = l.findIndex(c => c.id === pedido.cena);
      if (k >= 0) {
        const d = pedido.dentro, dur = duracaoFinal(l[k]);
        if (d < 100) i = k; else if (dur - d < 100) i = k + 1;
        else { const b = dividirEm(l[k], Math.round(d * vel(l[k]))); l.splice(k + 1, 0, b); i = k + 1; dividida = k + 1; }
      }
    }
    const ponto = l.slice(0, i).reduce((s, c) => s + duracaoFinal(c), 0), entrou = novas.reduce((s, c) => s + duracaoFinal(c), 0);
    if (i < l.length) for (const m of marcadoresDe(P)) if (m.pos >= ponto - 1) m.pos = Math.round(m.pos + entrou);   // o que vem depois anda junto
    l.splice(i, 0, ...novas); P.clipes = l;
    novas.concat(l).forEach(c => pedido.ids.add(c.id));
    pedido.depois = novas[novas.length - 1].id;
    navCenas.atual(novas[0].id); navFotos.atual(novas[0].id); salvar();
    const n = i + 1;
    return (novas.length === 1 ? (ehFotoClipe(novas[0]) ? 'Foto colocada' : 'Vídeo colocado') + ' na agulha: é a cena ' + n : novas.length + ' cenas colocadas na agulha: da ' + n + ' à ' + (n + novas.length - 1)) + ' de ' + l.length + '.' +
      (dividida ? ' A cena ' + dividida + ' foi dividida, e a outra parte vem depois.' : '');
  }
  /** Uma resposta do Android (window[nome]) que pode trazer cena nova: encaixa e troca a frase "no fim do vídeo" pela certa. */
  function depoisDe(nome, ajeitar) {
    const antes = window[nome];
    window[nome] = function () {
      if (!ligado() || !pedido) return antes.apply(this, arguments);
      let frase = '';
      segurando = true;
      const dita = ouvir(() => { try { antes.apply(this, arguments); } finally { segurando = false; } });
      frase = encaixar();
      if (frase && telaAtual === 'projeto') desenharProjeto();
      if (frase && ajeitar) frase = ajeitar(dita, frase);
      if (frase || dita) setTimeout(() => anunciar(frase || dita), telaAtual === 'projeto' ? 350 : 0);
    };
  }
  depoisDe('fotoClipe');
  const trocarNumero = (dita, frase) => dita.replace(/cena \d+/, 'cena ' + (/(?:é a cena|da) (\d+)/.exec(frase) || [0, '?'])[1]);
  depoisDe('gravacaoTerminou', (dita, frase) => { const t = trocarNumero(dita, frase); $('gr-situacao').textContent = t; return t; });
  depoisDe('youtubeBaixou', (dita, frase) => { const t = trocarNumero(dita, frase); $('yt-baixando').textContent = t; return t; });
  {
    const antes = window.arquivosEscolhidos;
    window.arquivosEscolhidos = (tipo, json) => {
      let lista = []; try { lista = JSON.parse(json); } catch (e) { /* vazia */ }
      if (tipo === 'audio' && audioPara === 'enxuto') { audioPara = 'slides'; porSom(lista[0]); return; }
      if (!ligado() || !pedido) { antes(tipo, json); return; }
      if (!lista.length && ['video', 'foto', 'musica'].includes(tipo)) pedido = null;   // desistiu
      if (tipo === 'musica' && pedido && musicaPara === 'projeto') { porMusica(() => antes(tipo, json)); return; }
      if (tipo !== 'video' || !pedido) { antes(tipo, json); return; }
      segurando = true;
      let dita; try { dita = ouvir(() => antes(tipo, json)); } finally { segurando = false; }
      const frase = encaixar();
      if (frase) { desenharProjeto(); focar('linha'); }
      if (frase || dita) dizer(frase || dita, 350);
    };
  }
  /** O ponto do pedido no vídeo de agora (a cena pode ter andado). */
  function pontoDoPedido() {
    const k = P.clipes.findIndex(c => c.id === pedido.cena);
    return Math.round(Math.min(total(), k < 0 ? pedido.pos : inicioDaCena(P, k) + pedido.dentro));
  }
  function porMusica(fn) {
    const pos = pontoDoPedido(), ids = pedido.faixas;
    let dita = ouvir(fn);
    const f = faixasDe(P).find(x => !ids.has(x.id));
    if (f && pos > 20) { f.trechos[0].entra = pos; salvar(); dita = 'Música ' + nomeSomDaFonte(f) + ' colocada na agulha, aos ' + falarTempo(pos) + ', até o fim do vídeo, volume 30 por cento. Entrando no meio, ela não abaixa sozinha nas falas.'; }
    else if (f) dita = 'Música ' + nomeSomDaFonte(f) + ' colocada do começo ao fim do vídeo, volume 30 por cento. Desfazer tira.';
    pedido = null;
    desenharProjeto(); fazer(() => anunciar(dita));
    if (!dita) focar('linha');
  }
  const nomeSomDaFonte = f => { const fo = fonteDe(P, f.trechos[0].fonte); return fo ? fo.nome : ''; };
  /** Um som do celular entra uma vez, na agulha: numa faixa comum que esteja livre ali, ou numa faixa nova. */
  function porSom(a) {
    if (!P || !pedido) return;
    const pos = pontoDoPedido(); pedido = null;
    fazer(() => {
      if (!a) { anunciar('Nenhum som escolhido.'); return; }
      if (!(a.duracao > 0)) { anunciar('Esse arquivo veio sem duração, e por isso não dá para usar. Nada foi mudado.'); return; }
      const fx = faixasDe(P), livre = f => !f.origemLegado && !f.abaixar && f.trechos.length && vaosFaixa(f, total()).every(v => (v.t.entra || 0) >= pos + a.duracao || (v.t.entra || 0) + v.ocupa <= pos);
      let f = fx.find(livre);
      if (!f && fx.length >= MAX_FAIXAS) { anunciar('As ' + MAX_FAIXAS + ' faixas estão ocupadas neste ponto. Tire um som em Sons aqui, ou veja as faixas em Ações, Som.'); return; }
      lembrar('adicionar o som');
      if (!f) { f = { id: novoId(), nome: '', volume: 100, abaixar: false, trechos: [] }; fx.push(f); }
      const fo = fontePorArquivo(P, a);
      f.trechos.push({ id: novoId(), fonte: fo.id, ini: 0, fim: fo.duracao || a.duracao, entra: pos, repetir: false });
      const sobra = total() - pos;
      mudou('Som ' + fo.nome + ', ' + falarTempo(a.duracao) + ', colocado aos ' + falarTempo(pos) + ', na faixa ' + (fx.indexOf(f) + 1) + '.' + (a.duracao > sobra + 50 ? ' O vídeo acaba antes: tocam ' + falarTempo(sobra) + '.' : ''));
      ouvirDeNovo();
    });
  }
  {
    const antes = vozNaFaixa;
    vozNaFaixa = function (p, n) {
      if (!ligado() || !pedido || pedido.tipo !== 'voz' || pedido.projeto !== p.id) return antes(p, n);
      P = p;
      const pos = pontoDoPedido(), ids = pedido.faixas; let r;
      const dita = ouvir(() => { r = antes(p, n); });
      pedido = null;
      const f = faixasDe(p).find(x => !ids.has(x.id));
      if (f) { f.trechos[0].entra = pos; salvar(); desenharProjeto(); setTimeout(() => anunciar('Voz colocada ' + (pos > 20 ? 'na agulha, aos ' + falarTempo(pos) : 'no começo do vídeo') + '. A música de fundo abaixa enquanto ela toca. Desfazer tira.'), 400); }
      else if (dita) anunciar(dita);
      return r;
    };
  }
  /** Som precisa de vídeo por baixo: no projeto vazio ou com a agulha no fim, ele não tocaria. */
  function podeSom() {
    const m = vazio() ? 'O projeto está vazio. Coloque uma cena antes: o som toca por cima dela.' : noFim() ? 'A agulha está no fim do vídeo, e o som não tocaria. Volte a agulha até onde ele deve entrar.' : '';
    if (m) fazer(() => anunciar(m), 'adicionar');
    return !m;
  }
  const cheias = () => { const c = faixasDe(P).length >= MAX_FAIXAS; if (c) fazer(() => anunciar('Já tem ' + MAX_FAIXAS + ' faixas, o máximo. Tire uma em Ações, Som, Faixas de áudio.'), 'adicionar'); return c; };
  const pelo = (tipo, id) => () => { pedir(tipo); $(id).click(); };
  const adicionarMusica = () => { if (podeSom() && !cheias()) pelo('musica', 'b-musica')(); };
  function adicionarVideo() {
    janela('Adicionar vídeo', [
      ['Da galeria', pelo('video', 'b-pr-importar')], ['Gravar agora', pelo('video', 'b-pr-gravar')], ['Buscar no YouTube (não oficial)', pelo('video', 'b-yt-abrir')],
      ['Criar uma cena com IA (entra no fim, ou depois da cena que ela continua)', () => { pedido = null; $('b-pr-ia').click(); }],
      [$('b-pr-montagem').textContent + ' (refaz o vídeo todo)', () => { pedido = null; $('b-pr-montagem').click(); }]
    ]);
  }
  function adicionarFoto() {
    janela('Adicionar foto', [
      ['Escolher na galeria, ouvindo a descrição de cada uma', pelo('foto', 'b-ef-abrir')], ['Uma foto da galeria', pelo('foto', 'b-pr-foto-galeria')], ['Uma foto do app, de Minhas fotos', pelo('foto', 'b-pr-foto')],
      ['Do álbum do projeto (' + fotosDoAlbum(P).length + ')', () => { abrirPainel('fotos'); pedir('foto'); }]
    ]);
  }
  function abrirAdicionar() {
    pedido = null;
    if (projetoTocandoAgora) pararProjetoInteiro();
    const o = vazio() ? null : onde(), meio = o && o.dentro >= 100 && o.dur - o.dentro >= 100;
    const lugar = !o ? 'no projeto vazio' : noFim() ? 'no fim do vídeo' : meio ? 'aos ' + falarTempo(agulha()) + ', no meio da cena ' + (o.i + 1) + '. Vídeo e foto dividem a cena' : 'antes da cena ' + (o.i + 1);
    janela('Adicionar ' + lugar, [
      ['Vídeo', adicionarVideo], ['Foto', adicionarFoto], ['Música', adicionarMusica],
      ['Gravar a minha voz', () => { if (podeSom() && !cheias()) pelo('voz', 'b-audio-gravar-voz')(); }],
      ['Texto', escreverTexto],
      ['Som do celular, tocado uma vez', () => { if (!podeSom()) return; pedir('som'); audioPara = 'enxuto'; if (A) A.escolherAudio(); else { audioPara = 'slides'; anunciar('Escolher áudio só funciona no app.'); } }]
    ]);
  }

  // ---------- Ações ----------
  const editar = foco => () => abrirClipe(onde().i, foco);
  const clicar = id => () => $(id).click();
  const comCena = fn => () => { if (vazio()) fazer(() => anunciar(AVISO_VAZIO), 'adicionar'); else fn(); };
  const grupo = (t, l) => janela(t, l.filter(Boolean));
  function cortarOrganizar() {
    const v = vazio();
    grupo('Cortar e organizar' + (v ? '' : ', cena ' + (onde().i + 1)), v ? [['Lista de cenas e marcadores', () => abrirPainel('linha')]] : [
      cortes.dividir, cortes.comeco(), cortes.fim(), ['Mover', () => mover(false)], duplicar(), ['Juntar', juntar],
      ['Várias cenas de uma vez', clicar('b-multi-cenas')], ['Lista de cenas e marcadores', () => abrirPainel('linha')],
      ['Abrir a cena, com todos os controles', editar()], ['Cursor em tela própria, com som', clicar('b-cursor-projeto')], apagar()
    ]);
  }
  function som() {
    const c = vazio() ? null : cena();
    grupo('Som', [
      c && sonsDaCena(onde().i).length && ['Sons aqui', sonsAqui], c && !mudo(c) && ['Volume da cena ' + (onde().i + 1), volume],
      ['Faixas de áudio (' + faixasDe(P).length + ' de ' + MAX_FAIXAS + ')', () => abrirPainel('audio')],
      ['Tirar o som de um vídeo', clicar('b-som-novo')], ['Estúdio de áudio', clicar('b-audio-novo')]
    ]);
  }
  function aparencia() {
    const v = vazio(), i = v ? -1 : onde().i, c = v ? null : cena(), fundo = $('b-fundo').textContent;
    grupo('Aparência' + (v ? '' : ', cena ' + (i + 1)), [
      c && ['Texto na agulha', escreverTexto], c && (c.imagem ? ['Tempo da foto na tela', tempoDaFoto] : ['Velocidade', velocidade]),
      c && ['Filtro, máscara, brilho e zoom', editar('cl-filtro')], c && c.imagem && ['Movimento da foto', editar('cl-movimento')], i > 0 && ['Transição com a cena anterior', editar('cl-transicao')],
      c && ['Descrever a cena', descreverCenaAgora], [fundo, clicar('b-fundo')],
      !$('b-desc-fundo').hidden && ['Descrever o fundo', clicar('b-desc-fundo')], !$('b-tirar-fundo').hidden && ['Tirar o fundo', () => fazer(clicar('b-tirar-fundo'), 'acoes')]
    ]);
  }
  function oQueFaltaAqui() {
    const r = oQueFalta(P), troca = [[/faixas/, () => abrirPainel('audio')], [/música \(/, adicionarMusica], [/texto/, escreverTexto], [/^Trazer/, pelo('video', 'b-pr-importar')], [/^Gravar/, pelo('video', 'b-pr-gravar')], [/^Montagem/, clicar('b-pr-montagem')]];
    janela('O que falta? ' + r.fala, r.passos.map(([t, fn]) => [t, (troca.find(x => x[0].test(t)) || [0, fn])[1]]));
  }
  function projeto() {
    const perto = marcadoresDe(P).some(m => Math.abs(m.pos - agulha()) <= 5000);
    grupo('Projeto ' + P.nome, [
      ['O que falta?', oQueFaltaAqui], ['Onde estou', () => fazer(ondeEstou, 'acoes')],
      !vazio() && ['Pôr um marcador aqui', () => fazer(() => Visual.mexer('marcar'))], perto && ['Tirar o marcador daqui', () => fazer(() => Visual.mexer('tirarMarcador'))],
      ['Ler a linha do tempo inteira', () => { abrirPainel('linha', true); $('b-lista-falada').click(); }],
      P.clipes.length > 1 && ['Ouvir só as emendas', () => fazer(clicar('b-emendas'), 'tocar')],
      ['Ver o álbum de fotos (' + fotosDoAlbum(P).length + ')', () => abrirPainel('fotos')],
      ['Renomear', () => renomearProjeto(P)], ['Duplicar o projeto', () => duplicarProjeto(P)],
      ['Diagnóstico, para mandar o relatório', () => doProjeto(/^Diagnóstico/)],
      ['Como usar o modo enxuto', () => { ajudaDaqui = true; mostrar('ajuda', 'h-enxuto'); }],
      ['Voltar aos projetos', clicar('b-voltar-projeto')], ['Apagar o projeto (dá para desfazer por 45 segundos)', () => doProjeto(/^Apagar/), true]
    ]);
  }
  function abrirAcoes() {
    origem = 'acoes';
    const h = historico[P.id] || [], r = rotulosHistorico[P.id] || [], tocando = projetoTocandoAgora;
    grupo('Ações', [
      [h.length ? 'Desfazer: ' + (r[r.length - 1] || 'a última mudança') : 'Desfazer (nada para desfazer)', () => fazer(() => { if (desfazer()) desenharProjeto(); }, 'acoes')],
      [ultima ? 'Repetir: ' + ultima.nome : 'Repetir (nada para repetir)', () => { if (ultima && !vazio()) agir(ultima.nome, ultima.fn, 'acoes'); else fazer(() => anunciar('Ainda não há o que repetir. Corte, volume, velocidade, mover, duplicar e apagar podem ser repetidos em outra cena.'), 'acoes'); }],
      tocando && ['Parar de tocar', () => fazer(() => pararProjetoInteiro('Parado.'), 'tocar')],
      ['Cortar e organizar', cortarOrganizar], ['Som', som], ['Aparência', aparencia], ['Projeto', projeto], ['Sair do modo enxuto', () => ligar(false)]
    ]);
  }

  // ---------- os painéis antigos, um por vez ----------
  function abrirPainel(aba, semFoco) {
    if (projetoTocandoAgora) pararProjetoInteiro();
    painel = true; pedido = null;
    selecionarAba(aba, false); desenharProjeto(); aplicar(); Visual.pintar();
    $('tela-projeto').scrollTop = 0; scrollTo(0, 0);
    if (!semFoco) setTimeout(() => $(idxFaixa(abaAtual) >= 0 ? 'h-faixa' : 'h-' + abaAtual).focus(), 60);
  }
  function fecharPainel() {
    pararFaixa();
    painel = false; pedido = null; aplicar(); desenharProjeto();
    $('tela-projeto').scrollTop = 0; scrollTo(0, 0);
    setTimeout(() => focar('linha'), 60);
  }
  fechar.onclick = fecharPainel;

  // ---------- botões e teclado ----------
  voltar.onclick = () => andar(-1);
  avancar.onclick = () => andar(1);
  item.onclick = () => abrirItem('item');
  tocar.onclick = () => { if (vazio()) anunciar(AVISO_VAZIO); else $('b-mini-tocar').click(); };
  adicionar.onclick = () => { origem = 'adicionar'; abrirAdicionar(); };
  exportar.onclick = () => $('b-pr-exportar').click();
  acoes.onclick = abrirAcoes;
  barra.oncontextmenu = e => { e.preventDefault(); abrirItem('linha'); };
  let comMouse = false;
  linha.addEventListener('pointerdown', () => { comMouse = true; });
  // toque de quem enxerga; o toque duplo do TalkBack no app vai para a peça nativa, que fica por cima
  linha.addEventListener('click', e => { comMouse = false; if (vazio()) return; const r = desenho.getBoundingClientRect(); if (e.detail && r.width) levarTempo((e.clientX - r.left) / r.width * total()); });
  barra.addEventListener('input', () => {
    if (vazio()) return;
    const d = +barra.value - agulha();
    if (comMouse || !d) { barra.value = agulha(); return; }
    andar(Math.sign(d));   // leitor de tela que ajusta a barra sem tecla: um ajuste vale um passo
  });
  barra.addEventListener('keydown', e => {
    if (e.altKey || e.ctrlKey || e.metaKey) return;
    const k = e.key;
    if (k === '+' || k === '=') mudarPasso(1);
    else if (k === '-') mudarPasso(-1);
    else if (k === 'Enter') abrirItem('linha');
    else if (k === ' ') tocar.click();
    else if (!/^(Arrow|Page|Home|End)/.test(k)) return;
    else if (vazio()) anunciar(AVISO_VAZIO);
    else if (k === 'ArrowRight' || k === 'ArrowUp') andar(1);
    else if (k === 'ArrowLeft' || k === 'ArrowDown') andar(-1);
    else if (k === 'PageUp') porCena(1);
    else if (k === 'PageDown') porCena(-1);
    else levarTempo(k === 'Home' ? 0 : total());
    e.preventDefault();
  });
  let rolando = 0;
  document.addEventListener('scroll', () => { if (principal() && nativa && !rolando) rolando = requestAnimationFrame(() => { rolando = 0; Visual.pintar(); }); }, true);

  // ---------- ligação com o resto da página ----------
  {
    // a linha nativa chama Visual.passo (volume e peteleco), fazer (menu do TalkBack), irFalando e acoesDaCena (toque duplo)
    const v = Object.assign({}, Visual);
    Visual.passo = d => { if (principal()) andar(d); else v.passo(d); };
    Visual.irFalando = ms => { if (!principal()) v.irFalando(ms); else if (vazio()) anunciar(AVISO_VAZIO); else levarTempo(ms); };
    Visual.acoesDaCena = () => { if (principal()) abrirItem('linha'); else v.acoesDaCena(); };
    Visual.fazer = id => { const a = principal() && ACOES().find(x => x[0] === id); if (a) a[2](); else v.fazer(id); };

    const desenharAntes = desenharProjeto;
    desenharProjeto = function () { const frase = encaixar(); desenharAntes.apply(this, arguments); if (aqui()) Visual.pintar(); if (frase) dizer(frase, 600); };
    const abrirAntes = abrirProjeto;
    abrirProjeto = function (p) { if (P !== p) { painel = false; ultima = null; } if (pedido && pedido.projeto !== p.id) pedido = null; return abrirAntes.apply(this, arguments); };
    const mostrarAntes = mostrar;
    mostrar = function (nome, foco) {
      if (ligado()) {
        // o texto escrito a partir da linha volta para a linha, e não para a tela da cena
        if (voltaDoTexto && telaAtual === 'texto' && nome === 'clipe') { voltaDoTexto = false; $('b-voltar-clipe').onclick(); return; }
        if (nome !== 'texto') voltaDoTexto = false;
        if (nome === 'projetos' || nome === 'inicio') painel = false;
        if (nome === 'projeto') $('pr-relatorio').hidden = true;
      }
      mostrarAntes(nome, foco);
      if (ligado()) { aplicar(); Visual.pintar(); }
    };
    const voltarAntes = window.voltarAndroid;
    window.voltarAndroid = () => {
      if (aqui() && !document.querySelector('dialog[open]')) {
        if (!painel) { $('b-voltar-projeto').click(); return true; }
        if (idxFaixa(abaAtual) < 0) { fecharPainel(); return true; }
      }
      return voltarAntes();
    };
    const ondeAntes = ondeEstou;
    ondeEstou = function () { if (principal() && !vazio()) Visual.fazer('onde'); else ondeAntes(); };
    // as dicas das abas não valem numa tela sem abas
    const visivelAntes = telaVisivelProjeto;
    telaVisivelProjeto = () => !ligado() && visivelAntes();
    const criarAntes = criarProjetoRapido;
    criarProjetoRapido = function () {
      if (!ligado()) return criarAntes();
      const p = novoProjeto();
      abrirProjeto(p, 'b-pr-importar');
      anunciarDepois('Projeto ' + p.nome + ' criado, vazio. Use Adicionar para trazer vídeos, fotos ou gravar. Para trocar o nome, use Ações, Projeto.', 500);
      return p;
    };
    // frases que falam de botões que esta tela não tem
    const trocar = t => {
      t = String(t).replace(', na barra de baixo', ', no botão Ações').replace('nome a ele na Linha do tempo', 'nome a ele em Ações, Cortar e organizar, Lista de cenas e marcadores');
      return pedido && pedido.tipo === 'foto' ? t.replace('no fim do vídeo', 'na agulha') : t;
    };
    const anunciarAntes = anunciar;
    anunciar = t => anunciarAntes(ligado() && t ? trocar(t) : t);
    const janelaAntes = janelaAcoes;
    janelaAcoes = function (t, l, f) { return janelaAntes(t, ligado() ? l.map(a => [trocar(a[0]), a[1], a[2]]) : l, f); };
  }
  let ajudaDaqui = false;
  {
    const antes = $('b-voltar-ajuda').onclick;
    $('b-voltar-ajuda').onclick = () => { const v = ajudaDaqui; ajudaDaqui = false; if (v && P) abrirProjeto(P, 'b-pr-acoes'); else antes(); };
  }
  function ligar(sim) {
    CFG.enxuto = !!sim; salvar(); painel = false; pedido = null;
    $('cf-enxuto').checked = !!sim;
    aplicar();
    if (P) desenharProjeto();
    if (telaAtual === 'projeto') { selecionarAba(abaAtual, false); atualizarPalco(); Visual.pintar(); setTimeout(() => $('t-projeto').focus(), 60); }
    anunciarDepois(sim ? 'Modo enxuto ligado. A tela do projeto agora tem a linha do tempo e quatro botões. Para sair, use Ações.' : 'Modo enxuto desligado. A tela do projeto voltou a ser a de antes. Para ligar de novo, vá em Configurações.', 400);
  }
  $('cf-enxuto').checked = ligado();
  $('cf-enxuto').onchange = () => ligar($('cf-enxuto').checked);
  setTimeout(aplicar, 0);

  return { ligado, pintar, pecas, ligar, abrirAcoes, abrirPainel, opcoes: () => opcoesDoItem().map(a => a[0]), estado: () => ({ painel, passo: ESCADA[iPasso], ultima: ultima && ultima.nome }) };
})();

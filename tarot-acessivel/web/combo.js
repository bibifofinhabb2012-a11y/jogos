// Combo completo (Experimentos, chave "combo"): um roteiro de oráculos para um consulente, ou para várias pessoas de uma vez (lote).
// Cada combo é um MODELO: para cada oráculo, "Automático" (sai sozinho, sem você), "Jogar eu mesmo" (o combo para e deixa você jogar) ou "Pular".
// Só o que sai de dados (mapa astral, numerologia, maia, chinês, biorritmo, runas do nome, cabala do nome, lua) é sempre automático.
// "Jogar eu mesmo" abre a tela real do oráculo, com a pergunta preenchida e uma barra do combo; com a chave "comboMini" ligada,
// abre uma minitela dentro do próprio combo, com um botão Jogar. Tudo vira uma consulta (a ficha e o arquivo saem dela).
// Carregado depois de consulentes.js, consulta-mesa.js, mais-oraculos.js e roda.js.
'use strict';

// O que o combo entrega: a mesma lista serve para a tela e para os textos de divulgação (combo-divulga.js).
const COMBO_INCLUI = [
  { k: 'cartas', txt: 'uma tiragem de cartas para cada pergunta' },
  { k: 'iching', txt: 'I Ching' },
  { k: 'mapa', txt: 'mapa astral' },
  { k: 'calculos', txt: 'numerologia, calendário maia, signo chinês e biorritmo' },
  { k: 'cabala', txt: 'cabala' },
  { k: 'mais', txt: 'chakras, animais de poder, carta de afirmação e mais oráculos de lançamento por pergunta' }
];
function comboResumoIncluso() {
  const t = COMBO_INCLUI.map((x) => x.txt);
  return t.length > 1 ? t.slice(0, -1).join(', ') + ' e ' + t[t.length - 1] : t[0];
}

(() => {
  const lab = (k) => !!(window.labAtivo && window.labAtivo(k));
  const CHAVE = 'tarot.combo.andamento', CHAVE_LOTE = 'tarot.combo.lote';
  const limpa = (s) => String(s || '').replace(/\s+/g, ' ').trim();
  const cfgC = () => { if (!CFG.combo) CFG.combo = {}; return CFG.combo; };
  const pulou = (motivo) => ({ pulou: motivo });
  const dorme = (ms) => new Promise((r) => setTimeout(r, ms));
  const MAX_LOTE = 30;

  // ------------------------------------------------------------ os motores (sem tela; não gravam nada)
  const comPerg = (pergunta, fn) => { const el = $('or-pergunta'); const ant = el.value; el.value = pergunta || ''; try { return fn(); } finally { el.value = ant; } };
  const tiragensDoCombo = () => todasTiragens().filter((t) => !t.livre && !t.ilimitada && !t.montes && t.pos && t.pos.length <= 12 && !t.pos.some((p) => p.grupo));

  function rCartas(q, e, pergunta) {
    const b = acharBaralho(e.baralhoId);
    if (!b) return pulou('o baralho escolhido não existe mais');
    const t = tiragensDoCombo().find((x) => x.id === e.tiragemId) || TIRAGENS.find((x) => x.id === 'tres');
    const prob = problemaDaTiragem(b, t);
    if (prob) return pulou('não dá para tirar ' + t.nome + ': ' + prob);
    const ids = cartasDoMonte(b).map((c) => c.id);
    for (let i = ids.length - 1; i > 0; i--) { const j = aleatorio(i + 1); [ids[i], ids[j]] = [ids[j], ids[i]]; }
    const cartas = ids.slice(0, t.pos.length).map((id) => {
      const c = acharCarta(b, id);
      const inv = !!e.inv && aleatorio(2) === 1 && !naoInverteCarta(b.id, id);
      return { id, nome: c ? c.nome : '?', inv };
    });
    const leit = {
      id: 't' + Date.now().toString(36) + Math.random().toString(36).slice(2, 5), data: Date.now(), cliente: e.nome, pergunta: pergunta || '',
      baralhoId: b.id, baralhoNome: b.nome,
      tiragem: { id: t.id, nome: t.nome, pos: t.pos, explica: t.explica || '', montes: t.montes, ilimitada: false, porLinha: t.porLinha },
      cartas, extras: 0, invertidas: !!e.inv, embaralhadas: 4, travado: true, ordemTirada: cartas.map((_, i) => i),
      consultaId: q.id, consulenteId: q.consulenteId
    };
    return { leit };
  }

  function rIching(pergunta) {
    const linhas = [];
    for (let i = 0; i < 6; i++) {
      let caras = 0;
      for (let k = 0; k < 3; k++) if (aleatorio(2) === 1) caras++;
      linhas.push({ soma: caras * 3 + (3 - caras) * 2, caras });
    }
    const r = icResultado(linhas);
    return { tipo: 'iching', titulo: 'Hexagrama ' + r.h[0] + ', ' + r.h[3], pergunta, texto: r.partes.join('\n') };
  }

  function rMapa(e) {
    if (!e.nasc) return pulou('faltou a data de nascimento');
    if (typeof mpCalcular !== 'function' || typeof Astronomy === 'undefined') return pulou('o cálculo do mapa não carregou; feche e abra o Ânima');
    if (!e.lugar) return pulou('faltou a cidade de nascimento');
    const cid = mptBuscarCidades(e.lugar)[0];
    if (!cid) return pulou('não achei a cidade "' + e.lugar + '" na lista de cidades do Brasil; escreva como Campinas SP');
    const en = mptLer({ nome: e.nome, data: e.nasc, hora: e.hora || '', semhora: !e.hora, lugar: 'c' + cid[0], lat: '', lon: '', fusoauto: 'auto', fuso: '', casas: 'placidus' });
    if (en.erro) return pulou(en.erro);
    const r = mpCalcular({ ano: en.dt.y, mes: en.dt.m, dia: en.dt.d, hora: en.hora, min: en.min, fuso: en.fuso, lat: en.lat, lon: en.lon, casas: en.casas });
    const lei = mptLeitura(r);
    return { tipo: 'mapa', titulo: 'Mapa astral' + (e.nome ? ' de ' + e.nome : ''), texto: mptFrases(r, en).join('\n') + (lei && lei.length ? '\n\nLeitura\n' + lei.join('\n') : '') };
  }

  function rCalc(id, e) {
    const m = CL_MODOS.find((x) => x.id === id);
    if (!m) return pulou('este cálculo não existe nesta versão');
    const dt = e.nasc ? clData(e.nasc) : null;
    if (['tzolkin', 'chines', 'bio'].includes(id) && !dt) return pulou('faltou a data de nascimento');
    if (['runas', 'numerologia'].includes(id) && !e.nome && !dt) return pulou('faltou o nome');
    const v = { nome: m.campos.includes('nome') ? e.nome : '', busca: '', nasc: m.campos.includes('nasc') ? dt : null, ref: null };
    const r = m.calc(v);
    if (!r || r.erro) return pulou(r && r.erro ? r.erro : 'o cálculo não devolveu resultado');
    return { tipo: 'calculos', titulo: r.titulo, texto: r.partes.join('\n') };
  }

  function rCabala(e) {
    if (!e.nome) return pulou('faltou o nome');
    const r = cbNome(e.nome);
    if (r.erro) return pulou(r.erro);
    return { tipo: 'cabala', titulo: r.titulo, texto: r.partes.join('\n') };
  }

  function rMais(id, acaoId, pergunta) {
    const def = MAIS.find((x) => x.id === id);
    if (!def) return pulou('este oráculo não existe nesta versão');
    const ac = def.acoes.find((a) => a.id === acaoId) || def.acoes[0];
    const r = ac.fazer({ pergunta: pergunta || '', campo: '', selecao: def.seletor ? def.seletor.opcoes[0][0] : '' });
    if (!r) return pulou('o oráculo não devolveu resultado');
    r.pergunta = pergunta || ''; r.oraculo = id; r.data = new Date().toISOString();
    return { tipo: 'mais', titulo: def.nome + ': ' + r.titulo, pergunta, texto: maisTexto(def, r).join('\n') };
  }

  function rRapido(qual, pergunta) {
    const r = comPerg(pergunta, () => (qual === 'simnao' ? orSimNao() : qual === 'pendulo' ? orPendulo() : orOgham(3)));
    return { tipo: 'oraculos', titulo: r.titulo, pergunta, texto: r.partes.join('\n') };
  }

  /** Mostra o resultado de um motor como texto (para a minitela). */
  const tituloDe = (r) => (r.leit ? csItemDeLeitura(r.leit, '').titulo : r.titulo);
  const textoDe = (r) => (r.leit ? csItemDeLeitura(r.leit, '').texto : r.texto);
  /** Guarda o resultado de um motor na consulta. */
  function gravar(q, r) {
    if (r.leit) {
      historico.unshift(r.leit);
      if (historico.length > 300) historico.length = 300;
      guardar('tarot.historico', historico);
    } else {
      q.itens.push({ id: csId('i'), tipo: r.tipo, titulo: r.titulo, pergunta: r.pergunta || '', texto: r.texto, data: Date.now(), nota: '', recado: '' });
      csSalvarQ();
    }
  }
  const contagem = (q) => q.itens.length + historico.filter((h) => h.consultaId === q.id).length;

  // ------------------------------------------------------------ o catálogo: tudo que um combo pode ter
  // g: 'pessoa' (uma vez por pessoa) ou 'pergunta' (uma vez por pergunta). so: 'auto' = só automático (sai de dados, não tem jogada).
  // tela: como abrir a tela real do oráculo no modo "Jogar eu mesmo".
  const abrirTela = (oid, tela, depois) => (q, e, pg) => {
    csDefinirAtiva(q.id); if (typeof csReiniciar === 'function') csReiniciar(oid);
    pilha.length = 0; pilha.push('inicio'); pilha.push('combo');
    ir(tela, true);
    if (depois) depois(e, pg);
  };
  const abrirMais = (id) => abrirTela('mais', 'mais', (e, pg) => { const d = MAIS.find((x) => x.id === id); if (d) { maisAbrir(d); $('ms-pergunta').value = pg || ''; } });
  const CAT = [
    { k: 'mapa', g: 'pessoa', so: 'auto', nome: 'Mapa astral', motor: (q, e) => rMapa(e) },
    { k: 'numerologia', g: 'pessoa', so: 'auto', nome: 'Numerologia', motor: (q, e) => rCalc('numerologia', e) },
    { k: 'tzolkin', g: 'pessoa', so: 'auto', nome: 'Calendário maia', motor: (q, e) => rCalc('tzolkin', e) },
    { k: 'chines', g: 'pessoa', so: 'auto', nome: 'Signo chinês', motor: (q, e) => rCalc('chines', e) },
    { k: 'bio', g: 'pessoa', so: 'auto', nome: 'Biorritmo', motor: (q, e) => rCalc('bio', e) },
    { k: 'runas', g: 'pessoa', so: 'auto', nome: 'Runas do nome', motor: (q, e) => rCalc('runas', e) },
    { k: 'cabala', g: 'pessoa', so: 'auto', nome: 'Cabala do nome', motor: (q, e) => rCabala(e) },
    { k: 'lua', g: 'pessoa', so: 'auto', nome: 'Lua do dia', motor: (q, e) => rCalc('lua', e) },
    { k: 'chakras', g: 'pessoa', nome: 'Chakras', motor: () => rMais('chakras', 'sete', ''), abrir: abrirMais('chakras') },
    { k: 'animais', g: 'pessoa', nome: 'Animais de poder', motor: () => rMais('animais', 'tres', ''), abrir: abrirMais('animais') },
    { k: 'afirmacao', g: 'pessoa', nome: 'Carta de afirmação', motor: () => rMais('afirmacao', 'tirar', ''), abrir: abrirMais('afirmacao') },
    {
      k: 'cartas', g: 'pergunta', nome: 'Cartas', motor: (q, e, pg) => rCartas(q, e, pg),
      abrir: abrirTela('cartas', 'escolha', (e, pg) => {
        $('e-pergunta').value = pg || '';
        if (e.baralhoId && BARALHOS.some((b) => b.id === e.baralhoId)) $('e-baralho').value = e.baralhoId;
        if (e.tiragemId) $('e-tiragem').value = e.tiragemId;
        $('e-invertidas').checked = !!e.inv;
        atualizarEscolha();
      })
    },
    { k: 'iching', g: 'pergunta', nome: 'I Ching', motor: (q, e, pg) => rIching(pg), abrir: abrirTela('iching', 'iching', (e, pg) => { $('ic-pergunta').value = pg || ''; }) },
    { k: 'livro', g: 'pergunta', nome: 'Livro das respostas', motor: (q, e, pg) => rMais('livro', 'abrir', pg), abrir: abrirMais('livro') },
    { k: 'astragalo', g: 'pergunta', nome: 'Ossos', motor: (q, e, pg) => rMais('astragalo', 'jogar', pg), abrir: abrirMais('astragalo') },
    { k: 'varetas', g: 'pergunta', nome: 'Varetas chinesas', motor: (q, e, pg) => rMais('varetas', 'tirar', pg), abrir: abrirMais('varetas') },
    { k: 'omikuji', g: 'pergunta', nome: 'Omikuji', motor: (q, e, pg) => rMais('omikuji', 'tirar', pg), abrir: abrirMais('omikuji') },
    { k: 'litomancia', g: 'pergunta', nome: 'Pedras', motor: (q, e, pg) => rMais('litomancia', 'tres', pg), abrir: abrirMais('litomancia') },
    { k: 'pendulo', g: 'pergunta', nome: 'Pêndulo', motor: (q, e, pg) => rRapido('pendulo', pg), abrir: abrirTela('oraculos', 'oraculos', (e, pg) => { $('or-pergunta').value = pg || ''; }), dica: 'Use o botão do pêndulo.' },
    { k: 'simnao', g: 'pergunta', nome: 'Sim ou não', motor: (q, e, pg) => rRapido('simnao', pg), abrir: abrirTela('oraculos', 'oraculos', (e, pg) => { $('or-pergunta').value = pg || ''; }), dica: 'Use o botão de sim ou não.' },
    { k: 'ogham', g: 'pergunta', nome: 'Ogham', motor: (q, e, pg) => rRapido('ogham', pg), abrir: abrirTela('oraculos', 'oraculos', (e, pg) => { $('or-pergunta').value = pg || ''; }), dica: 'Use o botão do Ogham.' }
  ];
  const catDe = (k) => CAT.find((c) => c.k === k);

  // ------------------------------------------------------------ os modelos de combo
  const modosDe = (f) => { const m = {}; CAT.forEach((c) => { m[c.k] = f(c); }); return m; };
  const MODELOS_FIXOS = [
    { id: 'padrao', nome: 'Combo completo', fixo: true, modos: modosDe((c) => (c.so ? 'auto' : ['chakras', 'animais', 'afirmacao', 'cartas', 'iching', 'livro', 'astragalo'].includes(c.k) ? 'guiado' : 'pula')) },
    { id: 'todos', nome: 'Todos os oráculos, jogando eu mesmo', fixo: true, modos: modosDe((c) => (c.so ? 'auto' : 'guiado')) },
    { id: 'automatico', nome: 'Tudo automático, sem eu jogar', fixo: true, modos: modosDe(() => 'auto') }
  ];
  const todosModelos = () => MODELOS_FIXOS.concat(cfgC().modelos || []);
  const modeloDe = (id) => todosModelos().find((m) => m.id === id) || MODELOS_FIXOS[0];
  const modosCompletos = (m) => modosDe((c) => (m && m[c.k]) || (c.so ? 'auto' : 'pula'));

  // ------------------------------------------------------------ o plano de uma pessoa
  /** Os passos que sobram depois dos modos do combo. Cada passo: {id, c, modo, rotulo, pergunta}. */
  function comboPlano(e) {
    const modos = modosCompletos(e.modos), passos = [];
    CAT.filter((c) => c.g === 'pessoa').forEach((c) => { if (modos[c.k] !== 'pula') passos.push({ id: c.k, c, modo: modos[c.k], rotulo: c.nome, pergunta: '' }); });
    const pergs = (e.perguntas || []).length ? e.perguntas : [''];
    pergs.forEach((pg, i) => {
      CAT.filter((c) => c.g === 'pergunta').forEach((c) => {
        if (modos[c.k] === 'pula') return;
        passos.push({ id: 'p' + (i + 1) + '-' + c.k, c, modo: modos[c.k], rotulo: (e.perguntas.length ? 'Pergunta ' + (i + 1) : 'Leitura geral') + ': ' + c.nome, pergunta: pg });
      });
    });
    return passos;
  }

  // ------------------------------------------------------------ a tela
  const PARTES = ['form', 'andamento', 'mini', 'fim'];
  const parte = (nome) => { PARTES.forEach((p) => { $('combo-' + p).hidden = p !== nome; }); };
  const lerAnd = () => { const a = guardado(CHAVE, null); if (a && !a.fila) { guardar(CHAVE, null); return null; } return a; };
  const gravarAnd = (a) => guardar(CHAVE, a);
  const dataBr = (iso) => (iso ? iso.split('-').reverse().join('/') : '');

  function opcoesDaTela() {
    const m = modeloDe($('combo-modelo').value);
    return { modelo: m.id, modos: modosCompletos(m.modos), baralhoId: $('combo-baralho').value, tiragemId: $('combo-tiragem').value, inv: $('combo-inv').checked };
  }
  const entradaDe = (c, perguntas, o) => ({
    nome: c.nome, nasc: dataBr(c.nasc), hora: c.hora || '', lugar: c.lugar || '', perguntas,
    baralhoId: o.baralhoId, tiragemId: o.tiragemId, inv: o.inv, modos: Object.assign({}, o.modos), cid: c.id
  });
  function entradaDaTela() {
    const perguntas = [1, 2, 3, 4, 5].map((n) => limpa($('combo-p' + n).value)).filter(Boolean);
    return Object.assign(opcoesDaTela(), {
      nome: limpa($('combo-nome').value), nasc: limpa($('combo-nasc').value), hora: limpa($('combo-hora').value), lugar: limpa($('combo-lugar').value), perguntas
    });
  }
  function atualizarConta() {
    const o = opcoesDaTela(), np = entradaDaTela().perguntas.length;
    const pl = comboPlano(Object.assign({ perguntas: entradaDaTela().perguntas }, o));
    const auto = pl.filter((p) => p.modo === 'auto').length, eu = pl.length - auto;
    $('combo-conta').textContent = 'Vão ser ' + csPlural(pl.length, 'passo', 'passos') + ': ' + csPlural(auto, 'automático', 'automáticos') + ' e ' + eu + (eu === 1 ? ' para você jogar' : ' para você jogar')
      + (np ? ', com ' + csPlural(np, 'pergunta', 'perguntas') : ', sem perguntas (leitura geral)') + '.';
    $('combo-modelo-info').textContent = lab('comboMini') ? 'Minitelas ligadas: o que você joga aparece aqui dentro do combo.' : 'O que você joga abre a tela de cada oráculo, com a pergunta já preenchida.';
    const fixo = modeloDe($('combo-modelo').value).fixo;
    $('combo-editar').textContent = fixo ? 'Copiar este combo para editar' : 'Editar este combo';
  }

  function montarOpcoes() {
    const c = cfgC();
    const sm = $('combo-modelo'); sm.innerHTML = '';
    todosModelos().forEach((m) => { const o = document.createElement('option'); o.value = m.id; o.textContent = m.nome; sm.appendChild(o); });
    sm.value = todosModelos().some((m) => m.id === c.modeloId) ? c.modeloId : 'padrao';
    const sb = $('combo-baralho'); sb.innerHTML = '';
    BARALHOS.forEach((b) => { const o = document.createElement('option'); o.value = b.id; o.textContent = descreverBaralho(b); sb.appendChild(o); });
    sb.value = BARALHOS.some((b) => b.id === c.baralho) ? c.baralho : CFG.baralho;
    const st = $('combo-tiragem'); st.innerHTML = '';
    tiragensDoCombo().forEach((t) => { const o = document.createElement('option'); o.value = t.id; o.textContent = t.nome; st.appendChild(o); });
    st.value = tiragensDoCombo().some((t) => t.id === c.tiragem) ? c.tiragem : 'tres';
    $('combo-inv').checked = c.inv != null ? !!c.inv : !!CFG.invertidas;
  }

  // ---- o lote: várias pessoas, só com as perguntas
  let lote = [];
  const salvarLote = () => guardar(CHAVE_LOTE, lote);
  function listaConsulentes() { return consulentes.slice().sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')); }
  function desenharLote() {
    const box = $('combo-lote'); box.innerHTML = '';
    lote.forEach((r, i) => {
      const n = i + 1;
      const fs = document.createElement('fieldset'); const lg = document.createElement('legend'); lg.textContent = 'Pessoa ' + n; fs.appendChild(lg);
      const l1 = document.createElement('label'); l1.htmlFor = 'lote-c-' + n; l1.textContent = 'Consulente da pessoa ' + n; fs.appendChild(l1);
      const sel = document.createElement('select'); sel.id = 'lote-c-' + n;
      const novo = document.createElement('option'); novo.value = ''; novo.textContent = 'Novo consulente (digite o nome abaixo)'; sel.appendChild(novo);
      listaConsulentes().forEach((c) => { const o = document.createElement('option'); o.value = c.id; o.textContent = c.nome; sel.appendChild(o); });
      sel.value = r.c || ''; sel.onchange = () => { r.c = sel.value; salvarLote(); }; fs.appendChild(sel);
      const l2 = document.createElement('label'); l2.htmlFor = 'lote-n-' + n; l2.textContent = 'Nome, só se for consulente novo'; fs.appendChild(l2);
      const inp = document.createElement('input'); inp.type = 'text'; inp.id = 'lote-n-' + n; inp.autocomplete = 'off'; inp.value = r.n || ''; inp.oninput = () => { r.n = inp.value; salvarLote(); }; fs.appendChild(inp);
      const l3 = document.createElement('label'); l3.htmlFor = 'lote-p-' + n; l3.textContent = 'Perguntas da pessoa ' + n + ', uma por linha, até 5'; fs.appendChild(l3);
      const ta = document.createElement('textarea'); ta.id = 'lote-p-' + n; ta.rows = 4; ta.value = r.p || ''; ta.oninput = () => { r.p = ta.value; salvarLote(); }; fs.appendChild(ta);
      const rm = document.createElement('button'); rm.type = 'button'; rm.textContent = 'Tirar a pessoa ' + n + ' do lote'; rm.onclick = () => { lote.splice(i, 1); salvarLote(); desenharLote(); falar('Pessoa tirada do lote.'); $('combo-lote-mais').focus(); }; fs.appendChild(rm);
      box.appendChild(fs);
    });
    $('combo-lote-rodar').hidden = !lote.length;
    $('combo-lote-rodar').textContent = 'Rodar o lote de ' + csPlural(lote.length, 'pessoa', 'pessoas');
  }
  $('combo-lote-mais').onclick = () => {
    if (lote.length >= MAX_LOTE) { falar('O lote já tem ' + MAX_LOTE + ' pessoas.', true); return; }
    lote.push({ c: '', n: '', p: '' }); salvarLote(); desenharLote();
    falar('Pessoa ' + lote.length + ' adicionada.'); $('lote-c-' + lote.length).focus();
  };

  PREPARAR.combo = () => {
    liberar('pausa');
    $('combo-barra').hidden = true;
    const sel = $('combo-consulente'); sel.innerHTML = '';
    const novo = document.createElement('option'); novo.value = ''; novo.textContent = 'Novo consulente (digite o nome abaixo)'; sel.appendChild(novo);
    listaConsulentes().forEach((x) => { const o = document.createElement('option'); o.value = x.id; o.textContent = x.nome; sel.appendChild(o); });
    ['nome', 'nasc', 'hora', 'lugar'].forEach((k) => { $('combo-' + k).value = ''; });
    [1, 2, 3, 4, 5].forEach((n) => { $('combo-p' + n).value = ''; });
    montarOpcoes();
    lote = guardado(CHAVE_LOTE, []) || []; if (!Array.isArray(lote)) lote = [];
    desenharLote();
    if (fimDados) { desenharFim(); parte('fim'); return; }
    const a = lerAnd();
    $('combo-retomar').hidden = !a;
    if (a) {
      const feitos = a.fila.reduce((s, j) => s + j.feitos.length, 0), total = a.fila.reduce((s, j) => s + comboPlano(j.entrada).length, 0);
      $('combo-retomar-txt').textContent = 'Há um combo parado' + (a.fila.length > 1 ? ' (lote de ' + a.fila.length + ' pessoas)' : ' de ' + (a.fila[0].entrada.nome || 'consulente')) + ': ' + feitos + ' de ' + total + ' passos feitos.';
    }
    parte('form'); atualizarConta();
  };
  $('combo-consulente').onchange = () => {
    const x = csConsulente($('combo-consulente').value);
    $('combo-nome').value = x ? x.nome : '';
    $('combo-nasc').value = x ? dataBr(x.nasc) : '';
    $('combo-hora').value = x ? x.hora || '' : ''; $('combo-lugar').value = x ? x.lugar || '' : '';
    atualizarConta();
  };
  ['combo-modelo', 'combo-baralho', 'combo-tiragem', 'combo-inv', 'combo-p1', 'combo-p2', 'combo-p3', 'combo-p4', 'combo-p5'].forEach((id) => $(id).addEventListener('change', atualizarConta));

  // ------------------------------------------------------------ rodar
  let rodando = false, cancelar = false, token = 0, espera = null, guiado = null, fimDados = null;
  /** Solta o passo guiado que está esperando você (resultado: {ok}, {pulou} ou 'pausa'). */
  function liberar(r) { if (espera) { const e = espera; espera = null; guiado = null; $('combo-barra').hidden = true; e.resolve(r); } }

  // a barra do combo mora na tela do oráculo que está aberta
  function posicionarBarra(tela) {
    const b = $('combo-barra');
    if (!guiado || guiado.tela !== tela) { b.hidden = true; return; }
    const sec = $('tela-' + tela), h = sec && sec.querySelector('h2');
    if (!sec) return;
    if (h) h.parentNode.insertBefore(b, h.nextSibling); else sec.insertBefore(b, sec.firstChild);
    b.hidden = false;
  }
  const irAntesCombo = ir;
  ir = function (...args) { const r = irAntesCombo.apply(this, args); posicionarBarra(args[0]); return r; };

  function atualizarBarra(g) {
    $('combo-barra-titulo').textContent = 'Combo de ' + g.nome + ': passo ' + g.n + ' de ' + g.total;
    $('combo-barra-txt').textContent = g.rotulo + (g.pergunta ? '. Pergunta: ' + g.pergunta : '') + '. ' + (g.c.dica ? g.c.dica + ' ' : '') + 'Jogue do seu jeito; o resultado fica guardado sozinho. Quando terminar, toque em Terminei.';
  }
  function realPasso(g) {
    return new Promise((resolve) => {
      espera = { resolve };
      guiado = Object.assign(g, { tela: null, ini: contagem(g.q) });
      csDefinirAtiva(g.q.id);
      g.c.abrir(g.q, g.entrada, g.pergunta);
      guiado.tela = telaAtual;
      atualizarBarra(g); posicionarBarra(telaAtual);
      falar('Passo ' + g.n + ' de ' + g.total + ', ' + g.nome + ': ' + g.rotulo + '. Jogue, e quando terminar toque em Terminei, próximo passo.', true);
    });
  }
  $('combo-barra-prox').onclick = async () => {
    if (!guiado) return;
    const g = guiado, salvou = contagem(g.q) > g.ini;
    if (!salvou && !(await perguntar('Nada foi guardado neste passo ainda. Seguir mesmo assim?', { sim: 'Seguir', nao: 'Ficar aqui' }))) return;
    liberar(salvou ? { ok: 1 } : pulou('nada foi jogado'));
  };
  $('combo-barra-pular').onclick = () => { if (guiado) liberar(pulou('você pulou este passo')); };
  $('combo-barra-pausa').onclick = () => { if (guiado) liberar('pausa'); };

  // a minitela: o mesmo passo, dentro do combo, com um botão Jogar
  function miniPasso(g) {
    return new Promise((resolve) => {
      espera = { resolve };
      guiado = Object.assign(g, { tela: 'combo-mini' });
      let r = null;
      parte('mini');
      $('mini-titulo').textContent = g.rotulo;
      $('mini-sub').textContent = 'Combo de ' + g.nome + ', passo ' + g.n + ' de ' + g.total + (g.pergunta ? '. Pergunta: ' + g.pergunta : '. Sem pergunta específica.');
      $('mini-res').hidden = true; $('mini-texto').textContent = ''; $('mini-guardar').hidden = true;
      $('mini-jogar').textContent = 'Jogar';
      $('mini-jogar').onclick = () => {
        const x = g.c.motor(g.q, g.entrada, g.pergunta);
        if (x.pulou) { falar('Não deu para jogar: ' + x.pulou, true); $('mini-texto').textContent = x.pulou; $('mini-res').hidden = false; return; }
        r = x;
        $('mini-res-titulo').textContent = tituloDe(r); $('mini-texto').textContent = textoDe(r); $('mini-res').hidden = false; $('mini-guardar').hidden = false;
        $('mini-jogar').textContent = 'Jogar de novo';
        falar(tituloDe(r) + '. ' + textoDe(r).split('\n')[0], true);
        $('mini-res-titulo').focus();
      };
      $('mini-guardar').onclick = () => { if (!r) return; gravar(g.q, r); if (typeof somOraculo === 'function') { try { somOraculo('consulta', 'acao'); } catch (e) { /* som é enfeite */ } } liberar({ ok: 1 }); };
      $('mini-pular').onclick = () => liberar(pulou('você pulou este passo'));
      $('mini-pausa').onclick = () => liberar('pausa');
      falar('Passo ' + g.n + ' de ' + g.total + ', ' + g.nome + ': ' + g.rotulo + '. Toque em Jogar.', true);
      setTimeout(() => $('mini-titulo').focus(), 100);
    });
  }

  async function executar(and) {
    if (rodando) liberar('pausa');
    const meu = ++token; rodando = true; cancelar = false; fimDados = null;
    and.fila.forEach((j) => { j.q = consultas.find((x) => x.id === j.qid); });
    if (and.fila.some((j) => !j.q)) { rodando = false; falar('Não achei uma das consultas deste combo.', true); parte('form'); return; }
    const planos = and.fila.map((j) => comboPlano(j.entrada));
    const total = planos.reduce((s, p) => s + p.length, 0);
    const feitosTotal = () => and.fila.reduce((s, j) => s + j.feitos.length, 0);
    parte('andamento');
    $('combo-status').textContent = 'Começando'; $('combo-cancelar').focus();
    const grava = () => gravarAnd({ fila: and.fila.map((j) => ({ qid: j.qid, entrada: j.entrada, feitos: j.feitos, pulos: j.pulos })) });
    const quem = (j) => (and.fila.length > 1 ? 'Pessoa ' + (and.fila.indexOf(j) + 1) + ' de ' + and.fila.length + ', ' + j.entrada.nome + ': ' : '');

    // 1) tudo que é automático, de todas as pessoas
    for (let ji = 0; ji < and.fila.length && !cancelar; ji++) {
      const j = and.fila[ji];
      for (const ps of planos[ji]) {
        if (cancelar || meu !== token) break;
        if (ps.modo !== 'auto' || j.feitos.includes(ps.id)) continue;
        const txt = quem(j) + 'passo ' + (feitosTotal() + 1) + ' de ' + total + ', ' + ps.rotulo;
        $('combo-status').textContent = txt; if (and.fila.length === 1) falar(txt, true);
        let r;
        try { r = ps.c.motor(j.q, j.entrada, ps.pergunta); } catch (err) { r = pulou('erro inesperado (' + limpa(err && err.message) + ')'); }
        if (r && r.pulou) j.pulos.push({ rotulo: ps.rotulo, motivo: r.pulou }); else if (r) gravar(j.q, r);
        j.feitos.push(ps.id); grava();
        await dorme(20);
      }
    }
    if (meu !== token) return;
    if (cancelar) { rodando = false; parte('form'); PREPARAR.combo(); falar('Combo pausado em ' + feitosTotal() + ' de ' + total + '. Toque em Continuar o combo quando quiser.', true); return; }
    if (and.fila.length > 1) falar('Os passos automáticos de todo o lote terminaram.', true);

    // 2) o que é para você jogar, pessoa por pessoa
    for (let ji = 0; ji < and.fila.length; ji++) {
      const j = and.fila[ji];
      for (const ps of planos[ji]) {
        if (ps.modo !== 'guiado' || j.feitos.includes(ps.id)) continue;
        const g = { q: j.q, entrada: j.entrada, c: ps.c, rotulo: ps.rotulo, pergunta: ps.pergunta, nome: j.entrada.nome, n: feitosTotal() + 1, total };
        const r = await (lab('comboMini') ? miniPasso(g) : realPasso(g));
        if (meu !== token) return;
        if (r === 'pausa') {
          rodando = false; grava();
          if (telaAtual !== 'combo') ir('combo', true); else PREPARAR.combo();
          falar('Combo pausado em ' + feitosTotal() + ' de ' + total + '. Toque em Continuar o combo quando quiser.', true);
          return;
        }
        if (r && r.pulou) j.pulos.push({ rotulo: ps.rotulo, motivo: r.pulou });
        j.feitos.push(ps.id); grava();
      }
    }
    rodando = false;

    // 3) fim
    fimDados = { jobs: and.fila.map((j) => {
      const q = j.q, tipos = new Set(q.itens.map((x) => x.tipo));
      historico.forEach((h) => { if (h.consultaId === q.id) tipos.add('cartas'); });
      q.oraculos = CS_ORACULOS.map((o) => o.id).filter((id) => tipos.has(id)); csSalvarQ();
      return { qid: q.id, nome: j.entrada.nome, pulos: j.pulos, feitos: planos[and.fila.indexOf(j)].length - j.pulos.length };
    }) };
    guardar(CHAVE, null);
    if (and.lote) { lote = []; salvarLote(); }
    if (and.fila.length === 1) csDefinirAtiva(and.fila[0].q.id);
    if (telaAtual !== 'combo') ir('combo', true); else { desenharFim(); parte('fim'); }
    falar($('combo-fim-txt').textContent, true);
    setTimeout(() => $('combo-fim-titulo').focus(), 150);
  }

  function desenharFim() {
    const d = fimDados, un = d.jobs.length === 1;
    const feitos = d.jobs.reduce((s, j) => s + j.feitos, 0), pulos = d.jobs.reduce((s, j) => s + j.pulos.length, 0);
    $('combo-fim-titulo').textContent = un ? 'Combo pronto' : 'Lote pronto';
    $('combo-fim-txt').textContent = (un ? 'Combo de ' + d.jobs[0].nome : 'Lote de ' + csPlural(d.jobs.length, 'pessoa', 'pessoas')) + ' pronto: ' + csPlural(feitos, 'resultado guardado', 'resultados guardados') + (pulos ? ', ' + csPlural(pulos, 'passo pulado', 'passos pulados') + '.' : '.');
    const ul = $('combo-pulos'); ul.innerHTML = '';
    d.jobs.forEach((j) => j.pulos.forEach((x) => { const li = document.createElement('li'); li.textContent = (un ? '' : j.nome + ', ') + x.rotulo + ': ' + x.motivo; ul.appendChild(li); }));
    $('combo-pulos-titulo').hidden = !pulos;
    const ab = $('combo-abrir-lista'); ab.innerHTML = '';
    d.jobs.forEach((j) => {
      const li = document.createElement('li'), b = document.createElement('button'); b.type = 'button';
      b.textContent = 'Abrir a consulta de ' + j.nome; b.onclick = () => csAbrirConsulta(j.qid); li.appendChild(b); ab.appendChild(li);
    });
  }

  function novaConsulta(c) {
    const q = { id: csId('q'), consulenteId: c.id, data: Date.now(), pergunta: '', tema: cfgC().nomeCombo || 'Combo completo', oraculos: [], itens: [], nota: '', recado: '', proxima: '', v2: 1, combo: true };
    consultas.unshift(q); csSalvarQ();
    return q;
  }
  const guardarOpcoes = (o) => { Object.assign(cfgC(), { baralho: o.baralhoId, tiragem: o.tiragemId, inv: o.inv, modeloId: o.modelo }); salvarCfg(); };

  $('combo-iniciar').onclick = () => {
    const e = entradaDaTela();
    if (!e.nome) { falar('Escreva o nome do consulente ou escolha um da lista.', true); $('combo-nome').focus(); return; }
    if (e.nasc && !clData(e.nasc)) { falar('Não entendi a data de nascimento. Escreva dia, mês e ano, por exemplo 25/03/1990.', true); $('combo-nasc').focus(); return; }
    if (e.hora && mptHora(e.hora) === undefined) { falar('Não entendi a hora. Escreva assim: 14:30.', true); $('combo-hora').focus(); return; }
    if (!BARALHOS.length) { falar('Não há baralho para as cartas.', true); return; }
    if (!comboPlano(e).length) { falar('Este combo está sem nenhum oráculo. Edite o combo e escolha pelo menos um.', true); return; }
    guardarOpcoes(e);
    const c = csPorNome(e.nome, true);
    if (e.nasc) { const d = clData(e.nasc); c.nasc = d.y + '-' + String(d.m).padStart(2, '0') + '-' + String(d.d).padStart(2, '0'); }
    if (e.hora) c.hora = e.hora;
    if (e.lugar) c.lugar = e.lugar;
    csSalvarC();
    const q = novaConsulta(c);
    const and = { fila: [{ qid: q.id, entrada: Object.assign(e, { cid: c.id }), feitos: [], pulos: [] }] };
    gravarAnd(and); executar(and);
  };

  $('combo-lote-rodar').onclick = () => {
    const o = opcoesDaTela();
    if (!BARALHOS.length) { falar('Não há baralho para as cartas.', true); return; }
    const linhas = [];
    for (let i = 0; i < lote.length; i++) {
      const r = lote[i], nome = limpa(r.n), c0 = r.c ? csConsulente(r.c) : null;
      const perguntas = String(r.p || '').split('\n').map(limpa).filter(Boolean);
      if (!c0 && !nome) { falar('A pessoa ' + (i + 1) + ' está sem consulente e sem nome. Escolha um da lista ou escreva o nome.', true); $('lote-c-' + (i + 1)).focus(); return; }
      if (perguntas.length > 5) { falar('A pessoa ' + (i + 1) + ' tem ' + perguntas.length + ' perguntas; o combo usa até 5. Tire as que sobram.', true); $('lote-p-' + (i + 1)).focus(); return; }
      linhas.push({ c0, nome, perguntas });
    }
    if (!linhas.length) { falar('O lote está vazio. Adicione pelo menos uma pessoa.', true); return; }
    const probe = linhas.length && comboPlano(Object.assign({ perguntas: [] }, o));
    if (!probe.length) { falar('Este combo está sem nenhum oráculo. Edite o combo e escolha pelo menos um.', true); return; }
    guardarOpcoes(o);
    const fila = linhas.map((l) => {
      const c = l.c0 || csPorNome(l.nome, true);
      const q = novaConsulta(c);
      return { qid: q.id, entrada: entradaDe(c, l.perguntas, o), feitos: [], pulos: [] };
    });
    csSalvarC();
    const and = { fila, lote: true };
    gravarAnd(and); executar(and);
  };

  $('combo-cancelar').onclick = () => { cancelar = true; falar('Cancelando depois do passo de agora.', true); };
  $('combo-continuar').onclick = () => { const a = lerAnd(); if (a) { a.lote = a.fila.length > 1; executar(a); } };
  $('combo-descartar').onclick = async () => {
    if (!(await perguntar('Descartar o combo parado? O que já foi guardado nas consultas continua lá.', { sim: 'Descartar', nao: 'Manter' }))) return;
    guardar(CHAVE, null); PREPARAR.combo(); falar('Combo parado descartado.');
  };
  $('combo-divulgar').onclick = () => ir('combo-divulga');
  $('combo-divulgar-form').onclick = () => ir('combo-divulga');
  $('combo-outro').onclick = () => { fimDados = null; PREPARAR.combo(); falar('Pronto para outro combo.'); $('combo-consulente').focus(); };
  $('b-combo').onclick = () => { fimDados = null; ir('combo'); };

  // ------------------------------------------------------------ criar e editar combos
  let editando = null;
  const OPCOES_MODO = [['auto', 'Automático'], ['guiado', 'Jogar eu mesmo'], ['pula', 'Pular']];
  function desenharModelo(modos) {
    ['pessoa', 'pergunta'].forEach((g) => {
      const box = $('cm-' + g); box.innerHTML = '';
      CAT.filter((c) => c.g === g).forEach((c) => {
        const l = document.createElement('label'); l.htmlFor = 'cm-sel-' + c.k; l.textContent = c.nome + (c.so ? ' (sai de dados, só automático)' : ''); box.appendChild(l);
        const s = document.createElement('select'); s.id = 'cm-sel-' + c.k;
        OPCOES_MODO.filter(([v]) => !(c.so && v === 'guiado')).forEach(([v, t]) => { const o = document.createElement('option'); o.value = v; o.textContent = t; s.appendChild(o); });
        s.value = modos[c.k] || 'pula'; box.appendChild(s);
      });
    });
  }
  PREPARAR['combo-modelo'] = () => {
    const base = modeloDe(editando || $('combo-modelo').value || cfgC().modeloId);
    const sb = $('cm-base'); sb.innerHTML = '';
    todosModelos().forEach((m) => { const o = document.createElement('option'); o.value = m.id; o.textContent = m.nome; sb.appendChild(o); });
    sb.value = base.id;
    const ed = editando && !modeloDe(editando).fixo;
    $('cm-nome').value = ed ? base.nome : (editando === null && !criarVazio ? 'Cópia de ' + base.nome : '');
    $('cm-titulo').textContent = ed ? 'Editar combo' : 'Criar combo';
    $('cm-apagar').hidden = !ed;
    $('cm-base-caixa').hidden = !!ed;
    desenharModelo(modosCompletos(base.modos));
  };
  let criarVazio = false;
  $('cm-base').onchange = () => { desenharModelo(modosCompletos(modeloDe($('cm-base').value).modos)); falar('Carreguei os ajustes de ' + modeloDe($('cm-base').value).nome + '.'); };
  $('combo-criar').onclick = () => { editando = null; criarVazio = true; ir('combo-modelo'); criarVazio = false; };
  $('combo-editar').onclick = () => { const m = modeloDe($('combo-modelo').value); editando = m.fixo ? null : m.id; ir('combo-modelo'); };
  $('cm-salvar').onclick = () => {
    const nome = limpa($('cm-nome').value);
    if (!nome) { falar('Dê um nome ao combo.', true); $('cm-nome').focus(); return; }
    const modos = modosDe((c) => $('cm-sel-' + c.k).value);
    if (!Object.values(modos).some((v) => v !== 'pula')) { falar('Escolha pelo menos um oráculo que não seja Pular.', true); return; }
    const c = cfgC(); if (!c.modelos) c.modelos = [];
    let m = editando && c.modelos.find((x) => x.id === editando);
    if (m) { m.nome = nome; m.modos = modos; } else { m = { id: 'm' + Date.now().toString(36), nome, modos }; c.modelos.push(m); }
    c.modeloId = m.id; salvarCfg(); editando = null;
    falar('Combo ' + nome + ' guardado.'); voltar();
  };
  $('cm-apagar').onclick = async () => {
    const m = editando && cfgC().modelos.find((x) => x.id === editando);
    if (!m || !(await perguntar('Apagar o combo ' + m.nome + '? As consultas que já foram feitas com ele continuam guardadas.', { sim: 'Apagar', nao: 'Manter' }))) return;
    cfgC().modelos = cfgC().modelos.filter((x) => x.id !== m.id); if (cfgC().modeloId === m.id) cfgC().modeloId = 'padrao';
    salvarCfg(); editando = null; falar('Combo apagado.'); voltar();
  };

  // o botão na tela inicial só existe com a chave ligada
  const mostrarBotao = () => { $('b-combo').hidden = !lab('combo'); };
  setInterval(mostrarBotao, 1200); mostrarBotao();
  document.addEventListener('change', (e) => { if (e.target && e.target.id === 'lab-combo') mostrarBotao(); });

  window.Combo = { plano: comboPlano, executar, resumo: comboResumoIncluso, modelos: todosModelos };
})();

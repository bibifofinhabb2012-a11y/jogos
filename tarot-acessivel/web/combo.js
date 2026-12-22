// Combo completo (Experimentos, chave "combo"): joga em todos os oráculos do Ânima de uma vez para um consulente,
// com os dados da ficha e até 5 perguntas, e guarda tudo numa consulta (o arquivo do consulente sai dela).
// Usa direto os motores dos oráculos (sem abrir cada tela), com os mesmos sorteios do app. O que depende de dado que
// falta (data, hora, lugar) é pulado, e a lista de pulados diz o motivo de cada um.
// Carregado depois de consulentes.js, consulta-mesa.js, mais-oraculos.js e roda.js.
'use strict';

// O que o combo entrega: a mesma lista serve para a tela e para os textos de divulgação (combo-divulga.js).
const COMBO_INCLUI = [
  { k: 'cartas', txt: 'uma tiragem de cartas para cada pergunta' },
  { k: 'iching', txt: 'I Ching' },
  { k: 'mapa', txt: 'mapa astral' },
  { k: 'calculos', txt: 'numerologia, calendário maia, signo chinês e biorritmo' },
  { k: 'cabala', txt: 'cabala' },
  { k: 'mais', txt: 'chakras, animais de poder, carta de afirmação e mais um oráculo de lançamento por pergunta' }
];
function comboResumoIncluso() {
  const t = COMBO_INCLUI.map((x) => x.txt);
  return t.length > 1 ? t.slice(0, -1).join(', ') + ' e ' + t[t.length - 1] : t[0];
}

(() => {
  const lab = (k) => !!(window.labAtivo && window.labAtivo(k));
  const CHAVE = 'tarot.combo.andamento';
  const limpa = (s) => String(s || '').replace(/\s+/g, ' ').trim();
  const cfgC = () => { if (!CFG.combo) CFG.combo = {}; return CFG.combo; };
  const pulou = (motivo) => ({ pulou: motivo });
  const dorme = (ms) => new Promise((r) => setTimeout(r, ms));

  // ------------------------------------------------------------ os motores
  const comPerg = (pergunta, fn) => { const el = $('or-pergunta'); const ant = el.value; el.value = pergunta || ''; try { return fn(); } finally { el.value = ant; } };
  const itemDe = (tipo, r, pergunta) => ({ tipo, titulo: r.titulo, pergunta: pergunta || r.pergunta || '', texto: r.texto });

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
    historico.unshift(leit);
    if (historico.length > 300) historico.length = 300;
    guardar('tarot.historico', historico);
    return { leitura: true };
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

  // ------------------------------------------------------------ o plano
  const POOL = [['livro', 'abrir', 'Livro das respostas'], ['astragalo', 'jogar', 'Ossos'], ['varetas', 'tirar', 'Varetas chinesas'], ['omikuji', 'tirar', 'Omikuji'], ['litomancia', 'tres', 'Pedras']];

  /** A lista de passos do combo, sempre a mesma para a mesma entrada (é assim que ele retoma). */
  function comboPlano(e) {
    const p = [];
    const add = (id, tipo, rotulo, rodar) => p.push({ id, tipo, rotulo, rodar });
    add('mapa', 'mapa', 'Mapa astral', () => rMapa(e));
    [['numerologia', 'Numerologia'], ['tzolkin', 'Calendário maia'], ['chines', 'Signo chinês'], ['bio', 'Biorritmo'], ['runas', 'Runas do nome']]
      .forEach(([id, nome]) => add('c-' + id, 'calculos', nome, () => rCalc(id, e)));
    add('cabala', 'cabala', 'Cabala do nome', () => rCabala(e));
    const perguntas = e.perguntas || [];
    if (!perguntas.length) {
      add('g-cartas', 'cartas', 'Cartas, leitura geral', (q) => rCartas(q, e, ''));
      add('g-iching', 'iching', 'I Ching, leitura geral', () => rIching(''));
      add('g-ogham', 'oraculos', 'Ogham, leitura geral', () => rRapido('ogham', ''));
    }
    perguntas.forEach((pg, i) => {
      const n = i + 1, nome = 'Pergunta ' + n;
      add('p' + n + '-cartas', 'cartas', nome + ': cartas', (q) => rCartas(q, e, pg));
      add('p' + n + '-iching', 'iching', nome + ': I Ching', () => rIching(pg));
      const pool = e.modo === 'completo' ? POOL : [POOL[i % POOL.length]];
      pool.forEach(([id, ac, rot]) => add('p' + n + '-' + id, 'mais', nome + ': ' + rot, () => rMais(id, ac, pg)));
      if (e.modo === 'completo') {
        add('p' + n + '-pendulo', 'oraculos', nome + ': pêndulo', () => rRapido('pendulo', pg));
        add('p' + n + '-simnao', 'oraculos', nome + ': sim ou não', () => rRapido('simnao', pg));
        add('p' + n + '-ogham', 'oraculos', nome + ': Ogham', () => rRapido('ogham', pg));
      }
    });
    add('m-chakras', 'mais', 'Chakras', () => rMais('chakras', 'sete', ''));
    add('m-animais', 'mais', 'Animais de poder', () => rMais('animais', 'tres', ''));
    add('m-afirmacao', 'mais', 'Carta de afirmação', () => rMais('afirmacao', 'tirar', ''));
    add('c-lua', 'calculos', 'Lua do dia', () => rCalc('lua', e));
    return p;
  }

  // ------------------------------------------------------------ a tela
  const parte = (nome) => { ['form', 'andamento', 'fim'].forEach((p) => { $('combo-' + p).hidden = p !== nome; }); };
  const lerAnd = () => guardado(CHAVE, null);
  const gravarAnd = (a) => guardar(CHAVE, a);

  function entradaDaTela() {
    const perguntas = [1, 2, 3, 4, 5].map((n) => limpa($('combo-p' + n).value)).filter(Boolean);
    return {
      nome: limpa($('combo-nome').value), nasc: limpa($('combo-nasc').value), hora: limpa($('combo-hora').value), lugar: limpa($('combo-lugar').value),
      perguntas, baralhoId: $('combo-baralho').value, tiragemId: $('combo-tiragem').value, inv: $('combo-inv').checked, modo: $('combo-modo').value
    };
  }
  function atualizarConta() {
    const n = comboPlano(entradaDaTela()).length, np = entradaDaTela().perguntas.length;
    $('combo-conta').textContent = 'Vão ser ' + n + ' passos, ' + (np ? 'com ' + csPlural(np, 'pergunta', 'perguntas') : 'sem perguntas (leitura geral)') + '. Você acompanha pela tela e pode cancelar.';
  }

  PREPARAR.combo = () => {
    const c = cfgC();
    const sel = $('combo-consulente'); sel.innerHTML = '';
    const novo = document.createElement('option'); novo.value = ''; novo.textContent = 'Novo consulente (digite o nome abaixo)'; sel.appendChild(novo);
    consulentes.slice().sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')).forEach((x) => { const o = document.createElement('option'); o.value = x.id; o.textContent = x.nome; sel.appendChild(o); });
    ['nome', 'nasc', 'hora', 'lugar'].forEach((k) => { $('combo-' + k).value = ''; });
    [1, 2, 3, 4, 5].forEach((n) => { $('combo-p' + n).value = ''; });
    const sb = $('combo-baralho'); sb.innerHTML = '';
    BARALHOS.forEach((b) => { const o = document.createElement('option'); o.value = b.id; o.textContent = descreverBaralho(b); sb.appendChild(o); });
    sb.value = BARALHOS.some((b) => b.id === c.baralho) ? c.baralho : CFG.baralho;
    const st = $('combo-tiragem'); st.innerHTML = '';
    tiragensDoCombo().forEach((t) => { const o = document.createElement('option'); o.value = t.id; o.textContent = t.nome; st.appendChild(o); });
    st.value = tiragensDoCombo().some((t) => t.id === c.tiragem) ? c.tiragem : 'tres';
    $('combo-inv').checked = c.inv != null ? !!c.inv : !!CFG.invertidas;
    $('combo-modo').value = c.modo || 'equilibrado';
    const a = lerAnd(), q = a && consultas.find((x) => x.id === a.qid);
    $('combo-retomar').hidden = !(a && q);
    if (a && q) $('combo-retomar-txt').textContent = 'Há um combo parado de ' + (a.entrada.nome || 'consulente') + ': ' + a.feitos.length + ' de ' + comboPlano(a.entrada).length + ' passos feitos.';
    parte('form'); atualizarConta();
  };
  $('combo-consulente').onchange = () => {
    const x = csConsulente($('combo-consulente').value);
    $('combo-nome').value = x ? x.nome : '';
    $('combo-nasc').value = x && x.nasc ? x.nasc.split('-').reverse().join('/') : '';
    $('combo-hora').value = x ? x.hora || '' : ''; $('combo-lugar').value = x ? x.lugar || '' : '';
    atualizarConta();
  };
  ['combo-baralho', 'combo-tiragem', 'combo-modo', 'combo-inv', 'combo-p1', 'combo-p2', 'combo-p3', 'combo-p4', 'combo-p5'].forEach((id) => $(id).addEventListener('change', atualizarConta));

  let rodando = false, cancelar = false;
  async function executar(and) {
    if (rodando) return;
    const q = consultas.find((x) => x.id === and.qid);
    if (!q) { falar('Não achei a consulta deste combo.', true); parte('form'); return; }
    rodando = true; cancelar = false;
    const plano = comboPlano(and.entrada);
    parte('andamento'); csDefinirAtiva(q.id);
    $('combo-cancelar').focus();
    for (let i = 0; i < plano.length; i++) {
      const ps = plano[i];
      if (and.feitos.includes(ps.id)) continue;
      if (cancelar) break;
      const txt = (i + 1) + ' de ' + plano.length + ': ' + ps.rotulo;
      $('combo-status').textContent = txt; falar(txt, true);
      let r;
      try { r = await ps.rodar(q); } catch (err) { r = pulou('erro inesperado (' + limpa(err && err.message) + ')'); }
      if (r && r.pulou) and.pulos.push({ rotulo: ps.rotulo, motivo: r.pulou });
      else if (r && r.texto) q.itens.push(Object.assign({ id: csId('i'), data: Date.now(), nota: '', recado: '' }, itemDe(r.tipo, r, r.pergunta)));
      and.feitos.push(ps.id);
      csSalvarQ(); gravarAnd(and);
      await dorme(30);
    }
    rodando = false;
    if (cancelar) {
      parte('form'); PREPARAR.combo();
      falar('Combo pausado em ' + and.feitos.length + ' de ' + plano.length + '. Toque em Continuar o combo quando quiser.', true);
      return;
    }
    // fim
    const tipos = new Set(q.itens.map((x) => x.tipo)); historico.forEach((h) => { if (h.consultaId === q.id) tipos.add('cartas'); });
    q.oraculos = CS_ORACULOS.map((o) => o.id).filter((id) => tipos.has(id)); csSalvarQ();
    guardar(CHAVE, null);
    const feitos = plano.length - and.pulos.length;
    $('combo-fim-txt').textContent = 'Combo de ' + (and.entrada.nome || 'consulente') + ' pronto: ' + csPlural(feitos, 'resultado guardado', 'resultados guardados') + (and.pulos.length ? ', ' + csPlural(and.pulos.length, 'passo pulado', 'passos pulados') + '.' : '.');
    const ul = $('combo-pulos'); ul.innerHTML = '';
    and.pulos.forEach((x) => { const li = document.createElement('li'); li.textContent = x.rotulo + ': ' + x.motivo; ul.appendChild(li); });
    $('combo-pulos-titulo').hidden = !and.pulos.length;
    $('combo-abrir').dataset.q = q.id;
    parte('fim'); falar($('combo-fim-txt').textContent, true);
    setTimeout(() => $('combo-fim-titulo').focus(), 120);
  }

  $('combo-iniciar').onclick = () => {
    const e = entradaDaTela();
    if (!e.nome) { falar('Escreva o nome do consulente ou escolha um da lista.', true); $('combo-nome').focus(); return; }
    if (e.nasc && !clData(e.nasc)) { falar('Não entendi a data de nascimento. Escreva dia, mês e ano, por exemplo 25/03/1990.', true); $('combo-nasc').focus(); return; }
    if (e.hora && mptHora(e.hora) === undefined) { falar('Não entendi a hora. Escreva assim: 14:30.', true); $('combo-hora').focus(); return; }
    if (!BARALHOS.length) { falar('Não há baralho para as cartas.', true); return; }
    Object.assign(cfgC(), { baralho: e.baralhoId, tiragem: e.tiragemId, inv: e.inv, modo: e.modo }); salvarCfg();
    const c = csPorNome(e.nome, true);
    if (e.nasc) { const d = clData(e.nasc); c.nasc = d.y + '-' + String(d.m).padStart(2, '0') + '-' + String(d.d).padStart(2, '0'); }
    if (e.hora) c.hora = e.hora;
    if (e.lugar) c.lugar = e.lugar;
    csSalvarC();
    const q = { id: csId('q'), consulenteId: c.id, data: Date.now(), pergunta: '', tema: (cfgC().nomeCombo || '') || 'Combo completo', oraculos: [], itens: [], nota: '', recado: '', proxima: '', v2: 1, combo: true };
    consultas.unshift(q); csSalvarQ();
    const and = { qid: q.id, entrada: Object.assign(e, { cid: c.id }), feitos: [], pulos: [] };
    gravarAnd(and);
    executar(and);
  };
  $('combo-cancelar').onclick = () => { cancelar = true; falar('Cancelando depois do passo de agora.', true); };
  $('combo-continuar').onclick = () => { const a = lerAnd(); if (a) executar(a); };
  $('combo-descartar').onclick = async () => {
    if (!(await perguntar('Descartar o combo parado? O que já foi guardado na consulta continua lá.', { sim: 'Descartar', nao: 'Manter' }))) return;
    guardar(CHAVE, null); PREPARAR.combo(); falar('Combo parado descartado.');
  };
  $('combo-abrir').onclick = () => csAbrirConsulta($('combo-abrir').dataset.q);
  $('combo-divulgar').onclick = () => ir('combo-divulga');
  $('combo-divulgar-form').onclick = () => ir('combo-divulga');
  $('b-combo').onclick = () => ir('combo');

  // o botão na tela inicial só existe com a chave ligada
  const mostrarBotao = () => { $('b-combo').hidden = !lab('combo'); };
  setInterval(mostrarBotao, 1200); mostrarBotao();
  document.addEventListener('change', (e) => { if (e.target && e.target.id === 'lab-combo') mostrarBotao(); });

  window.Combo = { plano: comboPlano, executar, resumo: comboResumoIncluso };
})();

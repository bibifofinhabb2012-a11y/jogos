// Ânima 1.38: consulentes, consultas com vários oráculos e arquivo da pessoa (Fase 12 do PLANO.md).
// Carregado depois de consulta.js (usa $, A, CFG, falar, ir, voltar, pilha, perguntar, guardar, guardado, PREPARAR,
// historico, leitura, novaLeitura, abrirMesa, textoLegenda, clData, maisFazerPdf).
//
// Modelo (por perfil de oraculista):
//   tarot.consulentes  [{ id, nome, nasc (aaaa-mm-dd), hora, lugar, notas, criado }]
//   tarot.consultas    [{ id, consulenteId, data, pergunta, tema, oraculos[], itens[], nota, notaEntregar }]
//     itens: resultados de oráculos que não são cartas { id, tipo, titulo, texto, data, nota, entregar }
//   As tiragens de cartas continuam em tarot.historico e levam consultaId e consulenteId (opcionais).
//   Tudo o que é "entregar" é false até a pessoa marcar: o arquivo para entregar nunca leva anotação privada.
'use strict';

const CS_C = 'tarot.consulentes', CS_Q = 'tarot.consultas', CS_ATIVA = 'tarot.consultaAtiva', CS_PRE = 'tarot.predefinicoes';
let consulentes = guardado(CS_C, []);
let consultas = guardado(CS_Q, []);
let consultaAtivaId = guardado(CS_ATIVA, null);
let csRapida = false; // tiragem rápida: não entra na consulta em andamento
const CS_PRE_PADRAO = [
  { id: 'pre-completa', nome: 'Consulta completa: cartas, I Ching e mapa astral', oraculos: ['cartas', 'iching', 'mapa'] },
  { id: 'pre-cartas', nome: 'Só cartas', oraculos: ['cartas'] }
];
let predefinicoes = guardado(CS_PRE, CS_PRE_PADRAO);

/** Oráculos que podem entrar numa consulta, por grupo. `tela` é a tela onde se faz; `coleta` devolve o resultado de agora. */
const CS_ORACULOS = [
  { id: 'cartas', grupo: 'Cartas e baralhos', nome: 'Tiragem de cartas (tarot, runas, lenormand, baralhos próprios)', tela: 'escolha' },
  { id: 'iching', grupo: 'Moedas', nome: 'I Ching', tela: 'iching' },
  { id: 'mapa', grupo: 'Astrologia', nome: 'Mapa astral', tela: 'mapa' },
  { id: 'sinastria', grupo: 'Astrologia', nome: 'Sinastria', tela: 'sinastria' },
  { id: 'calculos', grupo: 'Números e datas', nome: 'Cálculos: numerologia, Tzolkin, signo chinês, biorritmo e mais', tela: 'calculos' },
  { id: 'cabala', grupo: 'Tradições e oráculos rápidos', nome: 'Cabala', tela: 'cabala' },
  { id: 'mais', grupo: 'Tradições e oráculos rápidos', nome: 'Mais oráculos: chakras, animais, pedras, livro das respostas e outros', tela: 'mais' },
  { id: 'oraculos', grupo: 'Tradições e oráculos rápidos', nome: 'Oráculos rápidos', tela: 'oraculos' }
];
const csNomeOraculo = (id) => { const o = CS_ORACULOS.find((x) => x.id === id); return o ? o.nome.split(':')[0].split(' (')[0] : id; };
const csTelaDe = (tela) => { const o = CS_ORACULOS.find((x) => x.tela === tela); return o || null; };

const csSalvarC = () => guardar(CS_C, consulentes);
const csSalvarQ = () => guardar(CS_Q, consultas);
const csSalvarPre = () => guardar(CS_PRE, predefinicoes);
const csDefinirAtiva = (id) => { consultaAtivaId = id; guardar(CS_ATIVA, id); };
const csId = (p) => p + Date.now().toString(36) + Math.random().toString(36).slice(2, 5);
const csSemAcento = (s) => String(s || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().replace(/\s+/g, ' ').trim();
const csData = (t) => new Date(t).toLocaleDateString('pt-BR');
const csAtiva = () => consultas.find((q) => q.id === consultaAtivaId) || null;
const csConsulente = (id) => consulentes.find((c) => c.id === id) || null;
const csNomeDe = (q) => { const c = q && csConsulente(q.consulenteId); return c ? c.nome : ''; };
const csPlural = (n, um, varios) => n + ' ' + (n === 1 ? um : varios);

/** Acha o consulente pelo nome (sem acento nem maiúscula); com `criar`, cria quando não existe. */
function csPorNome(nome, criar) {
  const n = csSemAcento(nome);
  if (!n) return null;
  let c = consulentes.find((x) => csSemAcento(x.nome) === n);
  if (!c && criar) {
    c = { id: csId('c'), nome: String(nome).trim(), nasc: '', hora: '', lugar: '', notas: '', criado: Date.now() };
    consulentes.push(c); csSalvarC();
  }
  return c;
}

// ---------------------------------------------------------------- Tiragens de cartas ligadas ao consulente e à consulta
function csGravarLeitura(id, campos) {
  const i = historico.findIndex((h) => h.id === id);
  if (i >= 0) { Object.assign(historico[i], campos); guardar('tarot.historico', historico); }
  if (leitura && leitura.id === id) { Object.assign(leitura, campos); guardar('tarot.leitura', leitura); }
  if (typeof leituraNaMesa !== 'undefined' && leituraNaMesa && leituraNaMesa.id === id && leituraNaMesa !== leitura) Object.assign(leituraNaMesa, campos);
}

/** Tiragens antigas e novas que só têm o nome escrito passam a ter consulente (sem apagar nada). Pode rodar de novo sem estragar. */
function csMigrar() {
  let mudou = false;
  historico.forEach((h) => {
    if (!h.consulenteId && h.cliente && h.cliente.trim()) { const c = csPorNome(h.cliente, true); if (c) { h.consulenteId = c.id; mudou = true; } }
  });
  if (mudou) guardar('tarot.historico', historico);
}
csMigrar();

const novaLeituraAntesConsulentes = novaLeitura;
novaLeitura = function (b, tiragem, cliente, invertidas) {
  novaLeituraAntesConsulentes(b, tiragem, cliente, invertidas);
  const q = csRapida ? null : csAtiva();
  if ($('e-cliente-caixa').hidden && !q) return;
  if (q && !$('e-cliente-caixa').hidden) {
    leitura.consultaId = q.id;
    if (q.consulenteId) leitura.consulenteId = q.consulenteId;
    const c = csConsulente(q.consulenteId);
    if (c) {
      if (!leitura.cliente) leitura.cliente = c.nome;
      if (!leitura.nomeCompleto) leitura.nomeCompleto = c.nome;
      if (c.nasc && !leitura.nascimento) leitura.nascimento = c.nasc;
    }
    if (q.pergunta && !leitura.pergunta) leitura.pergunta = q.pergunta;
  } else if (!$('e-cliente-caixa').hidden && cliente) {
    const c = csPorNome(cliente, true);
    if (c) leitura.consulenteId = c.id;
  }
  guardar('tarot.leitura', leitura);
};

const prepararEscolhaAntesConsulentes = PREPARAR.escolha;
PREPARAR.escolha = () => {
  if (prepararEscolhaAntesConsulentes) prepararEscolhaAntesConsulentes();
  const q = csRapida ? null : csAtiva();
  if (!q || $('e-cliente-caixa').hidden) return;
  const c = csConsulente(q.consulenteId);
  if (c && !$('e-cliente').value.trim()) $('e-cliente').value = c.nome;
  if (q.pergunta && !$('e-pergunta').value.trim()) $('e-pergunta').value = q.pergunta;
};

// o nome trocado na mesa liga a tiragem ao consulente (se ainda não está numa consulta)
$('m-cliente').addEventListener('change', () => {
  const l = leituraNaMesa;
  if (!l || l.consultaId) return;
  const c = csPorNome(l.cliente, true);
  csGravarLeitura(l.id, { consulenteId: c ? c.id : undefined });
});

// da mesa de uma tiragem que é de uma consulta, Voltar leva à consulta
const abrirMesaAntesConsulentes = abrirMesa;
abrirMesa = function (l, soLeitura) {
  abrirMesaAntesConsulentes(l, soLeitura);
  if (!soLeitura && l && l.consultaId && csAtiva() && csAtiva().id === l.consultaId) { pilha.length = 0; pilha.push('inicio', 'consulta'); }
};

// ---------------------------------------------------------------- Resultados de uma consulta (itens + tiragens)
function csTextoLeitura(h) {
  let t;
  try { t = textoLegenda(h); } catch (e) { t = h.tiragem.nome; }
  return (h.pergunta ? 'Pergunta: ' + h.pergunta + '\n' : '') + t;
}
/** Tudo o que a consulta tem, em ordem de data: resultados guardados e tiragens de cartas ligadas a ela. */
function csItensDe(q) {
  const r = (q.itens || []).map((it) => ({ k: 'item', id: it.id, qid: q.id, tipo: it.tipo, titulo: it.titulo, texto: it.texto, nota: it.nota || '', entregar: !!it.entregar, data: it.data }));
  historico.filter((h) => h.consultaId === q.id).forEach((h) => r.push(csItemDeLeitura(h, q.id)));
  return r.sort((a, b) => a.data - b.data);
}
const csItemDeLeitura = (h, qid) => ({ k: 'leitura', id: h.id, qid, tipo: 'cartas', titulo: h.tiragem.nome + ' (' + (h.baralhoNome || 'baralho') + ')', texto: csTextoLeitura(h), nota: h.notas || '', entregar: !!h.entregar, data: h.data });
function csGravarItem(x, campos) {
  if (x.k === 'leitura') {
    const c = {};
    if (campos.nota !== undefined) c.notas = campos.nota;
    if (campos.entregar !== undefined) c.entregar = campos.entregar;
    csGravarLeitura(x.id, c);
    return;
  }
  const q = consultas.find((c) => c.id === x.qid);
  const it = q && q.itens.find((i) => i.id === x.id);
  if (!it) return;
  Object.assign(it, campos); csSalvarQ();
}
const csTiragensAvulsas = (cid) => historico.filter((h) => h.consulenteId === cid && !h.consultaId);
const csConsultasDe = (cid) => consultas.filter((q) => q.consulenteId === cid).sort((a, b) => b.data - a.data);

// ---------------------------------------------------------------- Início, Consultar, Um oráculo agora, Perfil e ajustes
const prepararInicioAntesConsulentes = PREPARAR.inicio;
PREPARAR.inicio = () => {
  if (prepararInicioAntesConsulentes) prepararInicioAntesConsulentes();
  const q = csAtiva();
  $('b-consulta-aberta').hidden = !q;
  if (q) $('b-consulta-aberta').textContent = 'Voltar para a consulta em andamento' + (csNomeDe(q) ? ': ' + csNomeDe(q) : '');
};
$('b-um-oraculo').onclick = () => ir('catalogo');
$('b-consulta-com').onclick = () => csAbrirNova(null);
$('b-config').onclick = () => ir('config');
$('cat-cartas').onclick = () => { csRapida = true; ir('escolha'); };
$('b-nova').addEventListener('click', () => { csRapida = true; });
$('b-consulentes').onclick = () => ir('consulentes');
$('b-consulta-aberta').onclick = () => { pilha.length = 0; pilha.push('inicio'); ir('consulta', true); };
$('b-consultar').onclick = () => ir('consultar');

// ---------------------------------------------------------------- Lista de consulentes
function csUltimaAtividade(c) {
  let m = c.criado || 0;
  consultas.forEach((q) => { if (q.consulenteId === c.id && q.data > m) m = q.data; });
  csTiragensAvulsas(c.id).forEach((h) => { if (h.data > m) m = h.data; });
  return m;
}
PREPARAR.consulentes = () => {
  const ul = $('cs-lista'); ul.innerHTML = '';
  $('cs-vazio').hidden = consulentes.length > 0;
  consulentes.slice().sort((a, b) => csUltimaAtividade(b) - csUltimaAtividade(a)).forEach((c) => {
    const nq = csConsultasDe(c.id).length, na = csTiragensAvulsas(c.id).length;
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = c.nome + ', ' + csPlural(nq, 'consulta', 'consultas') + (na ? ', ' + csPlural(na, 'tiragem avulsa', 'tiragens avulsas') : '') + ', última atividade em ' + csData(csUltimaAtividade(c));
    b.onclick = () => csAbrirConsulente(c.id);
    li.appendChild(b); ul.appendChild(li);
  });
};
$('cs-novo').onclick = async () => {
  const nome = await perguntar('Nome do novo consulente', { campo: true, rotulo: 'Nome', sim: 'Criar' });
  if (!nome) return;
  if (csPorNome(nome, false)) { falar('Já existe um consulente com esse nome.', true); return; }
  const c = csPorNome(nome, true);
  falar('Criei ' + c.nome + '.');
  csAbrirConsulente(c.id);
};

// ---------------------------------------------------------------- Ficha do consulente
let csVendoC = null;
function csAbrirConsulente(id) { csVendoC = id; ir('consulente'); }
PREPARAR.consulente = () => {
  const c = csConsulente(csVendoC);
  if (!c) { voltar(); return; }
  $('cn-titulo').textContent = c.nome;
  $('cn-nome').value = c.nome; $('cn-nasc').value = c.nasc ? c.nasc.split('-').reverse().join('/') : '';
  $('cn-hora').value = c.hora || ''; $('cn-lugar').value = c.lugar || ''; $('cn-notas').value = c.notas || '';
  $('cn-salvo').textContent = '';
  const ul = $('cn-consultas'); ul.innerHTML = '';
  const qs = csConsultasDe(c.id);
  $('cn-vazio').hidden = qs.length > 0;
  qs.forEach((q) => {
    const n = csItensDe(q).length;
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = csData(q.data) + (q.tema ? ', ' + q.tema : '') + ', ' + csPlural(n, 'resultado', 'resultados') + (q.id === consultaAtivaId ? ', em andamento' : '');
    b.onclick = () => csAbrirConsulta(q.id);
    li.appendChild(b); ul.appendChild(li);
  });
  const av = csTiragensAvulsas(c.id);
  $('cn-soltas-titulo').hidden = !av.length; $('cn-soltas').hidden = !av.length;
  const ul2 = $('cn-soltas'); ul2.innerHTML = '';
  av.slice(0, 40).forEach((h) => {
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = h.tiragem.nome + ', ' + csData(h.data) + (h.entregar ? ', para entregar' : '');
    b.onclick = () => abrirMesa(JSON.parse(JSON.stringify(h)), true);
    li.appendChild(b); ul2.appendChild(li);
  });
};
let csSalvoRelogio = 0;
function csGravarFicha() {
  const c = csConsulente(csVendoC);
  if (!c || telaAtual !== 'consulente') return;
  const nome = $('cn-nome').value.trim();
  if (nome) c.nome = nome;
  const d = $('cn-nasc').value.trim();
  if (d) { const dt = clData(d); if (dt) c.nasc = dt.y + '-' + String(dt.m).padStart(2, '0') + '-' + String(dt.d).padStart(2, '0'); else { $('cn-salvo').textContent = 'Não entendi a data de nascimento. Escreva dia, mês e ano, por exemplo 25/03/1990.'; return; } } else c.nasc = '';
  c.hora = $('cn-hora').value.trim(); c.lugar = $('cn-lugar').value.trim(); c.notas = $('cn-notas').value;
  csSalvarC();
  $('cn-titulo').textContent = c.nome;
  $('cn-salvo').textContent = 'Salvo.';
}
['cn-nome', 'cn-nasc', 'cn-hora', 'cn-lugar', 'cn-notas'].forEach((id) => {
  $(id).addEventListener('input', () => { clearTimeout(csSalvoRelogio); csSalvoRelogio = setTimeout(csGravarFicha, 700); });
  $(id).addEventListener('change', () => { clearTimeout(csSalvoRelogio); csGravarFicha(); });
});
$('cn-nova-consulta').onclick = () => { csGravarFicha(); csAbrirNova(csVendoC); };
$('cn-apagar').onclick = async () => {
  const c = csConsulente(csVendoC);
  if (!c) return;
  const nq = csConsultasDe(c.id).length;
  if (!(await perguntar('Apagar ' + c.nome + ' e ' + csPlural(nq, 'consulta', 'consultas') + '? As tiragens de cartas continuam em Tiragens guardadas, só sem ligação com a pessoa.', { sim: 'Apagar' }))) return;
  const ids = new Set(csConsultasDe(c.id).map((q) => q.id));
  consultas = consultas.filter((q) => q.consulenteId !== c.id); csSalvarQ();
  consulentes = consulentes.filter((x) => x.id !== c.id); csSalvarC();
  historico.forEach((h) => { if (h.consulenteId === c.id) delete h.consulenteId; if (ids.has(h.consultaId)) delete h.consultaId; });
  guardar('tarot.historico', historico);
  if (ids.has(consultaAtivaId)) csDefinirAtiva(null);
  falar('Apaguei ' + c.nome + '.');
  voltar();
};

// ---------------------------------------------------------------- Nova consulta (escolher consulente e oráculos)
let csModoNova = 'nova', csMarcados = new Set(['cartas']);
function csAbrirNova(consulenteId) {
  csModoNova = 'nova';
  csMarcados = new Set(['cartas']);
  csConsulentePre = consulenteId;
  ir('consulta-nova');
}
let csConsulentePre = null;
function csDesenharGrupos() {
  const caixa = $('cnv-grupos'); caixa.innerHTML = '';
  const grupos = [];
  CS_ORACULOS.forEach((o) => { if (!grupos.includes(o.grupo)) grupos.push(o.grupo); });
  grupos.forEach((g) => {
    const fs = document.createElement('details'), lg = document.createElement('summary');
    const doGrupo = CS_ORACULOS.filter((o) => o.grupo === g);
    const rotulo = () => { const n = doGrupo.filter((o) => csMarcados.has(o.id)).length; lg.textContent = g + (n ? ', ' + n + (n === 1 ? ' marcado' : ' marcados') : ''); };
    rotulo(); fs.open = doGrupo.some((o) => csMarcados.has(o.id));
    fs.appendChild(lg);
    doGrupo.forEach((o) => {
      const l = document.createElement('label'), k = document.createElement('input');
      l.className = 'marca'; k.type = 'checkbox'; k.checked = csMarcados.has(o.id);
      k.onchange = () => { if (k.checked) csMarcados.add(o.id); else csMarcados.delete(o.id); rotulo(); csContagem(); };
      l.appendChild(k); l.appendChild(document.createTextNode(' ' + o.nome));
      fs.appendChild(l);
    });
    caixa.appendChild(fs);
  });
  csContagem(false);
}
function csContagem(falarIsso) {
  const n = csMarcados.size;
  const t = n === 0 ? 'Nenhum oráculo marcado.' : csPlural(n, 'oráculo marcado', 'oráculos marcados') + '.';
  $('cnv-contagem').textContent = t;
}
function csListarPredefinicoes() {
  const s = $('cnv-pre'); s.innerHTML = '';
  if (!predefinicoes.length) { const o = document.createElement('option'); o.textContent = 'Nenhuma predefinição guardada'; o.value = ''; s.appendChild(o); }
  predefinicoes.forEach((p) => { const o = document.createElement('option'); o.value = p.id; o.textContent = p.nome; s.appendChild(o); });
}
PREPARAR['consulta-nova'] = () => {
  const mudar = csModoNova === 'mudar';
  $('cnv-quem').hidden = mudar;
  $('cnv-titulo').textContent = mudar ? 'Mudar os oráculos da consulta' : 'Nova consulta';
  $('cnv-abrir').textContent = mudar ? 'Salvar e voltar à consulta' : 'Abrir a mesa da consulta';
  if (!mudar) {
    const s = $('cnv-consulente'); s.innerHTML = '';
    const add = (v, t) => { const o = document.createElement('option'); o.value = v; o.textContent = t; s.appendChild(o); };
    if (consulentes.length) add('', 'Escolha o consulente...');
    consulentes.slice().sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')).forEach((c) => add(c.id, c.nome));
    add('+', 'Novo consulente...');
    s.value = csConsulentePre || (consulentes.length ? '' : '+');
    if (s.value !== (csConsulentePre || (consulentes.length ? '' : '+'))) s.selectedIndex = 0;
    $('cnv-novo-caixa').hidden = s.value !== '+';
    $('cnv-nome').value = ''; $('cnv-pergunta').value = ''; $('cnv-tema').value = ''; $('cnv-detalhes').open = false;
  }
  csDesenharGrupos(); csListarPredefinicoes();
};
$('cnv-consulente').onchange = () => { $('cnv-novo-caixa').hidden = $('cnv-consulente').value !== '+'; if (!$('cnv-novo-caixa').hidden) $('cnv-nome').focus(); };
$('cnv-pre-usar').onclick = () => {
  const p = predefinicoes.find((x) => x.id === $('cnv-pre').value);
  if (!p) { falar('Escolha uma predefinição.', true); return; }
  csMarcados = new Set(p.oraculos.filter((id) => CS_ORACULOS.some((o) => o.id === id)));
  csDesenharGrupos();
  falar('Marquei: ' + Array.from(csMarcados).map(csNomeOraculo).join(', ') + '.');
};
$('cnv-pre-salvar').onclick = async () => {
  if (!csMarcados.size) { falar('Marque pelo menos um oráculo antes.', true); return; }
  const nome = await perguntar('Nome da predefinição', { campo: true, rotulo: 'Nome', sim: 'Guardar' });
  if (!nome) return;
  predefinicoes.push({ id: csId('pre'), nome, oraculos: Array.from(csMarcados) }); csSalvarPre();
  csListarPredefinicoes(); falar('Guardei a predefinição ' + nome + '.');
};
$('cnv-pre-apagar').onclick = async () => {
  const p = predefinicoes.find((x) => x.id === $('cnv-pre').value);
  if (!p) return;
  if (!(await perguntar('Apagar a predefinição ' + p.nome + '?', { sim: 'Apagar' }))) return;
  predefinicoes = predefinicoes.filter((x) => x.id !== p.id); csSalvarPre();
  csListarPredefinicoes(); falar('Apaguei.');
};
$('cnv-abrir').onclick = () => {
  if (!csMarcados.size) { falar('Marque pelo menos um oráculo.', true); return; }
  const ordem = CS_ORACULOS.map((o) => o.id).filter((id) => csMarcados.has(id));
  if (csModoNova === 'mudar') {
    const q = consultas.find((x) => x.id === csVendoQ);
    if (q) { q.oraculos = ordem; csSalvarQ(); }
    falar('Oráculos da consulta atualizados.');
    voltar();
    return;
  }
  let cid = $('cnv-consulente').value;
  if (!cid) { falar('Escolha o consulente ou crie um novo.', true); $('cnv-consulente').focus(); return; }
  if (cid === '+') {
    const nome = $('cnv-nome').value.trim();
    if (!nome) { falar('Escreva o nome do novo consulente.', true); $('cnv-nome').focus(); return; }
    const c = csPorNome(nome, true); cid = c.id;
  }
  const q = { id: csId('q'), consulenteId: cid || '', data: Date.now(), pergunta: $('cnv-pergunta').value.trim(), tema: $('cnv-tema').value, oraculos: ordem, itens: [], nota: '', notaEntregar: false };
  consultas.unshift(q); csSalvarQ(); csDefinirAtiva(q.id);
  csVendoQ = q.id;
  pilha.length = 0; pilha.push('inicio');
  falar('Consulta aberta' + (csNomeDe(q) ? ' para ' + csNomeDe(q) : '') + ', com ' + csPlural(ordem.length, 'oráculo', 'oráculos') + '.');
  ir('consulta', true);
};

// ---------------------------------------------------------------- A mesa da consulta
let csVendoQ = null;
function csAbrirConsulta(id) { csVendoQ = id; ir('consulta'); }
PREPARAR.consulta = () => {
  if (!csVendoQ && consultaAtivaId) csVendoQ = consultaAtivaId;
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) { voltar(); return; }
  const nome = csNomeDe(q);
  $('cc-titulo').textContent = 'Consulta' + (nome ? ' de ' + nome : '') + ', ' + csData(q.data);
  $('cc-dados').textContent = [q.tema ? 'Tema: ' + q.tema + '.' : '', q.pergunta ? 'Pergunta: ' + q.pergunta : '', q.id === consultaAtivaId ? 'Consulta em andamento.' : 'Consulta encerrada. Abrir um oráculo a retoma.'].filter(Boolean).join(' ');
  const itens = csItensDe(q);
  const rot = $('cc-roteiro'); rot.innerHTML = '';
  q.oraculos.forEach((id) => {
    const o = CS_ORACULOS.find((x) => x.id === id);
    if (!o) return;
    const feitos = itens.filter((x) => x.tipo === id).length;
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = 'Abrir ' + csNomeOraculo(id) + (feitos ? ', ' + csPlural(feitos, 'resultado guardado', 'resultados guardados') : ', ainda não feito');
    b.onclick = () => csAbrirOraculo(q, o);
    li.appendChild(b); rot.appendChild(li);
  });
  const ul = $('cc-itens'); ul.innerHTML = '';
  $('cc-vazio').hidden = itens.length > 0;
  itens.forEach((x) => {
    const li = document.createElement('li'), b = document.createElement('button'), l = document.createElement('label'), k = document.createElement('input');
    b.textContent = csNomeOraculo(x.tipo) + ': ' + x.titulo + (x.nota ? ', com anotação' : '');
    b.onclick = () => csAbrirItem(x);
    l.className = 'marca'; k.type = 'checkbox'; k.checked = x.entregar;
    k.setAttribute('aria-label', 'Entregar ao consulente: ' + x.titulo);
    k.onchange = () => { csGravarItem(x, { entregar: k.checked }); x.entregar = k.checked; falar(k.checked ? 'Vai no arquivo para entregar.' : 'Fica só com você.'); };
    l.appendChild(k); l.appendChild(document.createTextNode(' Entregar'));
    li.appendChild(b); li.appendChild(l); ul.appendChild(li);
  });
  $('cc-nota').value = q.nota || ''; $('cc-nota-entregar').checked = !!q.notaEntregar;
  $('cc-encerrar').hidden = q.id !== consultaAtivaId;
};
function csAbrirOraculo(q, o) {
  csDefinirAtiva(q.id);
  pilha.length = 0; pilha.push('inicio', 'consulta');
  csRapida = false;
  ir(o.tela, true);
  const c = csConsulente(q.consulenteId);
  if (c) falar('Consulta de ' + c.nome + '. No fim da tela há o botão Guardar na consulta.');
}
let csNotaRelogio = 0;
function csGravarNotaConsulta() {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q || telaAtual !== 'consulta') return;
  q.nota = $('cc-nota').value; q.notaEntregar = $('cc-nota-entregar').checked; csSalvarQ();
}
$('cc-nota').addEventListener('input', () => { clearTimeout(csNotaRelogio); csNotaRelogio = setTimeout(csGravarNotaConsulta, 700); });
$('cc-nota').addEventListener('change', csGravarNotaConsulta);
$('cc-nota-entregar').onchange = () => { csGravarNotaConsulta(); falar($('cc-nota-entregar').checked ? 'A anotação vai no arquivo para entregar.' : 'A anotação fica só com você.'); };
$('cc-mudar').onclick = () => {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) return;
  csModoNova = 'mudar'; csMarcados = new Set(q.oraculos);
  ir('consulta-nova');
};
$('cc-encerrar').onclick = () => {
  csGravarNotaConsulta();
  csDefinirAtiva(null);
  falar('Consulta encerrada. Ela continua guardada em Consulentes e baralhos.');
  pilha.length = 0; ir('inicio', true);
};
$('cc-apagar').onclick = async () => {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) return;
  if (!(await perguntar('Apagar esta consulta e os resultados guardados nela? As tiragens de cartas continuam em Tiragens guardadas.', { sim: 'Apagar' }))) return;
  consultas = consultas.filter((x) => x.id !== q.id); csSalvarQ();
  historico.forEach((h) => { if (h.consultaId === q.id) delete h.consultaId; });
  guardar('tarot.historico', historico);
  if (leitura && leitura.consultaId === q.id) { delete leitura.consultaId; guardar('tarot.leitura', leitura); }
  if (consultaAtivaId === q.id) csDefinirAtiva(null);
  csVendoQ = null;
  falar('Apaguei a consulta.');
  voltar();
};

// ---------------------------------------------------------------- Um resultado da consulta
let csItemAtual = null;
function csAbrirItem(x) { csItemAtual = x; ir('consulta-item'); }
PREPARAR['consulta-item'] = () => {
  const x = csItemAtual;
  if (!x) { voltar(); return; }
  $('ci-titulo').textContent = x.titulo;
  $('ci-tipo').textContent = csNomeOraculo(x.tipo) + ', ' + csData(x.data);
  const box = $('ci-texto'); box.innerHTML = '';
  String(x.texto || '').split('\n').filter((s) => s.trim()).forEach((s) => { const p = document.createElement('p'); p.textContent = s; box.appendChild(p); });
  $('ci-nota').value = x.nota || ''; $('ci-entregar').checked = x.entregar;
  $('ci-mesa').hidden = x.k !== 'leitura';
};
$('ci-ouvir').onclick = () => { if (csItemAtual) falar(csItemAtual.titulo + '. ' + csItemAtual.texto.replace(/\n/g, '. ')); };
$('ci-mandar').onclick = () => { if (csItemAtual) A.mandarTexto(csItemAtual.titulo + '\n' + csItemAtual.texto); };
$('ci-mesa').onclick = () => {
  const x = csItemAtual;
  const h = x && historico.find((y) => y.id === x.id);
  if (h) abrirMesa(JSON.parse(JSON.stringify(h)), true);
};
const csGravarItemTela = () => { if (csItemAtual && telaAtual === 'consulta-item') { csItemAtual.nota = $('ci-nota').value; csGravarItem(csItemAtual, { nota: csItemAtual.nota }); } };
let csItemRelogio = 0;
$('ci-nota').addEventListener('input', () => { clearTimeout(csItemRelogio); csItemRelogio = setTimeout(csGravarItemTela, 700); });
$('ci-nota').addEventListener('change', csGravarItemTela);
$('ci-entregar').onchange = () => {
  if (!csItemAtual) return;
  csItemAtual.entregar = $('ci-entregar').checked; csGravarItem(csItemAtual, { entregar: csItemAtual.entregar });
  falar(csItemAtual.entregar ? 'Vai no arquivo para entregar.' : 'Fica só com você.');
};
$('ci-apagar').onclick = async () => {
  const x = csItemAtual;
  if (!x || !(await perguntar('Tirar este resultado da consulta?' + (x.k === 'leitura' ? ' A tiragem continua em Tiragens guardadas.' : ''), { sim: 'Tirar' }))) return;
  if (x.k === 'leitura') csGravarLeitura(x.id, { consultaId: undefined });
  else { const q = consultas.find((c) => c.id === x.qid); if (q) { q.itens = q.itens.filter((i) => i.id !== x.id); csSalvarQ(); } }
  falar('Tirei da consulta.');
  voltar();
};

// ---------------------------------------------------------------- Guardar o resultado de um oráculo na consulta
/** O resultado que está na tela de cada oráculo (null se ainda não há). */
const CS_COLETA = {
  iching: () => {
    if (typeof icLinhas === 'undefined' || icLinhas.length < 6 || $('ic-resultado').hidden) return null;
    const r = icResultado(icLinhas), perg = $('ic-pergunta').value.trim();
    return { titulo: 'Hexagrama ' + r.h[0] + ', ' + r.h[3], texto: (perg ? 'Pergunta: ' + perg + '\n' : '') + r.partes.join('\n') };
  },
  mapa: () => (mptUltimo ? { titulo: mptUltimo.titulo, texto: mptUltimo.partes.join('\n') + (mptUltimo.leitura ? '\n\nLeitura\n' + mptUltimo.leitura.join('\n') : '') } : null),
  sinastria: () => (sntUltimo ? { titulo: sntUltimo.titulo, texto: sntUltimo.partes.join('\n') + (sntUltimo.leitura ? '\n\nLeitura\n' + sntUltimo.leitura.join('\n') : '') } : null),
  calculos: () => (clUltimo ? { titulo: clUltimo.titulo, texto: clUltimo.partes.join('\n') } : null),
  cabala: () => (cbUltimo ? { titulo: cbUltimo.titulo, texto: cbUltimo.partes.join('\n') } : null),
  oraculos: () => (orUltimo ? { titulo: orUltimo.titulo, texto: orUltimo.partes.join('\n') } : null),
  mais: () => (maisDef && maisR ? { titulo: maisDef.nome + ': ' + maisR.titulo, texto: maisTexto(maisDef, maisR).join('\n') } : null)
};
const CS_QUAL_TELA = {};
CS_ORACULOS.forEach((o) => { if (o.id !== 'cartas') CS_QUAL_TELA[o.tela] = o.id; });

function csGuardarResultado(id) {
  const q = csAtiva();
  if (!q) { falar('Não há consulta em andamento.', true); return; }
  const c = CS_COLETA[id] && CS_COLETA[id]();
  if (!c) { falar('Ainda não há resultado nesta tela para guardar. Faça o oráculo primeiro.', true); return; }
  const repetido = q.itens.some((i) => i.tipo === id && i.titulo === c.titulo && i.texto === c.texto);
  if (repetido) { falar('Este resultado já está na consulta.', true); return; }
  q.itens.push({ id: csId('i'), tipo: id, titulo: c.titulo, texto: c.texto, data: Date.now(), nota: '', entregar: false });
  csSalvarQ();
  falar('Guardei na consulta' + (csNomeDe(q) ? ' de ' + csNomeDe(q) : '') + ': ' + c.titulo + '. Ele fica só com você até marcar Entregar.');
}
function csCriarBarra(tela, id) {
  const sec = $('tela-' + tela);
  const barra = document.createElement('div');
  barra.className = 'barra-consulta'; barra.hidden = true; barra.dataset.tela = tela;
  const h = document.createElement('h3'); h.textContent = 'Consulta em andamento'; barra.appendChild(h);
  if (id) {
    const g = document.createElement('button'); g.textContent = 'Guardar na consulta';
    g.onclick = () => csGuardarResultado(id); barra.appendChild(g);
  } else {
    const p = document.createElement('p'); p.className = 'ajuda'; p.textContent = 'As cartas desta tiragem ficam na consulta sozinhas.'; barra.appendChild(p);
  }
  const v = document.createElement('button'); v.textContent = 'Voltar à consulta';
  v.onclick = () => { pilha.length = 0; pilha.push('inicio'); ir('consulta', true); };
  barra.appendChild(v);
  const fim = Array.from(sec.children).filter((el) => el.matches('button.voltar')).pop();
  if (fim) sec.insertBefore(barra, fim); else sec.appendChild(barra);
}
Object.keys(CS_QUAL_TELA).forEach((t) => csCriarBarra(t, CS_QUAL_TELA[t]));
csCriarBarra('mesa', null);

function csAtualizarBarras(nome) {
  const q = csAtiva();
  document.querySelectorAll('.barra-consulta').forEach((b) => {
    b.hidden = !(q && b.dataset.tela === nome);
    if (!b.hidden) b.querySelector('h3').textContent = 'Consulta em andamento' + (csNomeDe(q) ? ': ' + csNomeDe(q) : '');
  });
  // nos oráculos de data de nascimento, já vem preenchido com o consulente
  const c = q && csConsulente(q.consulenteId);
  if (c && c.nasc && nome === 'mapa' && !$('mp-data').value.trim()) {
    $('mp-nome').value = c.nome; $('mp-data').value = c.nasc.split('-').reverse().join('/');
    if (c.hora && /^\d{1,2}:\d{2}$/.test(c.hora)) { $('mp-hora').value = c.hora; $('mp-semhora').checked = false; } else { $('mp-semhora').checked = true; }
    $('mp-semhora').dispatchEvent(new Event('change'));
  }
}
const irAntesConsulentes = ir;
ir = function (...args) {
  const r = irAntesConsulentes.apply(this, args);
  csAtualizarBarras(args[0]);
  return r;
};

// ---------------------------------------------------------------- Arquivo da pessoa e da consulta
/** Junta o que vai no arquivo. modo: 'completo' (tudo, para a oraculista) ou 'entrega' (só o marcado Entregar). */
function csMontar(c, qs, modo) {
  const entrega = modo === 'entrega';
  const sec = []; // { data, titulo, linhas[], itens[] }
  qs.forEach((q) => {
    const itens = csItensDe(q).filter((x) => !entrega || x.entregar);
    const nota = (q.nota || '').trim();
    const notaOk = nota && (!entrega || q.notaEntregar);
    if (entrega && !itens.length && !notaOk) return;
    sec.push({ data: q.data, titulo: 'Consulta de ' + csData(q.data) + (q.tema ? ', ' + q.tema : ''), pergunta: q.pergunta, itens, nota: notaOk ? nota : '' });
  });
  if (c) {
    csTiragensAvulsas(c.id).filter((h) => !entrega || h.entregar).forEach((h) => {
      sec.push({ data: h.data, titulo: 'Tiragem de ' + csData(h.data), pergunta: '', itens: [csItemDeLeitura(h, '')], nota: '' });
    });
  }
  sec.sort((a, b) => a.data - b.data);
  return sec;
}
function csBlocos(c, sec, modo) {
  const entrega = modo === 'entrega';
  const b = [{ t: 'h1', s: c ? (entrega ? 'Suas consultas, ' + c.nome : 'Arquivo de ' + c.nome) : 'Consulta' }];
  const por = (CFG.oraculista || '').trim();
  b.push({ t: 'peq', s: [por ? 'Atendimento: ' + por : '', csPlural(sec.length, 'registro', 'registros') + ', de ' + csData(sec[0].data) + ' a ' + csData(sec[sec.length - 1].data), entrega ? '' : 'Arquivo completo, só para a oraculista'].filter(Boolean).join('. ') + '.' });
  if (c && !entrega) {
    const ficha = [c.nasc ? 'Nascimento: ' + csData(c.nasc + 'T12:00:00') : '', c.hora ? 'Hora: ' + c.hora : '', c.lugar ? 'Cidade: ' + c.lugar : ''].filter(Boolean).join('. ');
    if (ficha) b.push({ t: 'p', s: ficha + '.' });
    if ((c.notas || '').trim()) b.push({ t: 'p', s: 'Anotações sobre a pessoa: ' + c.notas.trim() });
  }
  b.push({ t: 'h2', s: 'Índice' });
  sec.forEach((s, i) => b.push({ t: 'p', s: (i + 1) + '. ' + s.titulo }));
  sec.forEach((s) => {
    b.push({ t: 'quebra' }, { t: 'h2', s: s.titulo });
    if (s.pergunta) b.push({ t: 'p', s: 'Pergunta: ' + s.pergunta });
    s.itens.forEach((x) => {
      b.push({ t: 'h2', s: csNomeOraculo(x.tipo) + ': ' + x.titulo });
      String(x.texto || '').split('\n').filter((l) => l.trim()).forEach((l) => b.push({ t: 'p', s: l }));
      if ((x.nota || '').trim() && (!entrega || x.entregar)) b.push({ t: 'p', s: 'Anotação: ' + x.nota.trim() });
    });
    if (s.nota) b.push({ t: 'p', s: 'Anotação da consulta: ' + s.nota });
  });
  b.push({ t: 'quebra' }, { t: 'peq', s: 'Gerado pelo Ânima. As leituras são um jogo de reflexão, não uma previsão.' });
  return b;
}
function csTextoEntrega(c, sec) {
  const l = ['Suas consultas' + (c ? ', ' + c.nome : '')];
  sec.forEach((s) => {
    l.push('', s.titulo);
    if (s.pergunta) l.push('Pergunta: ' + s.pergunta);
    s.itens.forEach((x) => { l.push('', csNomeOraculo(x.tipo) + ': ' + x.titulo, x.texto); if ((x.nota || '').trim() && x.entregar) l.push('Anotação: ' + x.nota.trim()); });
    if (s.nota) l.push('', 'Anotação da consulta: ' + s.nota);
  });
  return l.join('\n');
}
/** consulta: uma consulta só; sem ela, tudo da pessoa. acao: 'guardar', 'mandar' ou 'texto'. */
function csArquivo(c, q, modo, acao) {
  if (q) csGravarNotaConsulta();
  const sec = csMontar(c, q ? [q] : (c ? csConsultasDe(c.id) : []), modo);
  if (!sec.length) {
    falar(modo === 'entrega' ? 'Não há nada marcado para entregar. Marque Entregar nos resultados que quer mandar.' : 'Ainda não há nada para pôr no arquivo.', true);
    return;
  }
  if (acao === 'texto') { A.mandarTexto(csTextoEntrega(c, sec)); return; }
  const nome = 'Ânima - ' + (modo === 'entrega' ? 'para entregar' : 'arquivo completo') + (c ? ' - ' + c.nome : '') + ' - ' + new Date().toISOString().slice(0, 10);
  maisFazerPdf(nome, csBlocos(c, sec, modo), acao);
}
const csDaFicha = () => csConsulente(csVendoC);
const csDaConsulta = () => consultas.find((x) => x.id === csVendoQ);
// Arquivo (1.41): uma tela só para a ficha e para a consulta
let csArqCtx = null;
function csAbrirArquivo(ficha) {
  if (ficha) { csArqCtx = { c: csDaFicha(), q: null }; }
  else { const q = csDaConsulta(); csArqCtx = { c: q && csConsulente(q.consulenteId), q }; }
  ir('arquivo');
}
PREPARAR.arquivo = () => { csArqFormatos(); $('ar-titulo').textContent = csArqCtx && csArqCtx.q ? 'Arquivo desta consulta' : 'Arquivo da pessoa'; };
$('cn-arquivo').onclick = () => csAbrirArquivo(true);
$('cc-arquivo').onclick = () => csAbrirArquivo(false);
const csArq = (modo, acao) => () => { if (csArqCtx) csArquivo(csArqCtx.c, csArqCtx.q, modo, acao); };
// Duas perguntas: para quem (completo ou entrega) e formato (PDF; texto só para entregar). Texto só se manda.
function csArqFormatos() {
  const entrega = $('ar-versao').value === 'entrega', f = $('ar-formato'), ant = f.value;
  f.innerHTML = '';
  [['pdf', 'PDF']].concat(entrega ? [['texto', 'Texto para colar numa mensagem']] : []).forEach(([v, n]) => { const o = document.createElement('option'); o.value = v; o.textContent = n; f.appendChild(o); });
  f.value = Array.from(f.options).some((o) => o.value === ant) ? ant : 'pdf';
  csArqAviso();
}
function csArqAviso() {
  const texto = $('ar-formato').value === 'texto';
  $('ar-guardar').hidden = texto;
  $('ar-aviso').textContent = texto ? 'Texto só se manda: não há como guardar.' : '';
}
$('ar-versao').onchange = csArqFormatos;
$('ar-formato').onchange = csArqAviso;
const csArqFazer = (acao) => () => {
  if (!csArqCtx) return;
  const modo = $('ar-versao').value, texto = $('ar-formato').value === 'texto';
  csArquivo(csArqCtx.c, csArqCtx.q, modo, texto ? 'texto' : acao);
};
$('ar-guardar').onclick = csArqFazer('guardar');
$('ar-mandar').onclick = csArqFazer('mandar');

// depois da sincronia com o computador, recarrega do armazenamento
window.csRecarregar = () => {
  consulentes = guardado(CS_C, []); consultas = guardado(CS_Q, []); consultaAtivaId = guardado(CS_ATIVA, null); predefinicoes = guardado(CS_PRE, CS_PRE_PADRAO);
};

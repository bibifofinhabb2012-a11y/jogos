// Ânima 1.38: consulentes, consultas com vários oráculos e arquivo da pessoa (Fase 12 do PLANO.md).
// Carregado depois de consulta.js (usa $, A, CFG, falar, ir, voltar, pilha, perguntar, guardar, guardado, PREPARAR,
// historico, leitura, novaLeitura, abrirMesa, textoLegenda, clData, maisFazerPdf).
//
// Modelo (por perfil de oraculista):
//   tarot.consulentes  [{ id, nome, nasc (aaaa-mm-dd), hora, lugar, notas, criado }]
//   tarot.consultas    [{ id, consulenteId, data, pergunta, tema, oraculos[], itens[], nota, notaEntregar }]
//     itens: resultados de oráculos que não são cartas { id, tipo, titulo, pergunta, texto, data, nota (só sua), recado (vai no arquivo) }
//   As tiragens de cartas continuam em tarot.historico e levam consultaId e consulenteId (opcionais); notas = anotação, recado = recado.
//   A consulta 'q-eu' (Para mim) guarda o que se joga sem consulente. A nova mesa da consulta está em consulta-mesa.js.
//   O arquivo para o consulente leva resultados e recados, nunca anotações.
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
  { id: 'cartas', nome: 'Cartas (tarot, runas, lenormand, baralhos próprios)', desc: 'Tira cartas de um baralho, com várias tiragens.', tela: 'escolha' },
  { id: 'iching', nome: 'I Ching', desc: 'Três moedas, seis vezes, e o hexagrama.', tela: 'iching' },
  { id: 'mapa', nome: 'Mapa astral', desc: 'Planetas, Ascendente e casas pela data, hora e lugar.', tela: 'mapa' },
  { id: 'sinastria', nome: 'Sinastria', desc: 'Compara dois mapas astrais.', tela: 'sinastria' },
  { id: 'calculos', nome: 'Cálculos: numerologia, Tzolkin, signo chinês, biorritmo e mais', desc: 'Numerologia, Tzolkin, signo chinês, biorritmo, lua e sonhos.', tela: 'calculos' },
  { id: 'cabala', nome: 'Cabala', desc: 'Árvore da vida, Sephirot e caminhos.', tela: 'cabala' },
  { id: 'mais', nome: 'Mais oráculos: chakras, animais, pedras, livro das respostas e outros', desc: 'Chakras, animais, afirmações, pedras, livro das respostas, palavra, ossos, varetas e omikuji.', tela: 'mais' },
  { id: 'oraculos', nome: 'Oráculos rápidos', desc: 'Carta do dia, sim ou não, pêndulo e Ogham.', tela: 'oraculos' }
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
  const r = (q.itens || []).map((it) => ({ k: 'item', id: it.id, qid: q.id, tipo: it.tipo, titulo: it.titulo, pergunta: it.pergunta || '', texto: it.texto, nota: it.nota || '', recado: it.recado || '', data: it.data }));
  historico.filter((h) => h.consultaId === q.id).forEach((h) => r.push(csItemDeLeitura(h, q.id)));
  return r.sort((a, b) => a.data - b.data);
}
const csTextoCartas = (h) => { try { return textoLegenda(h); } catch (e) { return h.tiragem.nome; } };
const csItemDeLeitura = (h, qid) => ({ k: 'leitura', id: h.id, qid, tipo: 'cartas', titulo: h.tiragem.nome + ' (' + (h.baralhoNome || 'baralho') + ')', pergunta: h.pergunta || '', texto: csTextoCartas(h), nota: h.notas || '', recado: h.recado || '', data: h.data });
function csGravarItem(x, campos) {
  if (x.k === 'leitura') {
    const c = {};
    if (campos.nota !== undefined) c.notas = campos.nota;
    if (campos.recado !== undefined) c.recado = campos.recado;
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
    b.textContent = h.tiragem.nome + ', ' + csData(h.data) + '';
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
  csConsultasDe(c.id).forEach((q) => csApagarImgsDe(q));
  consultas = consultas.filter((q) => q.consulenteId !== c.id); csSalvarQ();
  consulentes = consulentes.filter((x) => x.id !== c.id); csSalvarC();
  historico.forEach((h) => { if (h.consulenteId === c.id) delete h.consulenteId; if (ids.has(h.consultaId)) delete h.consultaId; });
  guardar('tarot.historico', historico);
  if (ids.has(consultaAtivaId)) csDefinirAtiva(null);
  falar('Apaguei ' + c.nome + '.');
  voltar();
};


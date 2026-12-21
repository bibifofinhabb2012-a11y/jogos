// Ânima 1.52: arquivo do consulente (PDF e texto). Carregado depois de consulta-mesa.js.
//
// Regras:
//   O que vai no arquivo vem só dos Ajustes, em "Arquivo do consulente". Nada de perguntar em cada oráculo.
//   Pergunta e título aparecem uma vez só: o texto guardado de cada resultado já traz esses dados, então csCorpo tira a repetição na hora de mostrar (os dados guardados não mudam).
//   Oráculos únicos (mapa astral, sinastria, numerologia) entram uma vez no arquivo, sem data, antes do caderno de consultas.
//   O aviso "jogo de reflexão" nunca fica dentro de um oráculo: só no fecho de um arquivo, se estiver ligado.
//   Nome, frase e contatos ficam no perfil (CFG é por perfil). Sem nome, o arquivo sai sem assinatura nenhuma.
'use strict';

const ARQ_AVISO = 'É um jogo de reflexão, não uma previsão.';
const ARQ_GRUPOS = [
  { id: 'conteudo', nome: 'Conteúdo', itens: [
    ['capa', 'Capa com o nome da pessoa'], ['indice', 'Índice'],
    ['mapa', 'Mapa astral, uma vez só'], ['sinastria', 'Sinastria, uma vez só por par'], ['numerologia', 'Numerologia, uma vez só'],
    ['perguntas', 'Perguntas feitas'], ['imagens', 'Imagens das tiragens e dos resultados'], ['texto', 'Texto das cartas tiradas'],
    ['recadoItem', 'Recado de cada resultado'], ['recadoConsulta', 'Recado da consulta'], ['dataConsulta', 'Data de cada consulta']
  ] },
  { id: 'fechamento', nome: 'Fechamento', itens: [
    ['aviso', 'Aviso: é um jogo de reflexão, não uma previsão'], ['frase', 'Levar a frase de despedida'], ['contatos', 'Levar os contatos'], ['pagina', 'Nome e número da página no rodapé']
  ] }
];
const ARQ_CHAVES = [].concat(...ARQ_GRUPOS.map((g) => g.itens.map((i) => i[0])));
const arqTodos = (v) => { const o = {}; ARQ_CHAVES.forEach((k) => { o[k] = v; }); return o; };
const ARQ_MODELOS = {
  completo: { nome: 'Completo', itens: arqTodos(true) },
  resumido: { nome: 'Resumido', itens: Object.assign(arqTodos(true), { capa: false, indice: false, imagens: false }) },
  enxuto: { nome: 'Enxuto', itens: Object.assign(arqTodos(true), { capa: false, indice: false, texto: false, aviso: false, frase: false, contatos: false }) }
};
const ARQ_CONTATOS = [['instagram', 'Instagram'], ['whatsapp', 'WhatsApp'], ['email', 'E-mail'], ['site', 'Site']];

/** As escolhas do arquivo, completadas com o padrão. Fica no perfil (CFG). */
function arq() {
  const a = CFG.arq = Object.assign({ itens: {}, ordem: 'recente', nome: '', frase: '', contatos: {}, vai: {}, pessoal: null }, CFG.arq || {});
  a.itens = Object.assign({}, ARQ_MODELOS.completo.itens, a.itens);
  a.contatos = a.contatos || {}; a.vai = a.vai || {};
  return a;
}
const arqIgual = (x, y) => ARQ_CHAVES.every((k) => !!x[k] === !!y[k]);
/** 'completo', 'resumido', 'enxuto', 'pessoal' ou 'personalizado' (mexeu numa caixa depois de escolher). */
function arqModeloAtual() {
  const a = arq();
  for (const id of Object.keys(ARQ_MODELOS)) if (arqIgual(a.itens, ARQ_MODELOS[id].itens)) return id;
  if (a.pessoal && arqIgual(a.itens, a.pessoal)) return 'pessoal';
  return 'personalizado';
}
function arqIdentidade() {
  const a = arq();
  const nome = (a.nome || CFG.oraculista || '').trim();
  const contatos = ARQ_CONTATOS.filter(([k]) => (a.contatos[k] || '').trim() && a.vai[k] !== false).map(([k, r]) => r + ': ' + a.contatos[k].trim());
  return { nome, frase: (a.frase || '').trim(), contatos };
}
/** Linhas do fecho do arquivo, só o que está ligado. */
function arqFecho() {
  const a = arq(), id = arqIdentidade(), l = [];
  if (a.itens.frase && id.frase) l.push({ t: 'p', s: id.frase });
  if (a.itens.contatos && id.contatos.length) l.push({ t: 'peq', s: id.contatos.join('. ') + '.' });
  if (a.itens.aviso) l.push({ t: 'peq', s: ARQ_AVISO });
  return l;
}
const arqFechoTexto = () => arqFecho().map((b) => b.s);
function arqRodape() {
  const a = arq(), nome = arqIdentidade().nome;
  if (!a.itens.pagina) return () => '';
  return (n, total) => (nome ? nome + ', ' : '') + 'página ' + n + ' de ' + total;
}
/** Usado por maisFazerPdf: rodapé, fecho e autor de todo PDF feito pelo app. */
function arqOpcoesPdf() { return { rodape: arqRodape(), fecho: arqFecho(), autor: arqIdentidade().nome }; }

// ---------------------------------------------------------------- tirar a repetição na hora de mostrar
const arqNorm = (s) => csSemAcento(s).replace(/[\s.:;,!?]+$/g, '').trim();
/** Linhas do texto de um resultado sem o que o título e a pergunta já dizem. Não mexe no que está guardado. */
function csCorpo(x) {
  let l = String(x.texto || '').split('\n');
  const perg = arqNorm(x.pergunta || '');
  if (perg) {
    const i = l.findIndex((t, k) => k < 4 && /^\s*pergunta\s*:/i.test(t));
    if (i >= 0) l.splice(i, 1);
  }
  const tit = arqNorm(x.titulo || '');
  const primeira = () => l.findIndex((t) => t.trim());
  const i0 = primeira();
  if (i0 >= 0 && i0 < 3) {
    const t0 = arqNorm(l[i0]);
    const base = arqNorm(String(x.titulo || '').split(' (')[0]);
    const repete = t0 && (t0 === tit || (t0.length > 3 && tit.endsWith(t0)) || (x.tipo === 'cartas' && base && t0.startsWith(base)));
    if (repete) l.splice(i0, 1);
  }
  return l.filter((t, k, a) => t.trim() || (k > 0 && a[k - 1].trim() && k < a.length - 1)).join('\n').replace(/^\n+/, '');
}

// ---------------------------------------------------------------- montar
function arqUnicoChave(x) {
  if (x.tipo === 'mapa') return 'mapa';
  if (x.tipo === 'sinastria') return 'sinastria|' + arqNorm(x.titulo);
  if (x.tipo === 'calculos' && arqNorm(x.titulo) === 'numerologia') return 'numerologia';
  return '';
}
const arqOrdemDe = (c) => (c && c.ordemArquivo) || arq().ordem || 'recente';
/** { unicos, sec }: oráculos únicos (o mais recente de cada) e as consultas na ordem escolhida. */
function csMontarArquivo(c, q, escopo) {
  const a = arq(), it = a.itens, ordem = arqOrdemDe(c);
  const qs = escopo === 'consulta' && q ? [q] : csConsultasDe(c.id);
  const unicos = new Map(), sec = [];
  qs.forEach((x) => {
    const rec = it.recadoConsulta ? (x.recado || '').trim() : '';
    const itens = [];
    csItensDe(x).forEach((i) => {
      const k = arqUnicoChave(i);
      if (!k) { itens.push(i); return; }
      const g = k.split('|')[0];
      if (!it[g]) return;
      const antes = unicos.get(k);
      if (!antes || i.data > antes.data) unicos.set(k, i);
    });
    if (!itens.length && !rec) return;
    sec.push({ data: x.data, titulo: 'Consulta de ' + csData(x.data), oraculos: Array.from(new Set(itens.map((i) => csNomeOraculo(i.tipo)))).join(', '), itens, recado: rec });
  });
  if (c && !(escopo === 'consulta' && q)) {
    csTiragensAvulsas(c.id).forEach((h) => sec.push({ data: h.data, titulo: 'Tiragem de cartas de ' + csData(h.data), oraculos: 'Cartas', itens: [csItemDeLeitura(h, '')], recado: '' }));
  }
  sec.sort((x, y) => (ordem === 'antiga' ? x.data - y.data : y.data - x.data));
  const lista = Array.from(unicos.values()).sort((x, y) => x.data - y.data);
  return { unicos: lista, sec };
}
const arqTituloSec = (s, i) => (arq().itens.dataConsulta ? s.titulo : (s.titulo.startsWith('Tiragem') ? 'Tiragem de cartas ' : 'Consulta ') + (i + 1));
/** O texto que cada resultado leva, já sem repetição e conforme as escolhas. */
function arqLinhasItem(x) {
  const it = arq().itens;
  if (x.tipo === 'cartas' && !it.texto && it.imagens) return [];
  return csCorpo(x).split('\n').filter((l) => l.trim());
}
function arqPeriodo(sec) {
  if (!sec.length) return '';
  const d = sec.map((s) => s.data), ini = Math.min(...d), fim = Math.max(...d);
  return ini === fim ? csData(ini) : 'de ' + csData(ini) + ' a ' + csData(fim);
}

function csTextoArquivo(c, m) {
  const it = arq().itens, l = [];
  if (it.capa) l.push('Consultas' + (c ? ' de ' + c.nome : ''));
  const bloco = (x) => {
    l.push('', csNomeOraculo(x.tipo) + ': ' + x.titulo);
    if (it.perguntas && x.pergunta) l.push('Pergunta: ' + x.pergunta);
    arqLinhasItem(x).forEach((t) => l.push(t));
    if (it.recadoItem && (x.recado || '').trim()) l.push('Recado: ' + x.recado.trim());
  };
  m.unicos.forEach(bloco);
  m.sec.forEach((s, i) => {
    l.push('', arqTituloSec(s, i));
    s.itens.forEach(bloco);
    if (s.recado) l.push('', 'Recado da consulta: ' + s.recado);
  });
  const f = arqFechoTexto();
  if (f.length) l.push('', ...f);
  return l.join('\n').replace(/^\n+/, '');
}

async function csBlocosArquivo(c, m) {
  const it = arq().itens, id = arqIdentidade(), ordem = arqOrdemDe(c), b = [];
  const todos = m.sec;
  if (it.capa) {
    b.push({ t: 'h1', s: c ? 'Consultas de ' + c.nome : 'Consultas' });
    b.push({ t: 'peq', s: [id.nome, it.dataConsulta ? arqPeriodo(todos) : ''].filter(Boolean).join('. ') });
    b.push({ t: 'p', s: m.unicos.length
      ? 'Primeiro o que vale para sempre, depois o caderno das consultas, ' + (ordem === 'antiga' ? 'da mais antiga para a mais recente' : 'da mais recente para a mais antiga') + '.'
      : 'Aqui estão as suas consultas, ' + (ordem === 'antiga' ? 'da mais antiga para a mais recente' : 'da mais recente para a mais antiga') + '.' });
  }
  if (it.indice) {
    b.push({ t: 'h2', s: 'Índice' });
    m.unicos.forEach((x, i) => b.push({ t: 'p', s: (i + 1) + '. ' + x.titulo }));
    todos.forEach((s, i) => b.push({ t: 'p', s: (m.unicos.length + i + 1) + '. ' + arqTituloSec(s, i) + (s.oraculos ? ', ' + s.oraculos : '') }));
  }
  const bloco = async (x) => {
    b.push({ t: 'h2', s: csNomeOraculo(x.tipo) + ': ' + x.titulo });
    if (it.perguntas && x.pergunta) b.push({ t: 'p', s: 'Pergunta: ' + x.pergunta });
    if (it.imagens) for (const cv of await csCanvasesDe(x)) b.push({ t: 'img', cv, w: Math.min(900, Math.round(1250 * cv.width / cv.height)) });
    arqLinhasItem(x).forEach((l) => b.push({ t: 'p', s: l }));
    if (it.recadoItem && (x.recado || '').trim()) b.push({ t: 'p', s: 'Recado: ' + x.recado.trim() });
  };
  if (m.unicos.length) {
    if (b.length) b.push({ t: 'quebra' });
    if (todos.length) b.push({ t: 'h1', s: 'Para guardar' });
    for (const x of m.unicos) await bloco(x);
  }
  if (todos.length && m.unicos.length) { b.push({ t: 'quebra' }, { t: 'h1', s: 'Caderno de consultas' }); }
  let primeira = !m.unicos.length;
  for (let i = 0; i < todos.length; i++) {
    const s = todos[i];
    if (!(primeira && !b.length) ) b.push({ t: 'quebra' });
    primeira = false;
    b.push({ t: 'h2', s: arqTituloSec(s, i) });
    if (s.oraculos) b.push({ t: 'peq', s: 'Oráculos: ' + s.oraculos });
    for (const x of s.itens) await bloco(x);
    if (s.recado) b.push({ t: 'p', s: 'Recado da consulta: ' + s.recado });
  }
  return b;
}
const arqNomeSeguro = (s) => String(s).replace(/[\\/:*?"<>|]+/g, '').replace(/\s+/g, ' ').trim();
/** escopo: 'tudo' ou 'consulta'. formato: 'pdf' ou 'texto'. acao: 'guardar' ou 'mandar'. */
async function csArquivoFazer(c, q, escopo, formato, acao) {
  if (!c) { falar('Não achei a pessoa desta consulta.', true); return; }
  csGravarCamposConsulta();
  const m = csMontarArquivo(c, q, escopo);
  if (!m.sec.length && !m.unicos.length) { falar('Ainda não há nada para colocar no arquivo.', true); return; }
  if (formato === 'texto') { A.mandarTexto(csTextoArquivo(c, m)); return; }
  const nome = arqNomeSeguro('Consultas de ' + c.nome + ', ' + new Date().toISOString().slice(0, 10));
  await maisFazerPdf(nome, await csBlocosArquivo(c, m), acao);
  const i = window.__pdfInfo;
  if (i && i.nome === nome) falar('PDF de ' + csPlural(i.folhas, 'folha', 'folhas') + ', ' + (i.bytes / 1048576).toFixed(1).replace('.', ',') + ' megabytes.');
}

/** O que o arquivo terá, em frases curtas para ouvir (sem montar o PDF). */
function arqResumoFalado(c, q, escopo) {
  const a = arq(), it = a.itens, id = arqIdentidade(), f = [];
  const m = c ? csMontarArquivo(c, q || null, escopo || 'tudo') : { unicos: [], sec: [] };
  const p = [];
  if (it.capa) p.push('capa');
  if (it.indice) p.push('índice');
  if (m.unicos.length) p.push(csPlural(m.unicos.length, 'oráculo único', 'oráculos únicos'));
  p.push(csPlural(m.sec.length, 'consulta', 'consultas') + ', ' + (arqOrdemDe(c) === 'antiga' ? 'mais antigas primeiro' : 'mais recentes primeiro'));
  f.push((c ? 'Para ' + c.nome + ': ' : 'O arquivo terá: ') + p.join(', ') + '.');
  const nao = ARQ_GRUPOS[0].itens.filter(([k]) => !it[k] && !['mapa', 'sinastria', 'numerologia', 'capa', 'indice'].includes(k)).map(([, r]) => r.toLowerCase());
  if (nao.length) f.push('Sem: ' + nao.join(', ') + '.');
  const fim = [];
  if (it.frase && id.frase) fim.push('frase final');
  if (it.contatos && id.contatos.length) fim.push(id.contatos.map((x) => x.split(':')[0]).join(' e '));
  f.push(fim.length ? 'Fecha com ' + fim.join(' e ') + '.' : 'Sem frase nem contatos no fim.');
  f.push(it.aviso ? 'Com o aviso de reflexão.' : 'Sem aviso.');
  f.push(id.nome ? 'Assinado como ' + id.nome + (it.pagina ? ', com número de página.' : '.') : 'Sem nome de atendimento.');
  return f.join(' ');
}

// ---------------------------------------------------------------- ajustes: Arquivo do consulente
function arqDesenhar() {
  const a = arq();
  ARQ_GRUPOS.forEach((g) => {
    const caixa = $('arq-lista-' + g.id); caixa.innerHTML = '';
    g.itens.forEach(([k, r]) => {
      const l = document.createElement('label'), i = document.createElement('input');
      l.className = 'marca'; i.type = 'checkbox'; i.checked = !!a.itens[k]; i.dataset.chave = k;
      i.onchange = () => { arq().itens[k] = i.checked; salvarCfg(); arqAtualizar(false); };
      l.appendChild(i); l.appendChild(document.createTextNode(' ' + r)); caixa.appendChild(l);
    });
  });
}
function arqAtualizar(redesenhar) {
  const a = arq();
  if (redesenhar) arqDesenhar();
  const sel = $('arq-modelo'), atual = arqModeloAtual();
  sel.innerHTML = '';
  const ops = Object.keys(ARQ_MODELOS).map((id) => [id, ARQ_MODELOS[id].nome]);
  if (a.pessoal) ops.push(['pessoal', 'Meu modelo']);
  if (atual === 'personalizado') ops.push(['personalizado', 'Personalizado']);
  ops.forEach(([v, r]) => { const o = document.createElement('option'); o.value = v; o.textContent = r; sel.appendChild(o); });
  sel.value = atual;
  $('arq-ordem').value = a.ordem;
  $('arq-resumo').textContent = arqResumoGeral();
}
/** Resumo da tela: o que está marcado, sem depender de uma pessoa. */
function arqResumoGeral() {
  const a = arq(), it = a.itens, id = arqIdentidade();
  const on = ARQ_CHAVES.filter((k) => it[k]).length;
  return 'Modelo: ' + ({ completo: 'Completo', resumido: 'Resumido', enxuto: 'Enxuto', pessoal: 'Meu modelo', personalizado: 'Personalizado' }[arqModeloAtual()]) + '. ' +
    on + ' de ' + ARQ_CHAVES.length + ' itens marcados. Consultas ' + (a.ordem === 'antiga' ? 'da mais antiga para a mais recente' : 'da mais recente para a mais antiga') + '. ' +
    (id.nome ? 'Assinado como ' + id.nome + '.' : 'Sem nome de atendimento: o arquivo sai sem assinatura.');
}
PREPARAR['aj-arquivo'] = () => {
  const a = arq();
  $('arq-nome').value = a.nome || ''; $('arq-nome').placeholder = CFG.oraculista || 'Seu nome ou o do seu atendimento';
  $('arq-frase').value = a.frase || '';
  ARQ_CONTATOS.forEach(([k]) => { $('arq-c-' + k).value = a.contatos[k] || ''; $('arq-v-' + k).checked = a.vai[k] !== false; });
  arqAtualizar(true);
};
const arqMarcar = (grupo, v) => { const it = arq().itens; ARQ_GRUPOS.find((g) => g.id === grupo).itens.forEach(([k]) => { it[k] = v; }); salvarCfg(); arqAtualizar(true); };
$('arq-marcar-conteudo').onclick = () => { arqMarcar('conteudo', true); falar('Marquei tudo em Conteúdo.'); };
$('arq-desmarcar-conteudo').onclick = () => { arqMarcar('conteudo', false); falar('Desmarquei tudo em Conteúdo.'); };
$('arq-marcar-fechamento').onclick = () => { arqMarcar('fechamento', true); falar('Marquei tudo em Fechamento.'); };
$('arq-desmarcar-fechamento').onclick = () => { arqMarcar('fechamento', false); falar('Desmarquei tudo em Fechamento.'); };
$('arq-modelo').onchange = () => {
  const v = $('arq-modelo').value, a = arq();
  if (v === 'pessoal' && a.pessoal) a.itens = Object.assign({}, a.pessoal);
  else if (ARQ_MODELOS[v]) a.itens = Object.assign({}, ARQ_MODELOS[v].itens);
  else return;
  salvarCfg(); arqAtualizar(true); falar('Modelo ' + (v === 'pessoal' ? 'Meu modelo' : ARQ_MODELOS[v].nome) + ' aplicado.');
};
$('arq-guardar-modelo').onclick = () => { const a = arq(); a.pessoal = Object.assign({}, a.itens); salvarCfg(); arqAtualizar(false); falar('Guardei as caixas de agora como Meu modelo.'); };
$('arq-ordem').onchange = () => { arq().ordem = $('arq-ordem').value; salvarCfg(); arqAtualizar(false); };
$('arq-nome').addEventListener('input', () => { arq().nome = $('arq-nome').value; salvarCfg(); $('arq-resumo').textContent = arqResumoGeral(); });
$('arq-frase').addEventListener('input', () => { arq().frase = $('arq-frase').value; salvarCfg(); });
ARQ_CONTATOS.forEach(([k]) => {
  $('arq-c-' + k).addEventListener('input', () => { arq().contatos[k] = $('arq-c-' + k).value; salvarCfg(); });
  $('arq-v-' + k).onchange = () => { arq().vai[k] = $('arq-v-' + k).checked; salvarCfg(); };
});
$('arq-ouvir').onclick = () => {
  const x = typeof csArqCtx !== 'undefined' && csArqCtx ? csArqCtx : null;
  falar(arqResumoFalado(x && x.c ? x.c : (csConsulente(csVendoC) || null), null, 'tudo') + ' Isto vale para a pessoa que você abriu por último.');
};

// ---------------------------------------------------------------- ordem própria de cada consulente (ficha)
const arqPrepararFicha = PREPARAR.consulente;
PREPARAR.consulente = () => {
  arqPrepararFicha();
  const c = csConsulente(csVendoC);
  if (c) $('cn-ordem').value = c.ordemArquivo || '';
};
$('cn-ordem').onchange = () => {
  const c = csConsulente(csVendoC);
  if (!c) return;
  c.ordemArquivo = $('cn-ordem').value || undefined; csSalvarC();
  falar($('cn-ordem').value ? 'Para esta pessoa: ' + ($('cn-ordem').value === 'antiga' ? 'mais antigas primeiro.' : 'mais recentes primeiro.') : 'Esta pessoa segue o padrão dos ajustes.');
};

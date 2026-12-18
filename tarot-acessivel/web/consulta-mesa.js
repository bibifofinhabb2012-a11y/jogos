// Ânima 1.42: entrada nova (Consultar e Jogar agora), mesa da consulta, resultados guardados sozinhos,
// recados e arquivo do consulente. Carregado depois de consulentes.js (usa o modelo e as funções cs* de lá).
//
// Regras:
//   Toda jogada de oráculo fica dentro de uma consulta. Com consulente: Consultar. Sem consulente: Jogar agora,
//   que usa a consulta fixa "Para mim" (id q-eu), que nunca é encerrada.
//   O resultado entra na consulta sozinho (observa o texto de cada oráculo). Não há botão de guardar em cada oráculo.
//   Três textos: anotação (só sua), recado (vai no arquivo) e "para a próxima consulta" (só seu, vira lembrete).
//   O arquivo do consulente leva resultados, perguntas, imagens e recados. Nunca leva anotação.
//   Imagens dos resultados (exceto cartas, que são refeitas do baralho) ficam no IndexedDB 'anima-consultas'.
'use strict';

const CS_EU = 'q-eu', CS_ANT = 'tarot.consultaAnterior', CS_ULT = 'tarot.ultimoOraculo';
let csAbrirId = null, csVendoQ = null, csModoNova = 'nova', csMarcados = new Set(), csConsulentePre = null, csUltimoItemId = null;
let cnvConsultenteId = '', cnvNovoNome = '';

const csEhEu = (q) => !!(q && q.eu);
const csDebounce = (f, ms) => { let t = 0; return (...a) => { clearTimeout(t); t = setTimeout(() => f(...a), ms || 700); }; };
const csOraculosDe = (q) => (q.eu ? CS_ORACULOS.map((o) => o.id) : (q.oraculos || []));

/** A consulta fixa "Para mim". */
function csParaMim() {
  let q = consultas.find((x) => x.id === CS_EU);
  if (!q) {
    q = { id: CS_EU, eu: true, consulenteId: '', data: Date.now(), pergunta: '', tema: '', oraculos: [], itens: [], nota: '', recado: '', proxima: '', v2: 1 };
    consultas.unshift(q); csSalvarQ();
  }
  return q;
}

/** Consulta de pessoa que ainda não foi encerrada e que a pessoa deixou para jogar algo para si. */
function csPendente() {
  const a = csAtiva();
  if (a && !a.eu && !a.encerrada) return a;
  const q = consultas.find((x) => x.id === guardado(CS_ANT, null));
  return q && !q.eu && !q.encerrada ? q : null;
}

// ---------------------------------------------------------------- Migração (pode rodar de novo sem estragar)
function csMigrarMesa() {
  let mq = false, mh = false;
  const eu = consultas.some((q) => q.eu);
  consultas.forEach((q) => {
    if (q.v2) return;
    q.v2 = 1; mq = true;
    if (!q.encerrada && q.id !== consultaAtivaId) q.encerrada = q.data;
    (q.itens || []).forEach((it) => {
      if (it.entregar && (it.nota || '').trim()) { it.recado = it.nota; it.nota = ''; }
      it.recado = it.recado || ''; it.pergunta = it.pergunta || '';
    });
    if (q.notaEntregar && (q.nota || '').trim()) { q.recado = q.nota; q.nota = ''; }
    q.recado = q.recado || ''; q.proxima = q.proxima || '';
  });
  historico.forEach((h) => {
    if (h.v2) return;
    h.v2 = 1; mh = true;
    if (h.entregar && (h.notas || '').trim()) { h.recado = h.notas; h.notas = ''; }
    if (!h.consultaId && !h.consulenteId && !(h.cliente || '').trim()) h.consultaId = CS_EU; // jogadas sem pessoa vão para Para mim
  });
  if (mh && historico.some((h) => h.consultaId === CS_EU) && !eu) csParaMim();
  if (mq) csSalvarQ();
  if (mh) guardar('tarot.historico', historico);
}
csMigrarMesa();

// ---------------------------------------------------------------- Imagens dos resultados (IndexedDB)
const csDb = () => new Promise((ok, err) => {
  const r = indexedDB.open('anima-consultas', 1);
  r.onupgradeneeded = () => r.result.createObjectStore('imgs');
  r.onsuccess = () => ok(r.result); r.onerror = () => err(r.error);
});
const csChaveImg = (id) => chaveReal('img.' + id);
async function csImgPut(id, urls) {
  try {
    const d = await csDb();
    await new Promise((ok, err) => { const t = d.transaction('imgs', 'readwrite'); t.objectStore('imgs').put(urls, csChaveImg(id)); t.oncomplete = ok; t.onerror = () => err(t.error); });
  } catch (e) { /* sem imagem: o texto continua guardado */ }
}
async function csImgGet(id) {
  try {
    const d = await csDb();
    return await new Promise((ok) => { const r = d.transaction('imgs').objectStore('imgs').get(csChaveImg(id)); r.onsuccess = () => ok(r.result || []); r.onerror = () => ok([]); });
  } catch (e) { return []; }
}
async function csImgApagar(ids) {
  try {
    const d = await csDb();
    await new Promise((ok) => { const t = d.transaction('imgs', 'readwrite'); ids.forEach((i) => t.objectStore('imgs').delete(csChaveImg(i))); t.oncomplete = ok; t.onerror = ok; });
  } catch (e) { /* nada */ }
}
const csApagarImgsDe = (q) => csImgApagar((q.itens || []).map((i) => i.id));

function csParaJpeg(src, w, h) {
  const k = Math.min(1, 1100 / Math.max(w, h)), cv = document.createElement('canvas');
  cv.width = Math.max(1, Math.round(w * k)); cv.height = Math.max(1, Math.round(h * k));
  const x = cv.getContext('2d'); x.fillStyle = '#fbf7ee'; x.fillRect(0, 0, cv.width, cv.height);
  x.drawImage(src, 0, 0, cv.width, cv.height);
  return cv.toDataURL('image/jpeg', 0.88);
}
async function csUrlDe(el) {
  if (!el) return '';
  try {
    if (el.tagName === 'IMG') {
      if (el.hidden || !el.src) return '';
      if (!el.complete) await el.decode();
      return el.naturalWidth ? csParaJpeg(el, el.naturalWidth, el.naturalHeight) : '';
    }
    if (el.tagName === 'CANVAS') return el.width > 10 && el.height > 10 ? csParaJpeg(el, el.width, el.height) : '';
  } catch (e) { /* imagem ainda não pronta */ }
  return '';
}
const CS_IMGS = { iching: ['ic-canvas'], mais: ['ms-canvas'], mapa: ['mp-roda'], sinastria: ['sn-capa', 'sn-roda'], cabala: ['cb-arvore'] };
async function csCapturar(oid, it, tentativa) {
  const ids = CS_IMGS[oid];
  if (!ids) return;
  const urls = [];
  for (const i of ids) { const u = await csUrlDe($(i)); if (u) urls.push(u); }
  if (urls.length) await csImgPut(it.id, urls);
  if (urls.length < ids.length && (tentativa || 0) < 3) setTimeout(() => csCapturar(oid, it, (tentativa || 0) + 1), 1800);
}
const csCanvasDeUrl = (url) => new Promise((ok) => {
  const im = new Image();
  im.onload = () => { const cv = document.createElement('canvas'); cv.width = im.naturalWidth; cv.height = im.naturalHeight; cv.getContext('2d').drawImage(im, 0, 0); ok(cv); };
  im.onerror = () => ok(null); im.src = url;
});
/** As imagens de um resultado em canvas: cartas são refeitas do baralho, o resto vem do IndexedDB. */
async function csCanvasesDe(x) {
  if (x.k === 'leitura') {
    try { const h = historico.find((y) => y.id === x.id); return h ? [await desenharTiragem(h)] : []; } catch (e) { return []; }
  }
  const r = [];
  for (const u of await csImgGet(x.id)) { const cv = await csCanvasDeUrl(u); if (cv) r.push(cv); }
  return r;
}

// ---------------------------------------------------------------- Início, Consultar, Jogar agora
const prepararInicioAntesMesa = PREPARAR.inicio;
PREPARAR.inicio = () => {
  if (prepararInicioAntesMesa) prepararInicioAntesMesa();
  const q = csPendente();
  $('b-consulta-aberta').hidden = !q;
  if (q) $('b-consulta-aberta').textContent = 'Voltar para a consulta em andamento' + (csNomeDe(q) ? ': ' + csNomeDe(q) : '');
  const o = CS_ORACULOS.find((x) => x.id === guardado(CS_ULT, null));
  $('b-repetir').hidden = !o || !CFG.mostrarRepetir;
  if (o) $('b-repetir').textContent = 'Repetir: ' + csNomeOraculo(o.id);
};
// última envoltória de PREPARAR.inicio (depois de app.js e anima.js): chama agora, já com a cadeia completa.
// anima.js (comecar) não chama mais PREPARAR.inicio() direto, porque os scripts depois dele ainda nem carregaram.
PREPARAR.inicio();
$('cf-mostrar-repetir').checked = !!CFG.mostrarRepetir;
$('cf-mostrar-repetir').onchange = () => { CFG.mostrarRepetir = $('cf-mostrar-repetir').checked; salvarCfg(); };
$('b-consultar').onclick = () => csAbrirNova(null);
$('cnv-jogar-agora').onclick = () => ir('catalogo');
$('b-config').onclick = () => ir('config');
$('b-consulentes').onclick = () => ir('consulentes');
$('b-consulta-aberta').onclick = () => {
  const q = csPendente();
  if (!q) return;
  csDefinirAtiva(q.id); csVendoQ = q.id; pilha.length = 0; pilha.push('inicio'); ir('consulta', true);
};
$('cat-cartas').onclick = () => ir('escolha');
const csVerEu = () => { csParaMim(); csVendoQ = CS_EU; ir('consulta'); };
$('b-ver-eu').onclick = csVerEu;
$('cs-eu').onclick = csVerEu;

/** Cada nova jogada começa limpa: o I Ching volta a zero e a pergunta antiga some. */
function csReiniciar(id) {
  if (id === 'iching' && $('ic-nova') && !$('ic-nova').hidden) $('ic-nova').click();
  if (id === 'oraculos') $('or-pergunta').value = '';
}
/** Joga sem consulente: o que sair vai para Para mim, sem perder a consulta de pessoa em andamento. */
function csEntrarEu(id) {
  const a = csAtiva();
  if (a && !a.eu && !a.encerrada) guardar(CS_ANT, a.id);
  csDefinirAtiva(csParaMim().id); csRapida = false;
  if (id) { guardar(CS_ULT, id); csReiniciar(id); }
}
const CS_CAT = { 'cat-cartas': 'cartas', 'b-iching': 'iching', 'b-mapa': 'mapa', 'b-sinastria': 'sinastria', 'b-calculos': 'calculos', 'b-cabala': 'cabala', 'b-mais': 'mais' };
$('tela-catalogo').addEventListener('click', (e) => { const b = e.target.closest('button'); if (b && CS_CAT[b.id]) csEntrarEu(CS_CAT[b.id]); }, true);
function csJogarAgora(id) {
  const o = CS_ORACULOS.find((x) => x.id === id);
  if (!o) return;
  csEntrarEu(id); pilha.length = 0; pilha.push('inicio', 'catalogo'); ir(o.tela, true);
}
$('b-repetir').onclick = () => csJogarAgora(guardado(CS_ULT, null));

// ---------------------------------------------------------------- Consultar: escolher a pessoa e os oráculos
function csAbrirNova(consulenteId) {
  csModoNova = 'nova'; csMarcados = new Set(); csConsulentePre = consulenteId;
  ir('consulta-nova');
}
function csDesenharLista() {
  const caixa = $('cnv-lista'); caixa.innerHTML = '';
  CS_ORACULOS.forEach((o) => {
    const l = document.createElement('label'), k = document.createElement('input'), s = document.createElement('span');
    l.className = 'marca'; k.type = 'checkbox'; k.checked = csMarcados.has(o.id);
    k.onchange = () => { if (k.checked) csMarcados.add(o.id); else csMarcados.delete(o.id); csContagem(); };
    s.textContent = ' ' + csNomeOraculo(o.id) + '. ' + o.desc;
    l.appendChild(k); l.appendChild(s); caixa.appendChild(l);
  });
  csContagem();
}
function csContagem() {
  const n = csMarcados.size;
  $('cnv-oraculos-abrir').textContent = n === 0 ? 'Nenhum oráculo marcado. Dá para começar assim e adicionar depois.' : csPlural(n, 'oráculo marcado', 'oráculos marcados') + '.';
}
$('cnv-oraculos-abrir').onclick = () => {
  const d = $('cnv-oraculos-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('cnv-dialogo-titulo').focus(), 50);
};
$('cnv-oraculos-fechar').onclick = () => $('cnv-oraculos-dialogo').close();
function csListarPredefinicoes() {
  const s = $('cnv-pre'); s.innerHTML = '';
  if (!predefinicoes.length) { const o = document.createElement('option'); o.textContent = 'Nenhuma predefinição guardada'; o.value = ''; s.appendChild(o); }
  predefinicoes.forEach((p) => { const o = document.createElement('option'); o.value = p.id; o.textContent = p.nome; s.appendChild(o); });
}
PREPARAR['consulta-nova'] = () => {
  const mudar = csModoNova === 'mudar';
  $('cnv-quem').hidden = mudar;
  $('cnv-titulo').textContent = mudar ? 'Adicionar outro oráculo' : 'Consultar';
  $('cnv-oraculos-titulo').textContent = mudar ? 'Oráculos desta consulta' : 'Quais oráculos';
  $('cnv-abrir').textContent = mudar ? 'Salvar e voltar à consulta' : 'Começar a consulta';
  if (!mudar) {
    cnvConsultenteId = csConsulentePre || (consulentes.length ? '' : '+'); cnvNovoNome = '';
    csAtualizarBotaoConsulente();
  }
  csDesenharLista(); csListarPredefinicoes();
};
function csNomeConsultenteEscolhido() {
  if (cnvConsultenteId === '+') return cnvNovoNome;
  const c = consulentes.find((x) => x.id === cnvConsultenteId);
  return c ? c.nome : '';
}
function csAtualizarBotaoConsulente() {
  const nome = csNomeConsultenteEscolhido();
  $('cnv-consulente-abrir').textContent = 'Consultente: ' + (nome || 'escolher');
}
function csDesenharConsulentes() {
  const caixa = $('cnv-consulente-lista'); caixa.innerHTML = '';
  consulentes.slice().sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')).forEach((c) => {
    const b = document.createElement('button'); b.type = 'button'; b.textContent = c.nome;
    b.onclick = () => { cnvConsultenteId = c.id; csAtualizarBotaoConsulente(); $('cnv-consulente-dialogo').close(); };
    caixa.appendChild(b);
  });
}
$('cnv-consulente-abrir').onclick = () => {
  csDesenharConsulentes();
  $('cnv-novo-caixa').hidden = true; $('cnv-nome').value = '';
  const d = $('cnv-consulente-dialogo');
  d.onclose = () => { dialogoAberto = null; };
  dialogoAberto = d;
  d.showModal();
  setTimeout(() => $('cnv-consulente-dialogo-titulo').focus(), 50);
};
$('cnv-novo-abrir').onclick = () => { $('cnv-novo-caixa').hidden = false; $('cnv-nome').focus(); };
$('cnv-novo-usar').onclick = () => {
  const nome = $('cnv-nome').value.trim();
  if (!nome) { falar('Escreva o nome do novo consulente.', true); $('cnv-nome').focus(); return; }
  cnvConsultenteId = '+'; cnvNovoNome = nome;
  csAtualizarBotaoConsulente();
  $('cnv-consulente-dialogo').close();
};
$('cnv-consulente-fechar').onclick = () => $('cnv-consulente-dialogo').close();
$('cnv-pre-usar').onclick = () => {
  const p = predefinicoes.find((x) => x.id === $('cnv-pre').value);
  if (!p) { falar('Escolha uma predefinição.', true); return; }
  csMarcados = new Set(p.oraculos.filter((id) => CS_ORACULOS.some((o) => o.id === id)));
  csDesenharLista();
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
  const ordem = CS_ORACULOS.map((o) => o.id).filter((id) => csMarcados.has(id));
  if (csModoNova === 'mudar') {
    const q = consultas.find((x) => x.id === csVendoQ);
    if (q) { q.oraculos = ordem; csSalvarQ(); }
    falar('Oráculos da consulta atualizados.');
    voltar();
    return;
  }
  let cid = cnvConsultenteId;
  if (!cid) { falar('Escolha o consultente ou crie um novo.', true); $('cnv-consulente-abrir').focus(); return; }
  if (cid === '+') {
    if (!cnvNovoNome) { falar('Escreva o nome do novo consulente.', true); $('cnv-consulente-abrir').focus(); return; }
    cid = csPorNome(cnvNovoNome, true).id;
  }
  const q = { id: csId('q'), consulenteId: cid, data: Date.now(), oraculos: ordem, itens: [], nota: '', recado: '', proxima: '', v2: 1 };
  consultas.unshift(q); csSalvarQ(); csDefinirAtiva(q.id); csVendoQ = q.id;
  pilha.length = 0; pilha.push('inicio');
  falar('Consulta aberta para ' + csNomeDe(q) + (ordem.length ? ', com ' + csPlural(ordem.length, 'oráculo', 'oráculos') + '.' : '. Toque em Adicionar outro oráculo.'));
  ir('consulta', true);
};

// ---------------------------------------------------------------- A mesa da consulta
function csAbrirConsulta(id) { csVendoQ = id; ir('consulta'); }
function csLembreteDe(q) {
  if (q.eu || !q.consulenteId) return null;
  return csConsultasDe(q.consulenteId).find((p) => p.id !== q.id && p.data < q.data && (p.proxima || '').trim() && !p.proximaFeita) || null;
}
function csAbrirOraculo(q, o) {
  csDefinirAtiva(q.id); guardar(CS_ULT, o.id); csRapida = false; csReiniciar(o.id);
  pilha.length = 0; pilha.push('inicio'); pilha.push(q.eu ? 'catalogo' : 'consulta');
  ir(o.tela, true);
  if (o.id === 'cartas') $('e-pergunta').value = '';
  falar((q.eu ? 'Para mim' : 'Consulta de ' + csNomeDe(q)) + '. O resultado fica guardado sozinho.');
}
function csDesenharItem(q, x) {
  const d = document.createElement('details'); d.className = 'resultado-item';
  const s = document.createElement('summary');
  s.textContent = csNomeOraculo(x.tipo) + ': ' + x.titulo + (x.pergunta ? '. Pergunta: ' + x.pergunta : '') + (x.recado ? ', com recado' : '');
  d.appendChild(s); d.open = x.id === csAbrirId;
  if (x.pergunta) { const p = document.createElement('p'); p.textContent = 'Pergunta: ' + x.pergunta; d.appendChild(p); }
  String(x.texto || '').split('\n').filter((l) => l.trim()).forEach((l) => { const p = document.createElement('p'); p.textContent = l; d.appendChild(p); });
  // imagem: só aparece se a pessoa pedir
  const caixaImg = document.createElement('div'); caixaImg.hidden = true; d.appendChild(caixaImg);
  const bi = document.createElement('button'); bi.textContent = 'Mostrar a imagem'; bi.hidden = true;
  let carregada = false;
  bi.onclick = async () => {
    if (!caixaImg.hidden) { caixaImg.hidden = true; bi.textContent = 'Mostrar a imagem'; return; }
    if (!carregada) {
      bi.disabled = true;
      (await csCanvasesDe(x)).forEach((cv) => {
        const im = document.createElement('img'); im.src = cv.toDataURL('image/jpeg', 0.85); im.alt = ''; im.setAttribute('aria-hidden', 'true');
        im.style.cssText = 'display:block;max-width:100%;height:auto;margin:8px auto;border-radius:8px'; caixaImg.appendChild(im);
      });
      bi.disabled = false; carregada = true;
    }
    caixaImg.hidden = false; bi.textContent = 'Esconder a imagem';
  };
  d.appendChild(bi);
  if (x.k === 'leitura') bi.hidden = false;
  else csImgGet(x.id).then((u) => { bi.hidden = !u.length; });
  const campo = (rot, chave, linhas) => {
    const l = document.createElement('label'), t = document.createElement('textarea'), id = 'ci-' + chave + '-' + x.id;
    l.htmlFor = id; l.textContent = rot; t.id = id; t.rows = linhas; t.value = x[chave] || '';
    const gravar = csDebounce(() => { x[chave] = t.value; csGravarItem(x, { [chave]: t.value }); });
    t.addEventListener('input', gravar); t.addEventListener('change', gravar);
    d.appendChild(l); d.appendChild(t);
  };
  campo('Anotação sobre este resultado (só sua)', 'nota', 2);
  if (!q.eu) campo('Recado para ' + (csNomeDe(q) || 'a pessoa') + ' sobre este resultado (vai no arquivo)', 'recado', 2);
  const m = document.createElement('button'); m.textContent = 'Mandar o texto';
  m.onclick = () => A.mandarTexto(x.titulo + (x.pergunta ? '\nPergunta: ' + x.pergunta : '') + '\n' + x.texto);
  d.appendChild(m);
  if (x.k === 'leitura') {
    const mesa = document.createElement('button'); mesa.textContent = 'Abrir a tiragem na mesa das cartas';
    mesa.onclick = () => { const h = historico.find((y) => y.id === x.id); if (h) abrirMesa(JSON.parse(JSON.stringify(h)), true); };
    d.appendChild(mesa);
  }
  const t = document.createElement('button'); t.className = 'perigo'; t.textContent = 'Tirar este resultado da consulta';
  t.onclick = async () => {
    if (!(await perguntar('Tirar este resultado da consulta?' + (x.k === 'leitura' ? ' A tiragem continua em Tiragens guardadas.' : ''), { sim: 'Tirar' }))) return;
    if (x.k === 'leitura') csGravarLeitura(x.id, { consultaId: undefined });
    else { q.itens = q.itens.filter((i) => i.id !== x.id); csSalvarQ(); csImgApagar([x.id]); }
    falar('Tirei da consulta.'); PREPARAR.consulta(); $('cc-titulo').focus();
  };
  d.appendChild(t);
  return d;
}
PREPARAR.consulta = () => {
  if (!csVendoQ && consultaAtivaId) csVendoQ = consultaAtivaId;
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) { voltar(); return; }
  const eu = csEhEu(q), nome = csNomeDe(q), itens = csItensDe(q), andando = q.id === consultaAtivaId && !q.encerrada;
  $('cc-titulo').textContent = eu ? 'Para mim' : 'Consulta de ' + nome + ', ' + csData(q.data);
  $('cc-dados').textContent = eu ? 'Tudo o que você joga em Jogar agora fica aqui. ' + csPlural(itens.length, 'resultado', 'resultados') + '.'
    : (q.encerrada ? 'Consulta encerrada em ' + csData(q.encerrada) + '. ' : 'Consulta em andamento. ') + csPlural(itens.length, 'resultado', 'resultados') + '.';
  const lem = csLembreteDe(q);
  $('cc-lembrete-caixa').hidden = !lem;
  if (lem) { $('cc-lembrete').textContent = lem.proxima.trim(); $('cc-lembrete-ok').onclick = () => { lem.proximaFeita = true; csSalvarQ(); $('cc-lembrete-caixa').hidden = true; falar('Lembrete apagado.'); }; }
  const rot = $('cc-roteiro'); rot.innerHTML = '';
  csOraculosDe(q).forEach((id) => {
    const o = CS_ORACULOS.find((x) => x.id === id);
    if (!o) return;
    const feitos = itens.filter((x) => x.tipo === id).length;
    const li = document.createElement('li'), b = document.createElement('button');
    b.textContent = csNomeOraculo(id) + (feitos ? ', ' + csPlural(feitos, 'jogada', 'jogadas') : (eu ? '' : ', pendente'));
    b.onclick = () => csAbrirOraculo(q, o);
    li.appendChild(b); rot.appendChild(li);
  });
  $('cc-mudar').hidden = eu;
  const caixa = $('cc-itens'); caixa.innerHTML = '';
  $('cc-vazio').hidden = itens.length > 0;
  csAbrirId = csUltimoItemId === '*' ? (itens.length ? itens[itens.length - 1].id : null) : csUltimoItemId;
  itens.forEach((x) => caixa.appendChild(csDesenharItem(q, x)));
  csUltimoItemId = null;
  $('cc-nota').value = q.nota || ''; $('cc-recado').value = q.recado || ''; $('cc-proxima').value = q.proxima || '';
  $('cc-notas-det').open = !!(q.nota || q.recado || q.proxima);
  $('cc-recado-caixa').hidden = eu;
  $('cc-recado-rot').textContent = 'Recado para ' + (nome || 'a pessoa') + ' sobre esta consulta (vai no arquivo)';
  $('cc-mandar-arquivo').hidden = eu; $('cc-arquivo').hidden = eu;
  $('cc-mandar-arquivo').textContent = 'Mandar o arquivo de ' + (nome || 'a pessoa');
  $('cc-encerrar').hidden = eu || !andando;
  $('cc-apagar').textContent = eu ? 'Apagar o que está em Para mim' : 'Apagar esta consulta';
};
function csGravarCamposConsulta() {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q || telaAtual !== 'consulta') return;
  q.nota = $('cc-nota').value; q.recado = $('cc-recado').value; q.proxima = $('cc-proxima').value;
  if (q.proxima.trim()) q.proximaFeita = false;
  csSalvarQ();
}
['cc-nota', 'cc-recado', 'cc-proxima'].forEach((id) => {
  const g = csDebounce(csGravarCamposConsulta);
  $(id).addEventListener('input', g); $(id).addEventListener('change', csGravarCamposConsulta);
});
$('cc-mudar').onclick = () => {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) return;
  csModoNova = 'mudar'; csMarcados = new Set(q.oraculos);
  ir('consulta-nova');
};
$('cc-encerrar').onclick = () => {
  csGravarCamposConsulta();
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) return;
  q.encerrada = Date.now(); csSalvarQ();
  if (consultaAtivaId === q.id) csDefinirAtiva(null);
  if (guardado(CS_ANT, null) === q.id) guardar(CS_ANT, null);
  pilha.length = 0; pilha.push('inicio');
  PREPARAR.consulta();
  falar('Consulta encerrada. Ela continua guardada em Consulentes. Para mandar o arquivo, toque em Mandar o arquivo.');
};
$('cc-apagar').onclick = async () => {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) return;
  const n = csItensDe(q).length;
  if (!(await perguntar((q.eu ? 'Apagar ' : 'Apagar esta consulta e ') + csPlural(n, 'resultado', 'resultados') + '? As tiragens de cartas continuam em Tiragens guardadas.', { sim: 'Apagar' }))) return;
  csApagarImgsDe(q);
  historico.forEach((h) => { if (h.consultaId === q.id) delete h.consultaId; });
  guardar('tarot.historico', historico);
  if (leitura && leitura.consultaId === q.id) { delete leitura.consultaId; guardar('tarot.leitura', leitura); }
  if (q.eu) { q.itens = []; csSalvarQ(); PREPARAR.consulta(); falar('Apaguei.'); return; }
  consultas = consultas.filter((x) => x.id !== q.id); csSalvarQ();
  if (consultaAtivaId === q.id) csDefinirAtiva(null);
  csVendoQ = null;
  falar('Apaguei a consulta.');
  voltar();
};

// ---------------------------------------------------------------- Guardar o resultado de cada oráculo, sozinho
/** O resultado que está na tela de cada oráculo (null se ainda não há). */
const CS_COLETA = {
  iching: () => {
    if (typeof icLinhas === 'undefined' || icLinhas.length < 6 || $('ic-resultado').hidden) return null;
    const r = icResultado(icLinhas);
    return { titulo: 'Hexagrama ' + r.h[0] + ', ' + r.h[3], pergunta: $('ic-pergunta').value.trim(), texto: r.partes.join('\n') };
  },
  mapa: () => (mptUltimo ? { titulo: mptUltimo.titulo, texto: mptUltimo.partes.join('\n') + (mptUltimo.leitura ? '\n\nLeitura\n' + mptUltimo.leitura.join('\n') : '') } : null),
  sinastria: () => (sntUltimo ? { titulo: sntUltimo.titulo, texto: sntUltimo.partes.join('\n') + (sntUltimo.leitura ? '\n\nLeitura\n' + sntUltimo.leitura.join('\n') : '') } : null),
  calculos: () => (clUltimo ? { titulo: clUltimo.titulo, texto: clUltimo.partes.join('\n') } : null),
  cabala: () => (cbUltimo ? { titulo: cbUltimo.titulo, texto: cbUltimo.partes.join('\n') } : null),
  oraculos: () => (orUltimo ? { titulo: orUltimo.titulo, pergunta: $('or-pergunta').value.trim(), texto: orUltimo.partes.join('\n') } : null),
  mais: () => (maisDef && maisR ? { titulo: maisDef.nome + ': ' + maisR.titulo, pergunta: maisR.pergunta || '', texto: maisTexto(maisDef, maisR).join('\n') } : null)
};
const CS_QUAL_TELA = {};
CS_ORACULOS.forEach((o) => { if (o.id !== 'cartas') CS_QUAL_TELA[o.tela] = o.id; });

async function csAutoGuardar(id) {
  const q = csAtiva(), o = CS_ORACULOS.find((x) => x.id === id);
  if (!q || !o || telaAtual !== o.tela) return;
  const c = CS_COLETA[id] && CS_COLETA[id]();
  if (!c) return;
  if (q.itens.some((i) => i.tipo === id && i.titulo === c.titulo && i.texto === c.texto)) return;
  let it = q.itens.slice().reverse().find((i) => i.tipo === id && i.titulo === c.titulo && c.texto.startsWith(i.texto)); // leitura que completa o resultado
  const novo = !it;
  if (it) it.texto = c.texto;
  else { it = { id: csId('i'), tipo: id, titulo: c.titulo, pergunta: c.pergunta || '', texto: c.texto, data: Date.now(), nota: '', recado: '' }; q.itens.push(it); }
  csSalvarQ(); csUltimoItemId = it.id;
  if (novo) { falar('Guardado ' + (q.eu ? 'em Para mim' : 'na consulta de ' + csNomeDe(q)) + '.'); if (typeof somOraculo === 'function') somOraculo('consulta', 'acao'); }
  csCapturar(id, it, 0);
}
const CS_OBS = [['iching', 'ic-res-texto'], ['calculos', 'cl-res-texto'], ['mapa', 'mp-res-texto'], ['mapa', 'mp-leitura-texto'], ['sinastria', 'sn-res-texto'], ['sinastria', 'sn-leitura-texto'], ['cabala', 'cb-res-texto'], ['oraculos', 'or-res-texto'], ['mais', 'ms-res-texto']];
CS_OBS.forEach(([oid, cid]) => {
  const el = $(cid);
  if (!el) return;
  const g = csDebounce(() => csAutoGuardar(oid), 900);
  new MutationObserver(g).observe(el, { childList: true, subtree: true, characterData: true });
});
// as cartas já ficam na consulta sozinhas (consultaId)

// ---------------------------------------------------------------- Barra nos oráculos: outra jogada e voltar
function csOraculoDaTela(tela) { const o = csTelaDe(tela === 'mesa' ? 'escolha' : tela); return o ? o.id : null; }
function csCriarBarra(tela) {
  const sec = $('tela-' + tela);
  const barra = document.createElement('div');
  barra.className = 'barra-consulta'; barra.hidden = true; barra.dataset.tela = tela;
  const h = document.createElement('h3'); barra.appendChild(h);
  const p = document.createElement('p'); p.className = 'ajuda'; p.textContent = 'O resultado fica guardado sozinho.'; barra.appendChild(p);
  const outra = document.createElement('button'); outra.className = 'cs-outra';
  outra.onclick = () => { const q = csAtiva(), o = CS_ORACULOS.find((x) => x.id === csOraculoDaTela(tela)); if (q && o) csAbrirOraculo(q, o); };
  const v = document.createElement('button'); v.className = 'cs-volta';
  v.onclick = () => { const q = csAtiva(); if (!q) return; csVendoQ = q.id; csUltimoItemId = '*'; pilha.length = 0; pilha.push('inicio'); ir('consulta', true); };
  barra.appendChild(outra); barra.appendChild(v);
  const fim = Array.from(sec.children).filter((el) => el.matches('button.voltar')).pop();
  if (fim) sec.insertBefore(barra, fim); else sec.appendChild(barra);
}
Object.keys(CS_QUAL_TELA).forEach((t) => csCriarBarra(t));
csCriarBarra('mesa');
function csAtualizarBarras(nome) {
  const q = csAtiva();
  document.querySelectorAll('.barra-consulta[data-tela]').forEach((b) => {
    b.hidden = !(q && b.dataset.tela === nome);
    if (b.hidden) return;
    b.querySelector('h3').textContent = q.eu ? 'Para mim' : 'Consulta em andamento' + (csNomeDe(q) ? ': ' + csNomeDe(q) : '');
    b.querySelector('.cs-outra').textContent = 'Outra jogada de ' + csNomeOraculo(csOraculoDaTela(nome));
    b.querySelector('.cs-volta').textContent = q.eu ? 'Ver o que joguei, em Para mim' : 'Voltar à consulta';
  });
  const c = q && csConsulente(q.consulenteId);
  if (c && c.nasc && nome === 'mapa' && !$('mp-data').value.trim()) {
    $('mp-nome').value = c.nome; $('mp-data').value = c.nasc.split('-').reverse().join('/');
    if (c.hora && /^\d{1,2}:\d{2}$/.test(c.hora)) { $('mp-hora').value = c.hora; $('mp-semhora').checked = false; } else { $('mp-semhora').checked = true; }
    $('mp-semhora').dispatchEvent(new Event('change'));
  }
  // o I Ching já vem com a pergunta da última jogada de cartas desta consulta, para confirmar
  if (q && nome === 'iching' && !$('ic-pergunta').value.trim()) {
    const ult = csItensDe(q).filter((x) => x.tipo === 'cartas' && x.pergunta).pop();
    if (ult) { $('ic-pergunta').value = ult.pergunta; falar('A pergunta veio da última jogada de cartas: ' + ult.pergunta + '. Pode trocar.'); }
  }
}
const irAntesMesa = ir;
ir = function (...args) {
  const r = irAntesMesa.apply(this, args);
  csAtualizarBarras(args[0]);
  return r;
};

// ---------------------------------------------------------------- Arquivo do consulente
/** Consultas e tiragens avulsas da pessoa, da mais nova para a mais antiga. */
function csMontarArquivo(c, q, escopo) {
  const sec = [];
  const qs = escopo === 'consulta' && q ? [q] : csConsultasDe(c.id);
  qs.forEach((x) => {
    const itens = csItensDe(x), rec = (x.recado || '').trim();
    if (!itens.length && !rec) return;
    sec.push({ data: x.data, titulo: 'Consulta de ' + csData(x.data), oraculos: Array.from(new Set(itens.map((i) => csNomeOraculo(i.tipo)))).join(', '), itens, recado: rec });
  });
  if (c && !(escopo === 'consulta' && q)) {
    csTiragensAvulsas(c.id).forEach((h) => sec.push({ data: h.data, titulo: 'Tiragem de cartas de ' + csData(h.data), oraculos: 'Cartas', itens: [csItemDeLeitura(h, '')], recado: '' }));
  }
  sec.sort((a, b) => b.data - a.data);
  return sec;
}
function csTextoArquivo(c, sec) {
  const l = ['Suas consultas' + (c ? ', ' + c.nome : '')];
  sec.forEach((s) => {
    l.push('', s.titulo);
    s.itens.forEach((x) => {
      l.push('', csNomeOraculo(x.tipo) + ': ' + x.titulo);
      if (x.pergunta) l.push('Pergunta: ' + x.pergunta);
      l.push(x.texto);
      if ((x.recado || '').trim()) l.push('Recado: ' + x.recado.trim());
    });
    if (s.recado) l.push('', 'Recado da consulta: ' + s.recado);
  });
  return l.join('\n');
}
async function csBlocosArquivo(c, sec) {
  const b = [{ t: 'h1', s: c ? 'Suas consultas, ' + c.nome : 'Suas consultas' }];
  const por = (CFG.oraculista || '').trim();
  b.push({ t: 'peq', s: [por ? 'Atendimento: ' + por : '', csPlural(sec.length, 'registro', 'registros') + ', de ' + csData(sec[sec.length - 1].data) + ' a ' + csData(sec[0].data)].filter(Boolean).join('. ') });
  b.push({ t: 'p', s: 'Aqui estão as suas consultas, da mais recente para a mais antiga. Cada uma traz as perguntas, os resultados com as explicações e os recados.' });
  b.push({ t: 'h2', s: 'Índice' });
  sec.forEach((s, i) => b.push({ t: 'p', s: (i + 1) + '. ' + s.titulo + (s.oraculos ? ', ' + s.oraculos : '') }));
  for (const s of sec) {
    b.push({ t: 'quebra' }, { t: 'h2', s: s.titulo });
    if (s.oraculos) b.push({ t: 'peq', s: 'Oráculos: ' + s.oraculos });
    for (const x of s.itens) {
      b.push({ t: 'h2', s: csNomeOraculo(x.tipo) + ': ' + x.titulo });
      if (x.pergunta) b.push({ t: 'p', s: 'Pergunta: ' + x.pergunta });
      for (const cv of await csCanvasesDe(x)) b.push({ t: 'img', cv, w: Math.min(900, Math.round(1250 * cv.width / cv.height)) });
      String(x.texto || '').split('\n').filter((l) => l.trim()).forEach((l) => b.push({ t: 'p', s: l }));
      if ((x.recado || '').trim()) b.push({ t: 'p', s: 'Recado: ' + x.recado.trim() });
    }
    if (s.recado) b.push({ t: 'p', s: 'Recado da consulta: ' + s.recado });
  }
  b.push({ t: 'quebra' }, { t: 'peq', s: 'Gerado pelo Ânima. As leituras são um jogo de reflexão, não uma previsão.' });
  return b;
}
/** escopo: 'tudo' ou 'consulta'. formato: 'pdf' ou 'texto'. acao: 'guardar' ou 'mandar'. */
async function csArquivoFazer(c, q, escopo, formato, acao) {
  if (!c) { falar('Não achei a pessoa desta consulta.', true); return; }
  csGravarCamposConsulta();
  const sec = csMontarArquivo(c, q, escopo);
  if (!sec.length) { falar('Ainda não há nada para pôr no arquivo.', true); return; }
  if (formato === 'texto') { A.mandarTexto(csTextoArquivo(c, sec)); return; }
  const nome = 'Ânima - ' + c.nome + ' - ' + new Date().toISOString().slice(0, 10);
  await maisFazerPdf(nome, await csBlocosArquivo(c, sec), acao);
  const i = window.__pdfInfo;
  if (i && i.nome === nome) falar('PDF de ' + csPlural(i.folhas, 'folha', 'folhas') + ', ' + (i.bytes / 1048576).toFixed(1).replace('.', ',') + ' megabytes.');
}
let csArqCtx = null;
function csAbrirArquivo(ficha) {
  if (ficha) csArqCtx = { c: csConsulente(csVendoC), q: null };
  else { const q = consultas.find((x) => x.id === csVendoQ); csArqCtx = { c: q && csConsulente(q.consulenteId), q }; }
  ir('arquivo');
}
PREPARAR.arquivo = () => {
  const x = csArqCtx;
  $('ar-titulo').textContent = 'Arquivo' + (x && x.c ? ' de ' + x.c.nome : '');
  const op = $('ar-escopo').querySelector('option[value="consulta"]');
  op.hidden = op.disabled = !(x && x.q);
  $('ar-escopo').value = x && x.q ? 'consulta' : 'tudo';
  csArqAviso();
};
function csArqAviso() {
  const texto = $('ar-formato').value === 'texto';
  $('ar-guardar').hidden = texto;
  $('ar-aviso').textContent = texto ? 'Texto só se manda: não há como guardar.' : '';
}
$('ar-formato').onchange = csArqAviso;
const csArqBotao = (acao) => () => { if (csArqCtx) csArquivoFazer(csArqCtx.c, csArqCtx.q, $('ar-escopo').value, $('ar-formato').value, acao); };
$('ar-mandar').onclick = csArqBotao('mandar');
$('ar-guardar').onclick = csArqBotao('guardar');
$('cc-arquivo').onclick = () => csAbrirArquivo(false);
$('cn-arquivo').onclick = () => csAbrirArquivo(true);
$('cc-mandar-arquivo').onclick = () => { const q = consultas.find((x) => x.id === csVendoQ); if (q) csArquivoFazer(csConsulente(q.consulenteId), q, 'tudo', 'pdf', 'mandar'); };
$('cn-mandar-arquivo').onclick = () => csArquivoFazer(csConsulente(csVendoC), null, 'tudo', 'pdf', 'mandar');

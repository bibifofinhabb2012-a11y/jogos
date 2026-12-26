// Ânima: revisar uma consulta com o Claude, pelo conector (servidor em conector/). Carregado depois de consulta-mesa.js.
// O app manda a consulta, a revisão é feita na conversa com o Claude e volta para cá quando marcada como pronta.
// Nada sai do aparelho sem tocar em "Revisar com o Claude". A chave é sorteada aqui e não entra na cópia de segurança.
'use strict';

const SERVIDOR_CONECTOR = window.__servidorConector || 'https://anima-conector.vozinteira-5b829372.workers.dev';
const CN_CHAVE = 'anima.conector', CN_ENVIADAS = 'tarot.conectorEnviadas';

function cnChave() {
  let c = localStorage.getItem(CN_CHAVE);
  if (!/^[a-f0-9]{64}$/.test(c || '')) {
    c = Array.from(crypto.getRandomValues(new Uint8Array(32)), (b) => b.toString(16).padStart(2, '0')).join('');
    localStorage.setItem(CN_CHAVE, c);
  }
  return c;
}
const cnEnviadas = () => guardado(CN_ENVIADAS, {});
function cnGuardarEnvio(qid, dados) { const t = cnEnviadas(); if (dados) t[qid] = dados; else delete t[qid]; guardar(CN_ENVIADAS, t); }

async function cnChamar(metodo, qid, corpo) {
  const cab = { Authorization: 'Bearer ' + cnChave() };
  if (corpo) cab['Content-Type'] = 'application/json';
  const r = await fetch(SERVIDOR_CONECTOR + '/api/consulta/' + qid, { method: metodo, headers: cab, body: corpo ? JSON.stringify(corpo) : undefined });
  if (!r.ok) throw new Error('o servidor respondeu ' + r.status);
  return r.json();
}

function cnPacote(q) {
  return {
    consulente: csNomeDe(q), data: csData(q.data), pergunta: q.pergunta || '', recado: q.recado || '', nota: q.nota || '', proxima: q.proxima || '',
    itens: csItensDe(q).map((x) => ({ id: x.id, k: x.k, oraculo: csNomeOraculo(x.tipo), titulo: x.titulo, pergunta: x.pergunta || '', texto: x.texto, recado: x.recado || '', nota: x.nota || '' }))
  };
}
/** Os campos que a revisão pode mudar, como estão agora: 'recado' (da consulta) e 'idDoResultado|recado'. */
function cnCampos(q) {
  const p = cnPacote(q), c = { recado: p.recado, nota: p.nota, proxima: p.proxima };
  p.itens.forEach((i) => ['pergunta', 'recado', 'nota', 'texto'].forEach((k) => { c[i.id + '|' + k] = i[k]; }));
  return c;
}

/** Aplica uma revisão pronta. O que foi mudado nos dois lados só troca se a pessoa confirmar. */
async function cnAplicar(q, revisao) {
  const envio = cnEnviadas()[q.id];
  const agora = cnCampos(q), mudancas = [];
  Object.entries(revisao.campos || {}).forEach(([k, v]) => mudancas.push({ chave: k, campo: k, valor: v }));
  Object.entries(revisao.itens || {}).forEach(([id, campos]) => Object.entries(campos).forEach(([k, v]) => mudancas.push({ chave: id + '|' + k, id, campo: k, valor: v })));
  const antes = envio.aplicadas || {}; // o que uma revisão anterior já trouxe não volta
  const validas = mudancas.filter((m) => m.chave in agora && agora[m.chave] !== m.valor && antes[m.chave] !== m.valor);
  const conflito = (m) => agora[m.chave] !== (envio.campos[m.chave] || '');
  let trocar = true;
  const n = validas.filter(conflito).length;
  if (n) trocar = await perguntar('Você mudou ' + csPlural(n, 'campo', 'campos') + ' neste aparelho depois de mandar a consulta. Trocar pelo que veio revisado? Se não, o resto da revisão entra assim mesmo.', { sim: 'Trocar' });
  let feitas = 0;
  validas.forEach((m) => {
    if (conflito(m) && !trocar) return;
    if (!m.id) q[m.campo] = m.valor;
    else {
      const x = csItensDe(q).find((i) => i.id === m.id);
      if (!x) return;
      if (x.k === 'leitura') csGravarLeitura(x.id, { [m.campo === 'nota' ? 'notas' : m.campo]: m.valor });
      else csGravarItem(x, { [m.campo]: m.valor });
    }
    if (m.campo === 'proxima') q.proximaFeita = false;
    feitas++;
  });
  csSalvarQ();
  const aplicadas = Object.assign({}, antes);
  mudancas.forEach((m) => { aplicadas[m.chave] = m.valor; });
  cnGuardarEnvio(q.id, { campos: cnCampos(q), vista: revisao.quando, aplicadas });
  return feitas;
}

let cnOcupado = false;
/** Busca a revisão da consulta aberta. calado: só fala quando há novidade. */
async function cnBuscar(calado) {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q || cnOcupado || !cnEnviadas()[q.id]) return 0;
  cnOcupado = true;
  try {
    const r = await cnChamar('GET', q.id);
    const envio = cnEnviadas()[q.id];
    if (!r.revisao || r.revisao.quando === envio.vista) {
      if (!calado) falar(r.existe ? 'Ainda não há revisão pronta.' : 'Essa consulta não está mais no servidor. Mande de novo.', true);
      return 0;
    }
    if (telaAtual !== 'consulta' || csVendoQ !== q.id) return 0;
    csGravarCamposConsulta();
    const n = await cnAplicar(q, r.revisao);
    PREPARAR.consulta();
    falar(n ? 'A revisão do Claude entrou: ' + csPlural(n, 'campo mudado', 'campos mudados') + '. Confira e toque em Mandar o arquivo.' : 'A revisão chegou e não mudou nada aqui.', true);
    return n;
  } catch (e) {
    if (!calado) falar('Não consegui buscar a revisão: ' + (e.message || 'sem internet') + '.', true);
    return 0;
  } finally { cnOcupado = false; }
}

async function cnMandar() {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q || cnOcupado) return;
  csGravarCamposConsulta();
  if (!csItensDe(q).length) { falar('Essa consulta ainda não tem resultados.', true); return; }
  await cnBuscar(true); // uma revisão pronta e não aplicada não se perde
  cnOcupado = true;
  try {
    await cnChamar('PUT', q.id, cnPacote(q));
    cnGuardarEnvio(q.id, { campos: cnCampos(q), vista: 0 });
    cnMostrar(q);
    falar('Consulta enviada. Peça ao Claude: abra a consulta de ' + (csNomeDe(q) || 'hoje') + '.', true);
  } catch (e) {
    falar('Não consegui enviar: ' + (e.message || 'sem internet') + '.', true);
  } finally { cnOcupado = false; }
}

function cnMostrar(q) {
  const enviada = !!(q && cnEnviadas()[q.id]);
  $('cc-claude').hidden = csEhEu(q);
  $('cc-claude-buscar').hidden = !enviada || csEhEu(q);
  $('cc-claude-tirar').hidden = !enviada || csEhEu(q);
}

const prepararConsultaAntesConector = PREPARAR.consulta;
PREPARAR.consulta = () => {
  prepararConsultaAntesConector();
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q) return;
  cnMostrar(q);
  if (!cnOcupado) setTimeout(() => cnBuscar(true), 400);
};
document.addEventListener('visibilitychange', () => { if (!document.hidden && telaAtual === 'consulta') cnBuscar(true); });

$('cc-claude').onclick = cnMandar;
$('cc-claude-buscar').onclick = () => cnBuscar(false);
$('cc-claude-tirar').onclick = async () => {
  const q = consultas.find((x) => x.id === csVendoQ);
  if (!q || !(await perguntar('Apagar esta consulta do servidor? Aqui no aparelho ela continua.', { sim: 'Apagar do servidor' }))) return;
  try { await cnChamar('DELETE', q.id); cnGuardarEnvio(q.id, null); cnMostrar(q); falar('Apaguei do servidor.'); $('cc-titulo').focus(); }
  catch (e) { falar('Não consegui apagar: ' + (e.message || 'sem internet') + '.', true); }
};

$('cf-claude-copiar').onclick = () => {
  falar(A.copiarTexto(SERVIDOR_CONECTOR + '/mcp/' + cnChave()) ? 'Endereço do conector copiado. É secreto: cole só nos conectores do claude.ai.' : 'Não consegui copiar.', true);
};
$('cf-claude-trocar').onclick = async () => {
  if (!(await perguntar('Trocar o endereço? O antigo para de receber consultas deste aparelho e você terá de colar o novo no claude.ai.', { sim: 'Trocar' }))) return;
  localStorage.removeItem(CN_CHAVE);
  guardar(CN_ENVIADAS, {});
  falar('Endereço trocado. Copie o novo e cole no claude.ai.', true);
};

// Cópia só do diário (versão 1.50, fase 9c): montar o arquivo, conferir e juntar sem duplicar.
// Funções puras, sem tela: rodam na página e em Node (ferramentas/testar_diario.js).
// O diário é: tarot.historico (tiragens guardadas), tarot.consulentes e tarot.consultas do perfil.
// Formato: { formato: 'anima-diario', versao: 1, app, data, perfil: { id, nome }, historico: [], consulentes: [], consultas: [] }
'use strict';

const DIARIO_LISTAS = ['historico', 'consulentes', 'consultas'];
const DIARIO_NOMES = { historico: 'tiragens', consulentes: 'consulentes', consultas: 'consultas' };

function diarioMontar(perfil, historico, consulentes, consultas, appVersao, agora) {
  return {
    formato: 'anima-diario', versao: 1, app: String(appVersao || ''), data: agora || Date.now(),
    perfil: { id: String((perfil && perfil.id) || ''), nome: String((perfil && perfil.nome) || '') },
    historico: historico || [], consulentes: consulentes || [], consultas: consultas || []
  };
}

/** Confere o texto de um arquivo. Devolve { ok, erro, diario, contagem: {historico, consulentes, consultas} }. */
function diarioConferir(texto) {
  let o;
  try { o = JSON.parse(texto); } catch (e) { return { ok: false, erro: 'o arquivo não é um diário do Ânima (não consegui ler)' }; }
  if (!o || typeof o !== 'object' || o.formato !== 'anima-diario') return { ok: false, erro: 'o arquivo não tem a marca do diário do Ânima' };
  if (typeof o.versao !== 'number' || o.versao > 1) return { ok: false, erro: 'o arquivo é de uma versão mais nova do Ânima; atualize o app antes de importar' };
  const contagem = {};
  for (const k of DIARIO_LISTAS) {
    if (o[k] == null) o[k] = [];
    if (!Array.isArray(o[k])) return { ok: false, erro: 'a lista de ' + DIARIO_NOMES[k] + ' está estragada' };
    for (const item of o[k]) {
      if (!item || typeof item !== 'object' || typeof item.id !== 'string' || !item.id) return { ok: false, erro: 'um item de ' + DIARIO_NOMES[k] + ' está sem identificador' };
    }
    contagem[k] = o[k].length;
  }
  return { ok: true, erro: '', diario: o, contagem };
}

/**
 * Junta o que veio do arquivo ao que já existe, sem apagar nada e sem duplicar: o mesmo id fica como está.
 * Exceção: uma consulta com o mesmo id (a "Para mim" tem sempre o mesmo) ganha os resultados que ela ainda não tinha.
 * atual e novo: { historico, consulentes, consultas }.
 * Devolve { resultado, entraram, jaTinha, itensNovos } (entraram e jaTinha por lista; itensNovos conta resultados dentro de consultas).
 */
function diarioJuntar(atual, novo) {
  const resultado = {}, entraram = {}, jaTinha = {};
  let itensNovos = 0;
  for (const k of DIARIO_LISTAS) {
    const base = (atual[k] || []).map((x) => (k === 'consultas' && x && Array.isArray(x.itens) ? Object.assign({}, x, { itens: x.itens.slice() }) : x));
    const porId = new Map(base.map((x) => [x && x.id, x]));
    let e = 0, j = 0;
    for (const item of (novo[k] || [])) {
      const ja = porId.get(item.id);
      if (ja) {
        j++;
        if (k === 'consultas' && Array.isArray(item.itens)) {
          if (!Array.isArray(ja.itens)) ja.itens = [];
          const vistos = new Set(ja.itens.map((r) => r && r.id));
          for (const r of item.itens) if (r && r.id && !vistos.has(r.id)) { vistos.add(r.id); ja.itens.push(r); itensNovos++; }
        }
        continue;
      }
      porId.set(item.id, item); base.push(item); e++;
    }
    resultado[k] = base; entraram[k] = e; jaTinha[k] = j;
  }
  return { resultado, entraram, jaTinha, itensNovos };
}

/** Frase falada com as contagens, por exemplo "3 tiragens, 1 consulente e 2 consultas". */
function diarioFraseContagem(c) {
  const un = { historico: ['tiragem', 'tiragens'], consulentes: ['consulente', 'consulentes'], consultas: ['consulta', 'consultas'] };
  const partes = DIARIO_LISTAS.map((k) => c[k] + ' ' + (c[k] === 1 ? un[k][0] : un[k][1]));
  return partes.slice(0, -1).join(', ') + ' e ' + partes[partes.length - 1];
}

if (typeof module !== 'undefined' && module.exports) module.exports = { diarioMontar, diarioConferir, diarioJuntar, diarioFraseContagem, DIARIO_LISTAS };

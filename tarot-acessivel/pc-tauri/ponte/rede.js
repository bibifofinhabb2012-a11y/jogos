// Pedidos pela internet (atualização, Mercado Pago, Gemini), feitos pelo Rust: a página não pode por causa do CORS.
// Mesma forma do pc/ponte/rede.js do Electron: pedir(url, op) → { cod, corpo }.
const { assinc } = require('./canal');
let n = 0;
const andares = {};
window.__pcProgresso = (id, feito, total) => { const f = andares[id]; if (f) try { f(feito, total); } catch (e) { /* nada */ } };
module.exports = async function pedir(url, op = {}) {
  const id = ++n;
  if (op.andar) andares[id] = op.andar;
  try {
    const corpo = op.corpo === undefined || op.corpo === null ? null : typeof op.corpo === 'string' ? op.corpo : JSON.stringify(op.corpo);
    const cab = Object.assign({ 'User-Agent': op.agente || 'Anima' }, op.cabecalhos || {});
    if (corpo !== null && !Object.keys(cab).some((k) => k.toLowerCase() === 'content-type')) cab['Content-Type'] = 'application/json; charset=utf-8';
    return await assinc('rede', { id, url, metodo: op.metodo || (corpo !== null ? 'POST' : 'GET'), cab, corpo, arquivo: op.arquivo || '', espera: op.espera || 60000 });
  } finally { delete andares[id]; }
};

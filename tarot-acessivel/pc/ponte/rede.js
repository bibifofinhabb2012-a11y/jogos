// Pedidos pela internet do Ânima para Windows (versão Electron): atualização e Mercado Pago.
// op: { metodo, corpo, cabecalhos, espera, arquivo (baixa para este arquivo), andar(feito, total), agente }.
// Resolve com { cod, corpo }. A versão Tauri troca este arquivo por pc-tauri/ponte/rede.js.
const https = require('https'), fs = require('fs');

function pedir(url, op = {}) {
  return new Promise((ok, nao) => {
    const u = new URL(url);
    const corpo = op.corpo === undefined || op.corpo === null ? null : Buffer.from(typeof op.corpo === 'string' ? op.corpo : JSON.stringify(op.corpo));
    const cab = Object.assign({ 'User-Agent': op.agente || 'Anima' }, op.cabecalhos || {});
    if (corpo) { cab['Content-Type'] = cab['Content-Type'] || 'application/json; charset=utf-8'; cab['Content-Length'] = corpo.length; }
    const r = https.request({ hostname: u.hostname, path: u.pathname + u.search, method: op.metodo || (corpo ? 'POST' : 'GET'), headers: cab, timeout: op.espera || 60000 }, (res) => {
      if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location && (op.redirecoes || 0) < 5) {
        res.resume();
        pedir(new URL(res.headers.location, url).toString(), Object.assign({}, op, { redirecoes: (op.redirecoes || 0) + 1 })).then(ok, nao);
        return;
      }
      if (op.arquivo && res.statusCode < 400) {
        const total = +res.headers['content-length'] || 0;
        let feito = 0;
        const out = fs.createWriteStream(op.arquivo);
        res.on('data', (d) => { feito += d.length; if (op.andar) op.andar(feito, total); });
        res.pipe(out);
        out.on('finish', () => ok({ cod: res.statusCode, corpo: '' }));
        out.on('error', nao);
        return;
      }
      const partes = [];
      res.on('data', (d) => partes.push(d));
      res.on('end', () => ok({ cod: res.statusCode, corpo: Buffer.concat(partes).toString('utf8') }));
    });
    r.on('timeout', () => r.destroy(new Error('tempo esgotado')));
    r.on('error', (e) => nao(/ENOTFOUND|EAI_AGAIN|ENETUNREACH/.test(e.code || e.message) ? new Error('sem internet') : e));
    if (corpo) r.write(corpo);
    r.end();
  });
}
module.exports = pedir;

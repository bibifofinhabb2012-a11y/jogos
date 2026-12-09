// O caminho entre a página e o Rust (src-tauri/src/ops.rs): POST em http://anima.localhost/__op/NOME.
// Corpo: 4 bytes com o tamanho do JSON dos argumentos, o JSON e, depois, os bytes (arquivo, imagem...).
// sinc() usa XMLHttpRequest síncrono, porque o window.Android da página responde na hora, como a Ponte.java.
const cod = new TextEncoder(), decod = new TextDecoder();
const url = (op) => location.origin + '/__op/' + op;
function corpoDe(a, dados) {
  const j = cod.encode(JSON.stringify(a === undefined ? null : a));
  let b = dados == null ? null : typeof dados === 'string' ? cod.encode(dados) : dados instanceof Uint8Array ? dados : new Uint8Array(dados);
  const t = new Uint8Array(4 + j.length + (b ? b.length : 0));
  new DataView(t.buffer).setUint32(0, j.length, true);
  t.set(j, 4);
  if (b) t.set(b, 4 + j.length);
  return t;
}
function erro(texto) {
  const i = texto.indexOf('|');
  const e = new Error(i >= 0 ? texto.slice(i + 1) : texto);
  if (i >= 0) e.code = texto.slice(0, i);
  return e;
}
function bytesDe(t) { const b = new Uint8Array(t.length); for (let i = 0; i < t.length; i++) b[i] = t.charCodeAt(i) & 0xff; return b; }
/** Chama o Rust e espera. binario: devolve os bytes; senão, o JSON da resposta. */
function sinc(op, a, dados, binario) {
  const x = new XMLHttpRequest();
  x.open('POST', url(op), false);
  x.overrideMimeType('text/plain; charset=x-user-defined');
  x.send(corpoDe(a, dados));
  const b = bytesDe(x.responseText || '');
  if (x.status !== 200) throw erro(x.status ? decod.decode(b) : 'EIO|o Ânima não respondeu');
  return binario ? b : JSON.parse(decod.decode(b) || 'null');
}
async function assinc(op, a, dados) {
  const r = await fetch(url(op), { method: 'POST', body: corpoDe(a, dados) });
  const b = new Uint8Array(await r.arrayBuffer());
  if (!r.ok) throw erro(decod.decode(b));
  return JSON.parse(decod.decode(b) || 'null');
}
module.exports = { sinc, assinc };

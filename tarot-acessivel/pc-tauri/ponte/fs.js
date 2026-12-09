// As funções de arquivo do Node que a ponte usa, feitas pelo Rust (ops.rs). Caminhos com barras normais.
const { sinc } = require('./canal');
const B = (u8) => Buffer.from(u8.buffer, u8.byteOffset, u8.byteLength);
const dadosDe = (d) => (typeof d === 'string' ? d : d instanceof Uint8Array ? d : Buffer.from(d));
const encDe = (o) => (typeof o === 'string' ? o : o && o.encoding);
function stat(p) {
  const s = sinc('info', { p });
  return { size: s.size, mtimeMs: s.mtimeMs, mtime: new Date(s.mtimeMs), isFile: () => s.file, isDirectory: () => s.dir };
}
module.exports = {
  readFileSync(p, o) { const b = B(sinc('ler', { p }, null, true)); const e = encDe(o); return e ? b.toString(e) : b; },
  writeFileSync(p, d) { sinc('gravar', { p }, dadosDe(d)); },
  appendFileSync(p, d) { sinc('gravar', { p, juntar: true }, dadosDe(d)); },
  readdirSync(p, o) {
    const l = sinc('listar', { p });
    return o && o.withFileTypes ? l.map(([name, dir]) => ({ name, isDirectory: () => dir, isFile: () => !dir })) : l.map((x) => x[0]);
  },
  mkdirSync(p) { sinc('criar', { p }); },
  renameSync(a, b) { sinc('mover', { a, b }); },
  copyFileSync(a, b) { sinc('copiar', { a, b }); },
  statSync: stat,
  existsSync(p) { try { return sinc('existe', { p }); } catch (e) { return false; } },
  unlinkSync(p) { sinc('apagarArq', { p }); },
  rmSync(p) { sinc('apagar', { p }); },
  utimesSync(p, a, m) { sinc('datas', { p, m: +m }); },
  openSync(p, modo) { return sinc('abrir', { p, modo: modo || 'r' }); },
  readSync(fd, buf, off, n, pos) { const b = sinc('lerfd', { fd, n, pos: pos == null ? -1 : pos }, null, true); buf.set(b, off || 0); return b.length; },
  writeSync(fd, d) { return sinc('gravarfd', { fd }, dadosDe(d)); },
  closeSync(fd) { sinc('fechar', { fd }); }
};

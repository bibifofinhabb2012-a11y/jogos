// O pedaço do adm-zip que a ponte usa, com o zip feito pelo Rust (sem pôr o arquivo inteiro na memória da página).
const { sinc } = require('./canal');
const nomeDe = (f) => f.split(/[\\/]/).pop();
class AdmZip {
  constructor(arq) { this.arq = arq || ''; this.itens = []; }
  addLocalFile(f, pasta) { this.itens.push({ n: (pasta ? pasta.replace(/\/*$/, '/') : '') + nomeDe(f), f }); }
  addFile(n, dados) { this.itens.push({ n, b: Buffer.from(dados).toString('base64') }); }
  writeZip(arq) { sinc('zipGravar', { arq: arq || this.arq, itens: this.itens }); }
  getEntries() {
    const arq = this.arq;
    return sinc('zipListar', { arq }).map(([n, dir]) => ({ entryName: n, isDirectory: dir, getData: () => { const b = sinc('zipLer', { arq, n }, null, true); return Buffer.from(b.buffer, b.byteOffset, b.byteLength); } }));
  }
}
module.exports = AdmZip;

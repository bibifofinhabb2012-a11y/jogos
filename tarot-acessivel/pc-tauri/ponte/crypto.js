// crypto.createHash('sha256' | 'sha1').update(dados).digest('hex'), contado pelo Rust.
const { sinc } = require('./canal');
module.exports = {
  createHash(alg) {
    const partes = [];
    return {
      update(d) { partes.push(typeof d === 'string' ? Buffer.from(d, 'utf8') : d); return this; },
      digest() { return sinc('hash', { alg }, Buffer.concat(partes)); }
    };
  }
};

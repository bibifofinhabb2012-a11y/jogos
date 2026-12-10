// Roda no fluxo do GitHub (Windows): baixa de verdade um pacote do sherpa-onnx e o Phonon 31m, e abre.
'use strict';
const fs = require('fs');
const os = require('os');
const path = require('path');
const { baixarArquivo, extrairBz2 } = require('./baixar');
const catalogo = require('./catalogo');

(async () => {
  const d = fs.mkdtempSync(path.join(os.tmpdir(), 'orfeu-'));
  const m = catalogo.achar('piper-edresson');
  const arq = path.join(d, 'p.tar.bz2');
  let t = Date.now();
  await baixarArquivo(m.pacote, arq, null, () => {});
  console.log('Piper baixado:', fs.statSync(arq).size, 'bytes em', Date.now() - t, 'ms');
  t = Date.now();
  const como = await extrairBz2(arq, path.join(d, 'x'));
  const onnx = path.join(d, 'x', m.pasta, 'pt_BR-edresson-low.onnx');
  if (!fs.existsSync(onnx)) throw new Error('o pacote não abriu direito');
  console.log('Piper aberto com', como, 'em', Date.now() - t, 'ms');
  // o caminho em JavaScript também, só para saber se ele funciona no Windows
  try {
    const bz2 = require('unbzip2-stream'), tar = require('tar'), { pipeline } = require('stream/promises');
    fs.mkdirSync(path.join(d, 'js'));
    await pipeline(fs.createReadStream(arq, { highWaterMark: 1 << 20 }), bz2(), tar.x({ cwd: path.join(d, 'js') }));
    console.log('JavaScript também abre');
  } catch (e) { console.log('::warning::o caminho em JavaScript falhou no Windows: ' + e.message); }
  const p = catalogo.achar('phonon31');
  for (const f of p.arquivosHf) {
    await baixarArquivo('https://huggingface.co/' + p.repoHf + '/resolve/main/' + f, path.join(d, 'phonon', f), {}, () => {});
    console.log('Phonon', f, fs.statSync(path.join(d, 'phonon', f)).size, 'bytes');
  }
  if (fs.existsSync('ptts_ffi.dll')) {
    const koffi = require('koffi');
    const lib = koffi.load(path.resolve('ptts_ffi.dll'));
    const novo = lib.func('void *ptts_new(const char *dir, uint32_t unit, const char *lang)');
    const erro = lib.func('const char *ptts_last_error(void *h)');
    const h = novo(path.join(d, 'phonon'), 0, 'en');
    if (!h) throw new Error('o Phonon não carregou: ' + erro(null));
    koffi.struct('PttsResult', { frames: 'uint32', samples: 'size_t', ttfa_ms: 'double', total_ms: 'double' });
    koffi.proto('bool PttsFrameFn(const float *pcm, size_t n, void *user)');
    const falar = lib.func('bool ptts_speak(void *h, const char *text, PttsFrameFn *cb, void *user, _Out_ PttsResult *out)');
    let n = 0;
    const res = {};
    const ok = falar(h, 'Hello from Orfeu.', (pcm, k) => { n += Number(k); return true; }, null, res);
    console.log('Phonon falou:', ok, n, 'amostras');
    if (!ok || n < 1000) throw new Error('o Phonon não gerou som');
  }
  fs.rmSync(d, { recursive: true, force: true });
  console.log('tudo certo');
})().catch((e) => { console.error('::error::' + e.message); process.exit(1); });

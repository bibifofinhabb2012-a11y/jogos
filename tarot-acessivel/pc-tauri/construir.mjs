// Junta a ponte num arquivo só (gerado/ponte.js), que o Rust põe na página como script de início.
// Também copia a página (../web) e o leitor de PDF para src-tauri/recursos, que entram no instalador.
import * as esbuild from 'esbuild';
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
const aqui = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1'));
const req = createRequire(import.meta.url);
const ponte = (n) => path.join(aqui, 'ponte', n);
const trocar = {
  name: 'trocar',
  setup(b) {
    const mapa = { electron: 'electron.js', fs: 'fs.js', crypto: 'crypto.js', 'adm-zip': 'zip.js', './rede': 'rede.js', path: req.resolve('path-browserify') };
    b.onResolve({ filter: /^(electron|fs|crypto|adm-zip|path|\.\/rede)$/ }, (a) => ({ path: path.isAbsolute(mapa[a.path]) ? mapa[a.path] : ponte(mapa[a.path]) }));
  }
};
await esbuild.build({
  entryPoints: [ponte('entrada.js')], bundle: true, format: 'iife', platform: 'browser', target: 'chrome110',
  outfile: path.join(aqui, 'gerado', 'ponte.js'), plugins: [trocar], inject: [ponte('buffer-global.js')], logLevel: 'warning', charset: 'utf8'
});
const rec = path.join(aqui, 'src-tauri', 'recursos');
fs.rmSync(rec, { recursive: true, force: true });
fs.cpSync(path.join(aqui, '..', 'web'), path.join(rec, 'web'), { recursive: true });
const pdf = path.join(path.dirname(req.resolve('pdfjs-dist/package.json')), 'build');
fs.mkdirSync(path.join(rec, 'pdfjs'), { recursive: true });
for (const f of ['pdf.min.mjs', 'pdf.worker.min.mjs']) fs.copyFileSync(path.join(pdf, f), path.join(rec, 'pdfjs', f));
const dll = path.join(aqui, 'nvdaControllerClient.dll');
if (fs.existsSync(dll)) fs.copyFileSync(dll, path.join(rec, 'nvdaControllerClient.dll'));
else fs.writeFileSync(path.join(rec, 'sem-nvda.txt'), 'nvdaControllerClient.dll não veio nesta compilação');
console.log('ponte e recursos prontos');

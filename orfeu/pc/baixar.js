// Baixar e abrir os motores. Sem nada do Electron, para o fluxo do GitHub testar num Windows de verdade
// (teste-baixar.js). Confere o tamanho de cada arquivo e retoma de onde parou; abre o .tar.bz2 com o
// tar do próprio Windows (tem bzip2) e, se ele faltar, em JavaScript.
'use strict';
const fs = require('fs');
const path = require('path');
const { Readable, Transform } = require('stream');
const { pipeline } = require('stream/promises');
const { spawn } = require('child_process');

async function baixarArquivo(url, destino, cabecalhos, aoPct) {
  fs.mkdirSync(path.dirname(destino), { recursive: true });
  const parte = destino + '.parte';
  let ultimoErro = null;
  for (let tentativa = 1; tentativa <= 4; tentativa++) {
    let ja = fs.existsSync(parte) ? fs.statSync(parte).size : 0;
    try {
      const cab = Object.assign({}, cabecalhos || {});
      if (ja > 0) cab.Range = 'bytes=' + ja + '-';
      const r = await fetch(url, { headers: cab, redirect: 'follow' });
      if (r.status === 401 || r.status === 403) throw new Error('acesso recusado (' + r.status + '): confira o código do Hugging Face em Chaves e se aceitou os termos do modelo na página dele');
      if (r.status === 404) throw new Error('arquivo não encontrado no servidor (404)');
      if (r.status === 416) { ja = 0; fs.rmSync(parte, { force: true }); continue; }
      if (!r.ok) throw new Error('o servidor respondeu ' + r.status);
      if (r.status === 200 && ja > 0) { ja = 0; fs.rmSync(parte, { force: true }); } // não aceitou retomar
      const resto = Number(r.headers.get('content-length')) || 0;
      const total = resto ? ja + resto : 0;
      let feito = ja, ultimo = -1;
      // cada pedaço é copiado antes de gravar: no Electron, o fetch reaproveita a memória do pedaço
      // enquanto a gravação ainda espera, e o arquivo saía com trechos trocados (crc32 do bzip2 errado)
      const copia = new Transform({
        transform(b, cod, cb) {
          feito += b.length;
          const p = total ? Math.floor(feito * 100 / total) : -1;
          if (p !== ultimo) { ultimo = p; aoPct(p); }
          cb(null, Buffer.from(b));
        },
      });
      await pipeline(Readable.fromWeb(r.body), copia, fs.createWriteStream(parte, { flags: ja > 0 ? 'a' : 'w' }));
      const tam = fs.statSync(parte).size;
      if (total && tam !== total) throw new Error('o download veio incompleto (' + tam + ' de ' + total + ' bytes)');
      fs.renameSync(parte, destino);
      return;
    } catch (e) {
      ultimoErro = e;
      if (/acesso recusado|não encontrado/.test(e.message)) throw e;
      await new Promise((ok) => setTimeout(ok, 1500 * tentativa));
    }
  }
  throw new Error('não consegui baixar depois de 4 tentativas: ' + (ultimoErro && ultimoErro.message));
}

function tarDoWindows() {
  if (process.platform !== 'win32') return null;
  const t = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe');
  return fs.existsSync(t) ? t : null;
}

function rodar(exe, args) {
  return new Promise((ok, erro) => {
    const p = spawn(exe, args, { windowsHide: true });
    let saida = '';
    p.stderr.on('data', (d) => { saida += d; });
    p.on('error', erro);
    p.on('exit', (c) => (c === 0 ? ok() : erro(new Error('tar terminou com ' + c + ': ' + saida.trim().slice(0, 300)))));
  });
}

async function extrairBz2(arquivo, destino) {
  fs.mkdirSync(destino, { recursive: true });
  const t = tarDoWindows();
  if (t) {
    try { await rodar(t, ['-xjf', arquivo, '-C', destino]); return 'tar do Windows'; }
    catch (e) { fs.rmSync(destino, { recursive: true, force: true }); fs.mkdirSync(destino, { recursive: true }); }
  }
  const bz2 = require('unbzip2-stream');
  const tar = require('tar');
  await pipeline(fs.createReadStream(arquivo, { highWaterMark: 1 << 20 }), bz2(), tar.x({ cwd: destino, strict: false, filter: (p, e) => e.type === 'File' || e.type === 'Directory' }));
  return 'JavaScript';
}

module.exports = { baixarArquivo, extrairBz2 };

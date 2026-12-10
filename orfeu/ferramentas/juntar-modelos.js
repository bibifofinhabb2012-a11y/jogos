// Baixa todos os motores do catálogo já abertos, para irem dentro do Orfeu completo (APK e instalador).
// Uso: node juntar-modelos.js <pasta de saída>
// Os Phonon de 40m só entram se houver HF_TOKEN (segredo do repositório): pedem conta no Hugging Face.
// Cada motor fica em <saída>/<id>/ como fica depois de baixado pelo app, com .pronto;
// <saída>/indice.json lista os arquivos de cada um (o Android copia por ele, porque os assets não listam bem).
'use strict';
const fs = require('fs');
const path = require('path');
const { execFileSync } = require('child_process');
const { Readable } = require('stream');
const { pipeline } = require('stream/promises');
const catalogo = require('../pc/catalogo');

const SAIDA = path.resolve(process.argv[2] || 'modelos');
const TOKEN = process.env.HF_TOKEN || '';

async function baixar(url, destino, cab) {
  for (let t = 1; t <= 4; t++) {
    try {
      const r = await fetch(url, { headers: cab || {}, redirect: 'follow' });
      if (!r.ok) throw new Error('resposta ' + r.status);
      await pipeline(Readable.fromWeb(r.body), fs.createWriteStream(destino));
      const total = Number(r.headers.get('content-length') || 0);
      if (total && fs.statSync(destino).size !== total) throw new Error('veio incompleto');
      return;
    } catch (e) {
      console.log(`  tentativa ${t}: ${e.message}`);
      if (t === 4) throw e;
      await new Promise((ok) => setTimeout(ok, 3000 * t));
    }
  }
}

function arquivos(d, base = '') {
  const l = [];
  for (const e of fs.readdirSync(d, { withFileTypes: true })) {
    const r = base ? base + '/' + e.name : e.name;
    if (e.isDirectory()) l.push(...arquivos(path.join(d, e.name), r)); else l.push(r);
  }
  return l;
}

(async () => {
  fs.mkdirSync(SAIDA, { recursive: true });
  const tmp = path.join(SAIDA, '..', 'modelos-tmp');
  const indice = {};
  for (const m of catalogo.TODOS) {
    if (process.env.SO && !process.env.SO.split(',').includes(m.id)) continue; // para testar com um só
    if (m.precisaToken && !TOKEN) { console.log(`${m.id}: fica de fora (falta HF_TOKEN)`); continue; }
    const d = path.join(SAIDA, m.id);
    console.log(`${m.id}: baixando`);
    fs.rmSync(d, { recursive: true, force: true });
    fs.rmSync(tmp, { recursive: true, force: true });
    fs.mkdirSync(tmp, { recursive: true });
    try {
      if (m.pacote) {
        const pac = path.join(tmp, 'p.tar.bz2');
        await baixar(m.pacote, pac);
        execFileSync(process.platform === 'win32' ? path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'tar.exe') : 'tar', ['-xjf', pac, '-C', tmp]);
        fs.renameSync(path.join(tmp, m.pasta), d);
        if (m.extra) await baixar(m.extra, path.join(d, path.basename(m.extra)));
      } else {
        fs.mkdirSync(path.join(d, 'voices'), { recursive: true });
        const cab = TOKEN ? { Authorization: 'Bearer ' + TOKEN } : {};
        for (const f of m.arquivosHf) await baixar(`https://huggingface.co/${m.repoHf}/resolve/main/${f}`, path.join(d, f), cab);
      }
    } catch (e) {
      // um motor que não baixa não derruba o pacote: só fica de fora
      console.log(`::warning::${m.id} ficou de fora do Orfeu completo: ${e.message}`);
      fs.rmSync(d, { recursive: true, force: true });
      continue;
    }
    indice[m.id] = arquivos(d);
    fs.writeFileSync(path.join(d, '.pronto'), 'embutido');
    const mb = indice[m.id].reduce((t, f) => t + fs.statSync(path.join(d, f)).size, 0) / 1048576;
    console.log(`${m.id}: ${indice[m.id].length} arquivos, ${mb.toFixed(0)} MB`);
  }
  fs.rmSync(tmp, { recursive: true, force: true });
  fs.writeFileSync(path.join(SAIDA, 'indice.json'), JSON.stringify(indice));
  console.log('Motores dentro: ' + Object.keys(indice).join(', '));
})().catch((e) => { console.error(e); process.exit(1); });

// I Ching (Ânima), experimental: textos do próprio aparelho. A pessoa escolhe o zip do I Ching-VOX que já tem; o app lê
// e guarda só neste celular (IndexedDB, fora da cópia de segurança e da sincronização). Nenhum texto vem no app.
// Nada disso entra em r.partes: não é guardado nas consultas nem enviado a ninguém. Carregado depois de iching.js.
'use strict';

let icLivro = null; // { 1: { j: [parágrafos], i: [...], l: { '1': [...], 'T': [...] } } }
const IC_FONTE = 'Do seu arquivo: tradução de Alayde Mutzenbecher e Gustavo Corrêa Pinto, Editora Pensamento.';

function icBanco(modo, faz) {
  return new Promise((ok, erro) => {
    const abrir = indexedDB.open('anima.iching', 1);
    abrir.onupgradeneeded = () => abrir.result.createObjectStore('livro');
    abrir.onerror = () => erro(abrir.error);
    abrir.onsuccess = () => {
      const t = abrir.result.transaction('livro', modo), pedido = faz(t.objectStore('livro'));
      t.oncomplete = () => { abrir.result.close(); ok(pedido.result); };
      t.onerror = () => erro(t.error);
    };
  });
}

/** Lê o zip: devolve { NOME.TXT: texto } só dos ICH1 a ICH64. */
async function icLerZip(buf) {
  const v = new DataView(buf), u = new Uint8Array(buf), saida = {};
  let fim = u.length - 22;
  while (fim >= 0 && v.getUint32(fim, true) !== 0x06054b50) fim--;
  if (fim < 0) throw new Error('não é um arquivo zip');
  let p = v.getUint32(fim + 16, true);
  for (let n = v.getUint16(fim + 10, true); n > 0; n--) {
    const metodo = v.getUint16(p + 10, true), tam = v.getUint32(p + 20, true), nl = v.getUint16(p + 28, true);
    const local = v.getUint32(p + 42, true), nome = new TextDecoder().decode(u.subarray(p + 46, p + 46 + nl));
    p += 46 + nl + v.getUint16(p + 30, true) + v.getUint16(p + 32, true);
    const m = /(?:^|[\/\\])ICH([1-9]\d?)\.TXT$/i.exec(nome);
    if (!m || Number(m[1]) > 64) continue;
    const ini = local + 30 + v.getUint16(local + 26, true) + v.getUint16(local + 28, true);
    let dados = u.subarray(ini, ini + tam);
    if (metodo === 8) dados = new Uint8Array(await new Response(new Blob([dados]).stream().pipeThrough(new DecompressionStream('deflate-raw'))).arrayBuffer());
    else if (metodo !== 0) throw new Error('compactação que não conheço');
    saida[Number(m[1])] = new TextDecoder('windows-1252').decode(dados);
  }
  return saida;
}

/** Parágrafos prontos para ouvir: sem quebras no meio, sem as notas de rodapé. */
function icParagrafosDe(t) {
  return t.split(/\n\s*\n/).map((p) => p.trim().replace(/-\n\s*/g, '-').replace(/\s+/g, ' '))
    .filter((p) => p && !/^(Nota\s*)?\[\d+\]/.test(p)).map((p) => p.replace(/\s*\[\d+\]/g, ''));
}
function icInterpretar(texto) {
  const t = texto.replace(/\r/g, '');
  const trecho = (de, ate) => { const a = t.indexOf(de), b = ate ? t.indexOf(ate, a) : t.length; return a < 0 ? [] : icParagrafosDe(t.slice(a + de.length, b < 0 ? t.length : b)); };
  const h = { j: trecho('*JULGAMENTO', '*IMAGEM'), i: trecho('*IMAGEM', '*LINHAS'), l: {} };
  for (const m of t.matchAll(/^\*([1-6T])-\d+[^\n]*\n([\s\S]*?)(?=^\*|(?![\s\S]))/gm)) h.l[m[1]] = icParagrafosDe(m[2]);
  return h;
}

/** O começo do trecho é o verso; o resto é a explicação. */
function icVerso(ps, comExplicacao) {
  if (comExplicacao || !ps.length) return ps;
  return ps.slice(0, /significa:$/.test(ps[0]) ? 2 : 1);
}
function icDoLivro(qual, r, comExplicacao) {
  const situ = (n) => {
    const h = icLivro[n];
    return ['Julgamento, hexagrama ' + n + '.', ...icVerso(h.j, comExplicacao), 'Imagem.', ...icVerso(h.i, comExplicacao)];
  };
  if (qual === 'sit') return situ(r.h[0]);
  if (qual === 'rumo') return r.novo ? situ(r.novo[0]) : r.rumo;
  if (!r.mudam.length) return r.cons;
  const l = icLivro[r.h[0]].l;
  const quais = r.mudam.length === 6 && l.T ? ['T'] : r.mudam.map(String);
  return quais.flatMap((n) => icVerso(l[n] || [], comExplicacao));
}

function icEstadoLivro() {
  $('ic-livro-caixa').hidden = !icEmPartes();
  $('ic-livro-botoes').hidden = !icLivro;
  $('ic-livro-apagar').hidden = !icLivro;
  $('ic-livro-escolher').textContent = icLivro ? 'Trocar o zip do meu I Ching-VOX' : 'Carregar o zip do meu I Ching-VOX';
}
async function icGuardarLivro(arquivo) {
  try {
    const textos = await icLerZip(await arquivo.arrayBuffer()), livro = {};
    for (let n = 1; n <= 64; n++) {
      if (!textos[n]) throw new Error('falta o arquivo ICH' + n + '.TXT');
      livro[n] = icInterpretar(textos[n]);
      if (!livro[n].j.length || !livro[n].i.length) throw new Error('o arquivo ICH' + n + '.TXT veio sem Julgamento ou Imagem');
    }
    await icBanco('readwrite', (s) => s.put(livro, 'vox'));
    icLivro = livro; icEstadoLivro();
    falar('Pronto: os 64 hexagramas ficaram guardados só neste aparelho.', true);
  } catch (e) { falar('Não carreguei: ' + e.message + '. Nada mudou.', true); }
}
function icOuvirLivro(qual) {
  const linhas = icSoLeitura ? icSoLeitura.linhas : icLinhas;
  if (!icLivro || linhas.length < 6) return;
  const textos = icDoLivro(qual, icResultado(linhas), $('ic-livro-explica').checked).concat(IC_FONTE);
  icParagrafos($('ic-parte-texto'), textos);
  falar(textos.join(' '));
}

$('ic-livro-escolher').onclick = () => { falar('Escolha o arquivo zip do I Ching-VOX.'); $('ic-livro-arquivo').click(); };
$('ic-livro-arquivo').onchange = () => { const f = $('ic-livro-arquivo').files[0]; $('ic-livro-arquivo').value = ''; if (f) icGuardarLivro(f); };
$('ic-livro-apagar').onclick = async () => {
  if (!(await perguntar('Apagar os textos do I Ching-VOX deste aparelho?', { sim: 'Apagar' }))) return;
  await icBanco('readwrite', (s) => s.delete('vox'));
  icLivro = null; $('ic-parte-texto').innerHTML = ''; icEstadoLivro(); falar('Apaguei os textos.');
};
$('ic-l-sit').onclick = () => icOuvirLivro('sit');
$('ic-l-cons').onclick = () => icOuvirLivro('cons');
$('ic-l-rumo').onclick = () => icOuvirLivro('rumo');
$('ic-modo-partes').addEventListener('change', icEstadoLivro);
icBanco('readonly', (s) => s.get('vox')).then((l) => { icLivro = l || null; icEstadoLivro(); }).catch(icEstadoLivro);

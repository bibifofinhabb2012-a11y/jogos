// FFmpeg e FFprobe: informações dos arquivos, quadros, miniaturas e conversões.
const { spawn, spawnSync } = require('child_process');
const fs = require('fs'), path = require('path');

let FFMPEG = 'ffmpeg', FFPROBE = 'ffprobe', TEMP = '';
function configurar(c) { FFMPEG = c.ffmpeg; FFPROBE = c.ffprobe; TEMP = c.temp; fs.mkdirSync(TEMP, { recursive: true }); }
const opcoesSpawn = { windowsHide: true };

/** Caminho do disco a partir do que a página guarda (caminho ou file://). */
function caminho(uri) {
  if (!uri) return '';
  if (uri.startsWith('file://')) { try { return require('url').fileURLToPath(uri); } catch (e) { return decodeURIComponent(uri.slice(7)); } }
  return uri;
}

function sonda(arq) {
  const r = spawnSync(FFPROBE, ['-v', 'error', '-print_format', 'json', '-show_format', '-show_streams', caminho(arq)], Object.assign({ encoding: 'utf8', maxBuffer: 8 << 20 }, opcoesSpawn));
  if (r.error) throw new Error('não achei o FFprobe: ' + r.error.message);
  if (r.status !== 0) throw new Error((r.stderr || 'arquivo ilegível').trim().split('\n').pop());
  return JSON.parse(r.stdout);
}
function giroDe(s) {
  let g = 0;
  if (s.tags && s.tags.rotate) g = +s.tags.rotate;
  for (const d of s.side_data_list || []) if (d.rotation !== undefined) g = -d.rotation;
  return ((Math.round(g) % 360) + 360) % 360;
}
/** {duracao (ms), largura, altura (de pé, como aparece), temVideo, temAudio} — igual ao Midia.info do Android. */
function info(arq) {
  const j = sonda(arq);
  const v = (j.streams || []).find(s => s.codec_type === 'video' && !(s.disposition && s.disposition.attached_pic));
  const a = (j.streams || []).find(s => s.codec_type === 'audio');
  let w = v ? v.width : 0, h = v ? v.height : 0;
  if (v && (giroDe(v) === 90 || giroDe(v) === 270)) [w, h] = [h, w];
  let dur = parseFloat(j.format && j.format.duration);
  if (!isFinite(dur)) dur = parseFloat((v || a || {}).duration) || 0;
  return { duracao: Math.round(dur * 1000), largura: w || 0, altura: h || 0, temVideo: !!v && dur > 0.05, temAudio: !!a };
}
function duracao(arq) { try { return info(arq).duracao; } catch (e) { return 0; } }

/** Roda o FFmpeg. aoAndar(segundos) com o andamento. Devolve {codigo, erro}. */
function rodar(args, opcoes = {}) {
  return new Promise(ok => {
    const p = spawn(FFMPEG, ['-hide_banner', '-nostdin', '-y', ...(opcoes.andar ? ['-progress', 'pipe:1', '-nostats'] : []), ...args], opcoesSpawn);
    if (opcoes.guardar) opcoes.guardar(p);
    let erro = '', resto = '';
    p.stderr.on('data', d => { erro += d.toString(); if (erro.length > 20000) erro = erro.slice(-10000); });
    p.stdout.on('data', d => {
      if (!opcoes.andar) return;
      resto += d.toString();
      let i;
      while ((i = resto.indexOf('\n')) >= 0) {
        const l = resto.slice(0, i); resto = resto.slice(i + 1);
        const m = /^out_time_(?:us|ms)=(\d+)/.exec(l);
        if (m) opcoes.andar(+m[1] / 1e6);
      }
    });
    p.on('error', e => ok({ codigo: -1, erro: 'não consegui abrir o FFmpeg: ' + e.message }));
    p.on('close', c => ok({ codigo: c, erro: ultimaLinha(erro) }));
  });
}
function ultimaLinha(t) {
  const l = t.trim().split('\n').map(x => x.trim()).filter(x => x && !/^\s*(frame|size|video:|\[out)/.test(x));
  return l.slice(-3).join(' ');
}
/** Roda e junta a saída (imagens pequenas). */
function saida(args) {
  return new Promise((ok, nao) => {
    const p = spawn(FFMPEG, ['-hide_banner', '-nostdin', '-v', 'error', ...args], opcoesSpawn);
    const partes = []; let erro = '';
    p.stdout.on('data', d => partes.push(d));
    p.stderr.on('data', d => { erro += d; });
    p.on('error', e => nao(e));
    p.on('close', c => c === 0 && partes.length ? ok(Buffer.concat(partes)) : nao(new Error(ultimaLinha(erro) || 'sem imagem')));
  });
}

/** Um quadro (JPEG) no instante ms, com o lado maior até `lado`. */
function quadro(arq, ms, lado, qualidade) {
  const l = lado || 1024;
  return saida(['-ss', String(Math.max(0, ms) / 1000), '-i', caminho(arq), '-frames:v', '1',
    '-vf', `scale='min(${l},iw)':'min(${l},ih)':force_original_aspect_ratio=decrease`, '-q:v', String(qualidade || 4), '-f', 'image2pipe', '-vcodec', 'mjpeg', '-']);
}

const dataUrl = b => 'data:image/jpeg;base64,' + b.toString('base64');

/** Pasta de trabalho nova, dentro da temporária do programa. */
function pastaTemp(nome) {
  const p = path.join(TEMP, nome + '-' + Date.now() + '-' + Math.floor(Math.random() * 1e5));
  fs.mkdirSync(p, { recursive: true });
  return p;
}
function apagarPasta(p) { try { fs.rmSync(p, { recursive: true, force: true }); } catch (e) { /* nada */ } }

/** Nome de arquivo sem os caracteres que o Windows recusa, e que ainda não existe na pasta. */
function nomeLivre(pasta, base, ext) {
  base = String(base || 'video').replace(/[\\/:*?"<>|]/g, '-').trim() || 'video';
  let n = path.join(pasta, base + ext), k = 2;
  while (fs.existsSync(n)) n = path.join(pasta, base + ' (' + (k++) + ')' + ext);
  return n;
}

let versaoMaior = 0;
/** "-/filter_complex arquivo" no FFmpeg 7 em diante; "-filter_complex_script" antes. */
function opcaoGrafo() {
  if (!versaoMaior) {
    const r = spawnSync(FFMPEG, ['-version'], Object.assign({ encoding: 'utf8' }, opcoesSpawn));
    const m = /ffmpeg version n?(\d+)/.exec(r.stdout || '');
    versaoMaior = m ? +m[1] : 7;
  }
  return versaoMaior >= 7 ? '-/filter_complex' : '-filter_complex_script';
}

module.exports = { ffmpeg: () => FFMPEG, configurar, caminho, info, duracao, rodar, saida, quadro, dataUrl, pastaTemp, apagarPasta, nomeLivre, opcaoGrafo, sonda };

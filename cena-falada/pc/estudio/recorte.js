// Recorte da pessoa (troca de fundo) e máscaras no rosto, no computador, quadro a quadro, como o Fundo.java e o
// Mascara.java do celular. Quem acha a pessoa e o rosto é o MediaPipe do Google (o mesmo tipo de modelo do ML Kit),
// rodando aqui dentro, sem internet, na placa de vídeo quando dá.
// Cada clipe com fundo ou máscara vira um vídeo já processado (e, com vídeo de fundo, também a máscara da pessoa,
// para o vídeo de fundo aparecer atrás na exportação). Uma foto vira um PNG.
const fs = require('fs'), path = require('path'), { spawn } = require('child_process'), { pathToFileURL } = require('url');
const M = require('./midia');

const FPS = 30;
const par = n => Math.max(2, Math.round(n) & ~1);

// ---------- modelos ----------
let carregando = null, tarefas = null;
function pastaReal(p) { return p.replace(/app\.asar([\\/])/, 'app.asar.unpacked$1'); }
async function carregar() {
  if (tarefas) return tarefas;
  if (carregando) return carregando;
  carregando = (async () => {
    const V = require('@mediapipe/tasks-vision');
    const wasm = pastaReal(path.join(path.dirname(require.resolve('@mediapipe/tasks-vision')), 'wasm'));
    const fileset = await V.FilesetResolver.forVisionTasks(pathToFileURL(wasm).href);
    const modelos = pastaReal(path.join(__dirname, 'modelos'));
    const ler = n => new Uint8Array(fs.readFileSync(path.join(modelos, n)));
    const criar = async (Classe, modelo, extra) => {
      for (const delegate of ['GPU', 'CPU']) {
        try { return await Classe.createFromOptions(fileset, Object.assign({ baseOptions: { modelAssetBuffer: ler(modelo), delegate }, runningMode: 'VIDEO' }, extra)); }
        catch (e) { if (delegate === 'CPU') throw e; }
      }
    };
    const segmentador = await criar(V.ImageSegmenter, 'selfie_segmenter.tflite', { outputConfidenceMasks: true, outputCategoryMask: false });
    const rosto = await criar(V.FaceDetector, 'blaze_face_short_range.tflite', { minDetectionConfidence: 0.5 });
    tarefas = { segmentador, rosto, tempo: 0 };
    return tarefas;
  })();
  try { return await carregando; } finally { carregando = null; }
}

const canvas = (w, h) => { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; };
const ctx2d = c => c.getContext('2d', { willReadFrequently: true });

/** Imagem de um arquivo (foto do fundo), decodificada pelo navegador. */
async function abrirImagem(arq) {
  const b = fs.readFileSync(M.caminho(arq));
  return createImageBitmap(new Blob([b]));
}

/** Pinta `img` cobrindo w×h inteiro, cortando as sobras (como o Fundo.preencher). */
function cobrir(g, img, w, h) {
  const iw = img.width, ih = img.height;
  const f = Math.max(w / iw, h / ih), sw = w / f, sh = h / f;
  g.drawImage(img, (iw - sw) / 2, (ih - sh) / 2, sw, sh, 0, 0, w, h);
}

// ---------- o processador de quadros ----------
class Processador {
  /** fundo: 'nenhum' | 'desfocar' | 'imagem' | 'transparente'; imagemFundo: ImageBitmap (imagem ou cor); bicho, acessorio. */
  constructor(w, h, { fundo, imagemFundo, bicho, acessorio }) {
    this.w = w; this.h = h;
    this.fundo = fundo || 'nenhum';
    this.bicho = bicho || 'nenhuma'; this.acessorio = acessorio || 'nenhum';
    this.comFundo = this.fundo !== 'nenhum';
    this.comRosto = this.bicho !== 'nenhuma' || this.acessorio !== 'nenhum';
    this.quadro = canvas(w, h); this.gq = ctx2d(this.quadro);
    this.saida = canvas(w, h); this.gs = ctx2d(this.saida);
    this.pessoa = canvas(w, h); this.gp = ctx2d(this.pessoa);
    const f = 256 / Math.max(w, h);
    this.pequeno = canvas(Math.max(16, Math.round(w * f)), Math.max(16, Math.round(h * f))); this.gpq = ctx2d(this.pequeno);
    this.mascara = null; this.gm = null;
    const fr = Math.min(1, 480 / Math.max(w, h));
    this.det = canvas(Math.max(16, Math.round(w * fr)), Math.max(16, Math.round(h * fr))); this.gd = ctx2d(this.det);
    const fb = Math.max(4, Math.round(this.pequeno.width / 14)), fbh = Math.max(4, Math.round(this.pequeno.height / 14));
    this.borrao = canvas(fb, fbh); this.gb = ctx2d(this.borrao);
    if (this.fundo === 'imagem' && imagemFundo) { this.fundoPronto = canvas(w, h); cobrir(ctx2d(this.fundoPronto), imagemFundo, w, h); }
    this.rostos = []; this.semRosto = 0;
  }

  /** Processa um quadro RGBA (Uint8ClampedArray w*h*4). Devolve a imagem pronta (ImageData, com transparência no modo transparente). */
  async processar(rgba, t) {
    const T = await carregar();
    const { w, h } = this;
    this.gq.putImageData(new ImageData(rgba, w, h), 0, 0);
    const ts = (T.tempo += 1000 / FPS);
    const g = this.gs;
    g.globalCompositeOperation = 'source-over';
    g.clearRect(0, 0, w, h);
    if (this.comFundo) {
      // fundo novo
      if (this.fundo === 'desfocar') {
        this.gb.imageSmoothingEnabled = true; this.gb.imageSmoothingQuality = 'high';
        this.gb.drawImage(this.quadro, 0, 0, this.borrao.width, this.borrao.height);
        g.imageSmoothingEnabled = true; g.imageSmoothingQuality = 'high';
        g.drawImage(this.borrao, 0, 0, w, h);
      } else if (this.fundoPronto) g.drawImage(this.fundoPronto, 0, 0);
      // onde é pessoa (smoothstep 0,35 a 0,75, como no celular)
      this.gpq.drawImage(this.quadro, 0, 0, this.pequeno.width, this.pequeno.height);
      const r = T.segmentador.segmentForVideo(this.pequeno, ts);
      try {
        const ms = r.confidenceMasks || [];
        const m = ms.length > 1 ? ms[ms.length - 1] : ms[0];
        if (m) {
          const v = m.getAsFloat32Array(), mw = m.width, mh = m.height;
          if (!this.mascara || this.mascara.width !== mw || this.mascara.height !== mh) { this.mascara = canvas(mw, mh); this.gm = ctx2d(this.mascara); this.dadosM = this.gm.createImageData(mw, mh); }
          const d = this.dadosM.data;
          for (let i = 0, k = 0; i < v.length; i++, k += 4) {
            let x = (v[i] - 0.35) / 0.4; x = x < 0 ? 0 : x > 1 ? 1 : x;
            d[k] = d[k + 1] = d[k + 2] = 255; d[k + 3] = Math.round(255 * x * x * (3 - 2 * x));
          }
          this.gm.putImageData(this.dadosM, 0, 0);
        }
      } finally { if (r && r.close) r.close(); }
      const p = this.gp;
      p.globalCompositeOperation = 'source-over';
      p.clearRect(0, 0, w, h);
      p.drawImage(this.quadro, 0, 0);
      if (this.mascara) {
        p.globalCompositeOperation = 'destination-in';
        p.imageSmoothingEnabled = true; p.imageSmoothingQuality = 'high';
        p.drawImage(this.mascara, 0, 0, w, h);
        p.globalCompositeOperation = 'source-over';
      }
      g.drawImage(this.pessoa, 0, 0);
    } else g.drawImage(this.quadro, 0, 0);
    if (this.comRosto) this.desenharRostos(T, ts);
    return g.getImageData(0, 0, w, h);
  }

  desenharRostos(T, ts) {
    const { w, h } = this, dw = this.det.width, dh = this.det.height;
    this.gd.drawImage(this.quadro, 0, 0, dw, dh);
    const r = T.rosto.detectForVideo(this.det, ts);
    const novos = [];
    for (const d of (r && r.detections) || []) {
      const m = medir(d, w, h, w / dw);
      if (m) novos.push(this.suavizar(m));
    }
    if (!novos.length) { if (++this.semRosto > 6) this.rostos = []; }
    else { this.semRosto = 0; this.rostos = novos; }
    const g = this.gs;
    for (const [x, y, olhos, ang] of this.rostos) {
      g.save();
      g.translate(x, y); g.rotate(ang * Math.PI / 180); g.scale(olhos, olhos);
      desenharBicho(g, this.bicho);
      desenharAcessorio(g, this.acessorio);
      g.restore();
    }
  }

  /** Puxa para perto do rosto mais próximo do quadro anterior: a máscara não treme. */
  suavizar(r) {
    let perto = null, melhor = Infinity;
    for (const p of this.rostos) { const d = Math.hypot(p[0] - r[0], p[1] - r[1]); if (d < melhor) { melhor = d; perto = p; } }
    if (!perto || melhor > r[2] * 1.5) return r;
    const k = 0.55;
    let da = r[3] - perto[3];
    while (da > 180) da -= 360;
    while (da < -180) da += 360;
    return [perto[0] + (r[0] - perto[0]) * k, perto[1] + (r[1] - perto[1]) * k, perto[2] + (r[2] - perto[2]) * k, perto[3] + da * k];
  }
}

/** Centro entre os olhos, distância entre os olhos e inclinação (graus), no tamanho do quadro. */
function medir(d, w, h, esc) {
  const k = d.keypoints || [];
  if (k.length >= 2) {
    let a = { x: k[0].x * w, y: k[0].y * h }, b = { x: k[1].x * w, y: k[1].y * h };
    if (a.x > b.x) { const x = a; a = b; b = x; }
    const olhos = Math.hypot(b.x - a.x, b.y - a.y);
    if (olhos < 4) return null;
    return [(a.x + b.x) / 2, (a.y + b.y) / 2, olhos, Math.atan2(b.y - a.y, b.x - a.x) * 180 / Math.PI];
  }
  const c = d.boundingBox;
  if (!c || c.width * esc < 10) return null;
  return [(c.originX + c.width / 2) * esc, (c.originY + c.height * 0.4) * esc, c.width * esc * 0.4, 0];
}

// ---------- desenhos (em "olhos", iguais aos do Mascara.java) ----------
const rgb = (r, g, b, a) => (a === undefined ? `rgb(${r},${g},${b})` : `rgba(${r},${g},${b},${(a / 255).toFixed(3)})`);
function tinta(g, cor) { g.fillStyle = cor; }
function traco(g, cor, l) { g.strokeStyle = cor; g.lineWidth = l; g.lineCap = 'round'; g.lineJoin = 'round'; }
function triangulo(x1, y1, x2, y2, x3, y3) { const p = new Path2D(); p.moveTo(x1, y1); p.lineTo(x2, y2); p.lineTo(x3, y3); p.closePath(); return p; }
function oval(l, t, r, b) { const p = new Path2D(); p.ellipse((l + r) / 2, (t + b) / 2, (r - l) / 2, (b - t) / 2, 0, 0, Math.PI * 2); return p; }
function circulo(x, y, r) { const p = new Path2D(); p.arc(x, y, r, 0, Math.PI * 2); return p; }
function retRedondo(l, t, r, b, raio) { const p = new Path2D(); p.roundRect(l, t, r - l, b - t, raio); return p; }
function linha(g, x1, y1, x2, y2) { g.beginPath(); g.moveTo(x1, y1); g.lineTo(x2, y2); g.stroke(); }
const encher = (g, p, cor) => { g.fillStyle = cor; g.fill(p); };
const contornar = (g, p, cor, l) => { traco(g, cor, l); g.stroke(p); };

function desenharBicho(g, bicho) {
  switch (bicho) {
    case 'gato': {
      const pelo = rgb(232, 145, 58), rosa = rgb(247, 170, 190), contorno = rgb(90, 50, 20);
      for (const s of [-1, 1]) {
        const orelha = triangulo(s * 0.45, -1.55, s * 1.35, -1.25, s * 1.05, -2.55);
        encher(g, orelha, pelo); contornar(g, orelha, contorno, 0.06);
        encher(g, triangulo(s * 0.68, -1.55, s * 1.18, -1.38, s * 1.0, -2.2), rosa);
      }
      const nariz = triangulo(-0.2, 0.72, 0.2, 0.72, 0, 0.95);
      encher(g, nariz, rosa); contornar(g, nariz, contorno, 0.06);
      const boca = new Path2D();
      boca.moveTo(-0.25, 1.12); boca.quadraticCurveTo(-0.12, 1.22, 0, 0.98); boca.quadraticCurveTo(0.12, 1.22, 0.25, 1.12);
      contornar(g, boca, contorno, 0.06);
      traco(g, rgb(40, 30, 25), 0.045);
      for (const s of [-1, 1]) for (const k of [-1, 0, 1]) linha(g, s * 0.42, 0.95 + k * 0.08, s * 1.45, 0.85 + k * 0.22);
      break;
    }
    case 'urso': {
      const pelo = rgb(120, 78, 45), claro = rgb(205, 165, 120), escuro = rgb(40, 25, 15);
      for (const s of [-1, 1]) { encher(g, circulo(s * 1.05, -1.45, 0.5), pelo); encher(g, circulo(s * 1.05, -1.45, 0.27), claro); }
      encher(g, oval(-0.55, 0.55, 0.55, 1.45), claro);
      encher(g, oval(-0.25, 0.6, 0.25, 0.9), escuro);
      traco(g, rgb(40, 25, 15), 0.06);
      linha(g, 0, 0.9, 0, 1.15);
      const sorriso = new Path2D(); sorriso.moveTo(-0.22, 1.2); sorriso.quadraticCurveTo(0, 1.32, 0.22, 1.2);
      g.stroke(sorriso);
      break;
    }
    case 'cachorro': {
      const pelo = rgb(140, 90, 50), escuro = rgb(25, 20, 18), lingua = rgb(235, 95, 120);
      for (const s of [-1, 1]) {
        g.save();
        g.translate(s * 1.3, -1.3); g.rotate(s * 14 * Math.PI / 180); g.translate(-s * 1.3, 1.3);
        encher(g, oval(s * 1.3 - 0.32, -1.4, s * 1.3 + 0.32, 0.3), pelo);
        g.restore();
      }
      encher(g, oval(-0.27, 0.62, 0.27, 0.95), escuro);
      encher(g, oval(-0.13, 0.67, 0.0, 0.75), rgb(255, 255, 255, 150));
      const l = new Path2D();
      l.moveTo(-0.22, 1.15); l.lineTo(0.22, 1.15); l.lineTo(0.22, 1.45);
      l.quadraticCurveTo(0.22, 1.68, 0, 1.68); l.quadraticCurveTo(-0.22, 1.68, -0.22, 1.45); l.closePath();
      encher(g, l, lingua);
      traco(g, rgb(180, 50, 80), 0.04); linha(g, 0, 1.2, 0, 1.5);
      break;
    }
    default: break;
  }
}

function desenharAcessorio(g, acessorio) {
  switch (acessorio) {
    case 'papai-noel': {
      const t = new Path2D();
      t.moveTo(-1.25, -1.6);
      t.bezierCurveTo(-1.0, -2.9, 0.4, -3.3, 1.55, -2.5);
      t.bezierCurveTo(1.2, -2.35, 1.1, -2.0, 1.25, -1.6);
      t.closePath();
      encher(g, t, rgb(205, 30, 40)); contornar(g, t, rgb(140, 15, 25), 0.05);
      encher(g, retRedondo(-1.4, -1.8, 1.4, -1.25, 0.27), rgb(250, 250, 248));
      encher(g, circulo(1.6, -2.45, 0.3), rgb(250, 250, 248));
      break;
    }
    case 'coroa': {
      const p = new Path2D();
      p.moveTo(-1.0, -1.55); p.lineTo(-1.1, -2.55); p.lineTo(-0.55, -2.0); p.lineTo(0, -2.75);
      p.lineTo(0.55, -2.0); p.lineTo(1.1, -2.55); p.lineTo(1.0, -1.55); p.closePath();
      encher(g, p, rgb(240, 190, 40)); contornar(g, p, rgb(160, 110, 10), 0.06);
      encher(g, circulo(0, -1.85, 0.13), rgb(200, 20, 60));
      encher(g, circulo(-0.6, -1.8, 0.09), rgb(30, 120, 220));
      encher(g, circulo(0.6, -1.8, 0.09), rgb(30, 120, 220));
      break;
    }
    case 'oculos': {
      for (const s of [-1, 1]) {
        const r = retRedondo(s * 0.5 - 0.42, -0.27, s * 0.5 + 0.42, 0.3, 0.18);
        encher(g, r, rgb(15, 15, 20, 235)); contornar(g, r, rgb(10, 10, 10), 0.08);
        linha(g, s * 0.92, -0.15, s * 1.25, -0.2);
      }
      const ponte = new Path2D(); ponte.moveTo(-0.08, -0.12); ponte.quadraticCurveTo(0, -0.22, 0.08, -0.12);
      contornar(g, ponte, rgb(10, 10, 10), 0.08);
      traco(g, rgb(255, 255, 255, 120), 0.05);
      linha(g, -0.6, -0.18, -0.4, -0.12); linha(g, 0.4, -0.18, 0.6, -0.12);
      break;
    }
    case 'chifres': {
      traco(g, rgb(120, 75, 35), 0.16);
      for (const s of [-1, 1]) {
        const p = new Path2D(); p.moveTo(s * 0.7, -1.5); p.quadraticCurveTo(s * 0.9, -2.3, s * 1.4, -2.9);
        g.stroke(p);
        linha(g, s * 0.93, -2.25, s * 0.6, -2.75);
        linha(g, s * 1.2, -2.65, s * 1.65, -2.6);
      }
      encher(g, circulo(0, 0.85, 0.2), rgb(220, 20, 30));
      break;
    }
    default: break;
  }
}

// ---------- clipes inteiros ----------
const temRosto = ef => !!ef && ((ef.mascara && ef.mascara !== 'nenhuma') || (ef.acessorio && ef.acessorio !== 'nenhum'));
const tipoDoFundo = (p, c) => { const t = (p.fundo && p.fundo.tipo) || 'nenhum'; return (t !== 'nenhum' && c.fundo !== false) ? t : 'nenhum'; };
/** O clipe precisa do recorte ou das máscaras? */
function precisa(p, c) { return tipoDoFundo(p, c) !== 'nenhum' || temRosto(c.efeitos); }

/** Tamanho de trabalho do clipe: o tamanho de verdade (já de pé), sem passar do lado maior do vídeo pronto. */
function tamanhoDe(c, maxLado) {
  let w = c.largura || 0, h = c.altura || 0;
  if (!c.imagem) { try { const i = M.info(c.uri); w = i.largura || w; h = i.altura || h; } catch (e) { /* usa o do pedido */ } }
  if (!w || !h) { w = 1280; h = 720; }
  const f = Math.min(1, maxLado / Math.max(w, h));
  return [par(w * f), par(h * f)];
}

/**
 * Processa o clipe no computador. Devolve {video, mascara, imagem}: video = arquivo pronto (mp4, ou png numa foto),
 * mascara = vídeo cinza da pessoa (só com vídeo de fundo), imagem = true numa foto.
 * opcoes: {pasta, nome, maxLado, fundoImagem (arquivo da foto ou cor do fundo), andar(0..1), guardar(processo)}.
 */
async function processarClipe(p, c, o) {
  await carregar();
  const tipo = tipoDoFundo(p, c);
  const modo = tipo === 'desfocar' ? 'desfocar' : tipo === 'video' ? 'transparente' : (tipo === 'imagem' || tipo === 'cor') ? 'imagem' : 'nenhum';
  let imagemFundo = null;
  if (modo === 'imagem') {
    if (tipo === 'cor') { const cv = canvas(8, 8), g = cv.getContext('2d'); g.fillStyle = (p.fundo.cor || '#00a050'); g.fillRect(0, 0, 8, 8); imagemFundo = cv; }
    else if (p.fundo.arquivo) imagemFundo = await abrirImagem(p.fundo.arquivo);
  }
  const ef = c.efeitos || {};
  const [w, h] = tamanhoDe(c, o.maxLado || 1920);
  const proc = new Processador(w, h, { fundo: imagemFundo || modo !== 'imagem' ? modo : 'nenhum', imagemFundo, bicho: ef.mascara, acessorio: ef.acessorio });
  const transparente = modo === 'transparente';
  const ini = (c.ini || 0) / 1000, dur = Math.max(1, (c.fim || 0) - (c.ini || 0)) / 1000;
  const decArgs = ['-hide_banner', '-nostdin', '-v', 'error'];
  if (!c.imagem) decArgs.push('-ss', ini.toFixed(3), '-t', dur.toFixed(3));
  decArgs.push('-i', M.caminho(c.uri), '-an', '-vf', `${c.imagem ? '' : `fps=${FPS},`}scale=${w}:${h}:flags=bicubic,format=rgba`);
  if (c.imagem) decArgs.push('-frames:v', '1');
  decArgs.push('-f', 'rawvideo', '-pix_fmt', 'rgba', '-');
  const dec = spawn(M.ffmpeg(), decArgs, { windowsHide: true });
  if (o.guardar) o.guardar(dec);
  let erroDec = '';
  dec.stderr.on('data', d => { erroDec += d; });

  const tamQuadro = w * h * 4;
  const total = c.imagem ? 1 : Math.max(1, Math.round(dur * FPS));
  if (c.imagem) {
    // foto: um quadro só, sai em PNG (com transparência no modo transparente)
    const buf = await lerTudo(dec.stdout);
    await fim(dec, () => erroDec);
    if (buf.length < tamQuadro) throw new Error('não consegui abrir a foto do clipe ' + (o.nome || ''));
    const img = await proc.processar(new Uint8ClampedArray(buf.buffer, buf.byteOffset, tamQuadro), 0);
    const cv = canvas(w, h); cv.getContext('2d').putImageData(img, 0, 0);
    const arq = path.join(o.pasta, (o.nome || 'clipe') + '.png');
    fs.writeFileSync(arq, Buffer.from(cv.toDataURL('image/png').split(',')[1], 'base64'));
    if (o.andar) o.andar(1);
    return { video: arq, mascara: '', imagem: true, transparente, largura: w, altura: h };
  }

  const video = path.join(o.pasta, (o.nome || 'clipe') + '.mp4');
  const mascara = transparente ? path.join(o.pasta, (o.nome || 'clipe') + '-pessoa.mkv') : '';
  const encArgs = ['-hide_banner', '-nostdin', '-v', 'error', '-y', '-f', 'rawvideo', '-pix_fmt', 'rgba', '-s', `${w}x${h}`, '-r', String(FPS), '-i', '-'];
  const x264 = ['-c:v', 'libx264', '-preset', o.preset || 'veryfast', '-crf', String(o.crf || 15), '-pix_fmt', 'yuv420p'];
  if (transparente) encArgs.push('-filter_complex', '[0:v]split[a][b];[b]alphaextract,format=gray[m]', '-map', '[a]', ...x264, video, '-map', '[m]', '-c:v', 'ffv1', '-pix_fmt', 'gray', mascara);
  else encArgs.push(...x264, video);
  const enc = spawn(M.ffmpeg(), encArgs, { windowsHide: true });
  if (o.guardar) o.guardar(enc);
  let erroEnc = '';
  enc.stderr.on('data', d => { erroEnc += d; });
  enc.stdin.on('error', () => { /* o FFmpeg parou: o erro vem pelo código */ });

  const quadro = new Uint8ClampedArray(tamQuadro);
  let cheio = 0, n = 0;
  try {
    for await (const pedaco of dec.stdout) {
      let k = 0;
      while (k < pedaco.length) {
        const q = Math.min(pedaco.length - k, tamQuadro - cheio);
        quadro.set(pedaco.subarray(k, k + q), cheio);
        cheio += q; k += q;
        if (cheio === tamQuadro) {
          cheio = 0;
          if (o.cancelado && o.cancelado()) throw new Error('Cancelado.');
          const img = await proc.processar(quadro, n / FPS);
          n++;
          if (!enc.stdin.write(Buffer.from(img.data.buffer))) await new Promise(ok => enc.stdin.once('drain', ok));
          if (o.andar && n % 5 === 0) o.andar(Math.min(1, n / total));
        }
      }
    }
    await fim(dec, () => erroDec);
  } catch (e) {
    try { dec.kill(); } catch (x) { /* já foi */ }
    try { enc.kill(); } catch (x) { /* já foi */ }
    throw e;
  }
  enc.stdin.end();
  await fim(enc, () => erroEnc);
  if (!n) throw new Error('o clipe não tem imagem');
  if (o.andar) o.andar(1);
  return { video, mascara, imagem: false, transparente, largura: w, altura: h };
}

function lerTudo(s) { return new Promise((ok, nao) => { const b = []; s.on('data', d => b.push(d)); s.on('end', () => ok(Buffer.concat(b))); s.on('error', nao); }); }
function fim(p, erro) {
  return new Promise((ok, nao) => {
    if (p.exitCode !== null) { p.exitCode === 0 ? ok() : nao(new Error(erro().trim().split('\n').pop() || 'o FFmpeg parou')); return; }
    p.on('close', c => (c === 0 ? ok() : nao(new Error(erro().trim().split('\n').pop() || 'o FFmpeg parou com erro ' + c))));
    p.on('error', nao);
  });
}

module.exports = { carregar, precisa, temRosto, tipoDoFundo, tamanhoDe, processarClipe, Processador, desenharBicho, desenharAcessorio };

// Fotos no computador (como Foto.java e Filme.java do celular): abrir de pé, girar, espelhar, cortar no formato
// com o rosto no centro, zoom, cor, brilho, contraste, nitidez, estilos de câmera e de filme, e textos.
// Tudo num canvas da página. A edição nunca muda o arquivo original.
const fs = require('fs'), path = require('path');
const M = require('./midia');

async function abrir(caminho, maxLado) {
  const dados = fs.readFileSync(M.caminho(caminho));
  let bmp;
  try { bmp = await createImageBitmap(new Blob([dados]), { imageOrientation: 'from-image' }); }
  catch (e) {
    // formato que o Chromium não abre (HEIC, por exemplo): o FFmpeg converte
    const jpg = await M.saida(['-i', M.caminho(caminho), '-frames:v', '1', '-q:v', '2', '-f', 'image2pipe', '-vcodec', 'mjpeg', '-']);
    bmp = await createImageBitmap(new Blob([jpg]));
  }
  const f = Math.min(1, maxLado / Math.max(bmp.width, bmp.height));
  const cv = tela(Math.max(1, Math.round(bmp.width * f)), Math.max(1, Math.round(bmp.height * f)));
  const ctx = cv.getContext('2d');
  ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(bmp, 0, 0, cv.width, cv.height);
  bmp.close();
  return cv;
}
function tela(w, h) { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; }

/** Maior rosto da imagem, se o Windows souber achar (FaceDetector do Chromium). */
async function maiorRosto(cv) {
  try {
    if (typeof FaceDetector === 'undefined') return null;
    const fs2 = await new FaceDetector({ fastMode: true, maxDetectedFaces: 10 }).detect(cv);
    let m = null;
    for (const f of fs2) { const b = f.boundingBox; if (!m || b.width * b.height > m.width * m.height) m = b; }
    return m;
  } catch (e) { return null; }
}

async function cortar(cv, corte, zoom) {
  const w = cv.width, h = cv.height;
  const prop = { quadrado: 1, vertical: 9 / 16, retrato: 4 / 5, horizontal: 16 / 9 }[corte] || w / h;
  let cw = w, ch = w / prop;
  if (ch > h) { ch = h; cw = h * prop; }
  zoom = Math.max(1, Math.min(3, zoom));
  cw /= zoom; ch /= zoom;
  if (Math.abs(cw - w) < 2 && Math.abs(ch - h) < 2) return cv;
  let cx = w / 2, cy = h / 2;
  const r = await maiorRosto(cv);
  if (r) { cx = r.x + r.width / 2; cy = r.y + r.height / 2 + r.height * 0.15; }
  const x = Math.max(0, Math.min(w - cw, cx - cw / 2)), y = Math.max(0, Math.min(h - ch, cy - ch / 2));
  const s = tela(Math.max(1, Math.round(cw)), Math.max(1, Math.round(ch)));
  s.getContext('2d').drawImage(cv, Math.round(x), Math.round(y), s.width, s.height, 0, 0, s.width, s.height);
  return s;
}

/** Matriz de cor 4x5 (como a ColorMatrix do Android) do filtro, brilho e contraste. */
function matrizCor(e) {
  const id = () => [1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0];
  const sat = s => { const r = 0.213 * (1 - s), g = 0.715 * (1 - s), b = 0.072 * (1 - s); return [r + s, g, b, 0, 0, r, g + s, b, 0, 0, r, g, b + s, 0, 0, 0, 0, 0, 1, 0]; };
  const esc = (r, g, b) => [r, 0, 0, 0, 0, 0, g, 0, 0, 0, 0, 0, b, 0, 0, 0, 0, 0, 1, 0];
  let m;
  switch (e.filtro || 'nenhum') {
    case 'pb': m = sat(0); break;
    case 'sepia': m = [0.393, 0.769, 0.189, 0, 0, 0.349, 0.686, 0.168, 0, 0, 0.272, 0.534, 0.131, 0, 0, 0, 0, 0, 1, 0]; break;
    case 'quente': m = esc(1.12, 1.03, 0.85); break;
    case 'frio': m = esc(0.88, 1, 1.15); break;
    case 'vivo': m = sat(1.4); break;
    case 'suave': m = sat(0.6); break;
    case 'noite': m = esc(0.6, 0.72, 1.02); break;
    default: m = id();
  }
  const br = (e.brilho || 0) / 100 * 255 * 0.5, ct = 1 + (e.contraste || 0) / 100;
  if (br || ct !== 1) {
    const t = (1 - ct) * 128 + br;
    const c = [ct, 0, 0, 0, t, 0, ct, 0, 0, t, 0, 0, ct, 0, t, 0, 0, 0, 1, 0];
    // c depois de m (postConcat)
    const r = new Array(20).fill(0);
    for (let i = 0; i < 4; i++) for (let j = 0; j < 5; j++) {
      let s = 0;
      for (let k = 0; k < 4; k++) s += c[i * 5 + k] * m[k * 5 + j];
      if (j === 4) s += c[i * 5 + 4];
      r[i * 5 + j] = s;
    }
    m = r;
  }
  return m;
}
function cor(cv, e) {
  const m = matrizCor(e || {});
  const id = [1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0];
  if (m.every((v, i) => Math.abs(v - id[i]) < 1e-4)) return cv;
  const ctx = cv.getContext('2d'), img = ctx.getImageData(0, 0, cv.width, cv.height), p = img.data;
  for (let i = 0; i < p.length; i += 4) {
    const r = p[i], g = p[i + 1], b = p[i + 2], a = p[i + 3];
    p[i] = m[0] * r + m[1] * g + m[2] * b + m[3] * a + m[4];
    p[i + 1] = m[5] * r + m[6] * g + m[7] * b + m[8] * a + m[9];
    p[i + 2] = m[10] * r + m[11] * g + m[12] * b + m[13] * a + m[14];
  }
  ctx.putImageData(img, 0, 0);
  return cv;
}
function nitidez(cv, forca) {
  const w = cv.width, h = cv.height;
  const pequena = tela(Math.max(1, Math.round(w / 3)), Math.max(1, Math.round(h / 3)));
  pequena.getContext('2d').drawImage(cv, 0, 0, pequena.width, pequena.height);
  const borrada = tela(w, h); borrada.getContext('2d').drawImage(pequena, 0, 0, w, h);
  const ctx = cv.getContext('2d'), o = ctx.getImageData(0, 0, w, h), d = borrada.getContext('2d').getImageData(0, 0, w, h).data, p = o.data;
  const k = forca * 1.2;
  for (let i = 0; i < p.length; i += 4) for (let c = 0; c < 3; c++) p[i + c] = p[i + c] + Math.round(k * (p[i + c] - d[i + c]));
  ctx.putImageData(o, 0, 0);
  return cv;
}

// ---------- estilos de câmera e de filme (Filme.java) ----------
function estilo(nome) {
  const e = { sat: 1, contraste: 0, desbotar: 0, cortarLuz: 0, ganho: [1, 1, 1], sombra: [0, 0, 0], luz: [0, 0, 0], pb: null, grao: 0, vinheta: 0, halo: 0, clarao: 0, moldura: false, data: false };
  const x = {
    retrato: { sat: 0.9, contraste: 0.08, desbotar: 0.05, ganho: [1.06, 1.0, 0.93], sombra: [0, 0.01, 0.03], luz: [0.03, 0.015, -0.02], grao: 0.035, vinheta: 0.12 },
    dourado: { sat: 1.12, contraste: 0.18, desbotar: 0.04, ganho: [1.1, 1.03, 0.82], luz: [0.04, 0.03, -0.03], grao: 0.05, vinheta: 0.18 },
    japones: { sat: 1.05, contraste: 0.16, desbotar: 0.05, ganho: [0.96, 1.04, 1.0], sombra: [-0.01, 0.02, 0.05], luz: [0.01, 0.02, 0], grao: 0.05, vinheta: 0.15 },
    pb: { pb: [0.3, 0.59, 0.11], contraste: 0.22, desbotar: 0.03, grao: 0.08, vinheta: 0.2 },
    'pb-duro': { pb: [0.4, 0.5, 0.1], contraste: 0.55, grao: 0.1, vinheta: 0.3 },
    instantanea: { sat: 0.8, contraste: 0.05, desbotar: 0.12, cortarLuz: 0.06, ganho: [1.03, 1.02, 0.95], sombra: [0.03, 0, 0.04], luz: [0.03, 0.03, 0], grao: 0.03, vinheta: 0.25, moldura: true },
    descartavel: { sat: 1.08, contraste: 0.25, desbotar: 0.03, ganho: [1.0, 1.05, 0.92], sombra: [0, 0.03, 0.01], grao: 0.09, vinheta: 0.35, clarao: 0.12, data: true },
    lomo: { sat: 1.35, contraste: 0.4, ganho: [1.05, 1.02, 0.94], sombra: [0, 0, 0.04], grao: 0.05, vinheta: 0.6 },
    cinema: { sat: 1.0, contraste: 0.22, desbotar: 0.04, sombra: [-0.03, 0.03, 0.07], luz: [0.06, 0.02, -0.05], grao: 0.03, vinheta: 0.2 },
    noturno: { sat: 1.05, contraste: 0.2, ganho: [0.95, 1.0, 1.08], sombra: [0, 0.02, 0.05], grao: 0.06, vinheta: 0.2, halo: 0.55 },
    slide: { sat: 1.4, contraste: 0.35, ganho: [1, 1, 1.04], grao: 0.025, vinheta: 0.15 },
    anos70: { sat: 0.7, contraste: 0, desbotar: 0.15, cortarLuz: 0.08, ganho: [1.08, 1.0, 0.8], sombra: [0.05, 0.02, 0], luz: [0.03, 0.02, -0.04], grao: 0.06, vinheta: 0.3 }
  }[nome];
  return x ? Object.assign(e, x) : null;
}
const lim = v => (v < 0 ? 0 : v > 255 ? 255 : v | 0);
function filme(cv, nome, data) {
  const e = estilo(nome);
  if (!e) return cv;
  if (e.moldura) { const l = Math.min(cv.width, cv.height), q = tela(l, l); q.getContext('2d').drawImage(cv, (cv.width - l) / 2, (cv.height - l) / 2, l, l, 0, 0, l, l); cv = q; }
  const w = cv.width, h = cv.height, ctx = cv.getContext('2d'), img = ctx.getImageData(0, 0, w, h), px = img.data;
  const lut = [0, 1, 2].map(c => {
    const t = new Uint8ClampedArray(256);
    for (let i = 0; i < 256; i++) {
      const x = i / 255;
      let y = x - e.contraste * Math.sin(2 * Math.PI * x) / (2 * Math.PI);
      y = y + e.sombra[c] * (1 - y) * (1 - y) * 1.6 + e.luz[c] * y * y * 1.6;
      y = e.desbotar + y * (1 - e.desbotar - e.cortarLuz);
      t[i] = Math.round(Math.max(0, Math.min(1, y)) * 255);
    }
    return t;
  });
  let halo = null;
  if (e.halo > 0) {
    const sw = Math.max(8, Math.round(w / 16)), sh = Math.max(8, Math.round(h / 16));
    const p = tela(sw, sh), pc = p.getContext('2d'); pc.drawImage(cv, 0, 0, sw, sh);
    const q = pc.getImageData(0, 0, sw, sh);
    for (let i = 0; i < q.data.length; i += 4) { const l = (q.data[i] * 3 + q.data[i + 1] * 6 + q.data[i + 2]) / 10, v = l > 200 ? (l - 200) * 255 / 55 : 0; q.data[i] = q.data[i + 1] = q.data[i + 2] = v; }
    pc.putImageData(q, 0, 0);
    const g = tela(w, h), gc = g.getContext('2d'); gc.filter = `blur(${Math.max(4, w / 40)}px)`; gc.drawImage(p, 0, 0, w, h);
    halo = gc.getImageData(0, 0, w, h).data;
  }
  const cx = w / 2, cy = h / 2, raio2 = cx * cx + cy * cy, graoI = Math.round(e.grao * 255);
  let semente = (Math.random() * 0xffffffff) >>> 0 || 1;
  for (let y = 0; y < h; y++) {
    const dy = (y - cy) * (y - cy);
    for (let x = 0; x < w; x++) {
      const i = (y * w + x) * 4;
      let r = px[i] * e.ganho[0], g = px[i + 1] * e.ganho[1], bl = px[i + 2] * e.ganho[2];
      if (e.pb) { const l = r * e.pb[0] + g * e.pb[1] + bl * e.pb[2]; r = g = bl = l; }
      else if (e.sat !== 1) { const l = 0.299 * r + 0.587 * g + 0.114 * bl; r = l + (r - l) * e.sat; g = l + (g - l) * e.sat; bl = l + (bl - l) * e.sat; }
      if (e.clarao > 0) { const d = 1 - Math.min(1, ((x - cx) * (x - cx) + dy) / (raio2 * 0.35)); const k = 1 + e.clarao * d * d; r *= k; g *= k; bl *= k; }
      let ri = lut[0][lim(r)], gi = lut[1][lim(g)], bi = lut[2][lim(bl)];
      if (halo) { ri = lim(ri + halo[i] * e.halo); gi = lim(gi + halo[i + 1] * e.halo * 0.35); bi = lim(bi + halo[i + 2] * e.halo * 0.2); }
      if (e.vinheta > 0) { const d = ((x - cx) * (x - cx) + dy) / raio2, k = 1 - e.vinheta * d * d * 1.4; ri = lim(ri * k); gi = lim(gi * k); bi = lim(bi * k); }
      if (graoI > 0) {
        semente ^= semente << 13; semente >>>= 0; semente ^= semente >>> 17; semente ^= semente << 5; semente >>>= 0;
        const l = (ri + gi + bi) / 3;
        const n = ((semente & 511) - 256) * graoI / 256 * (128 - Math.abs(l - 128) / 2) / 128;
        ri = lim(ri + n); gi = lim(gi + n); bi = lim(bi + n);
      }
      px[i] = ri; px[i + 1] = gi; px[i + 2] = bi;
    }
  }
  ctx.putImageData(img, 0, 0);
  const comData = data !== null && data !== undefined ? data : e.data;
  if (comData) {
    const d = new Date(), t = "'" + String(d.getFullYear() % 100).padStart(2, '0') + ' ' + (d.getMonth() + 1) + ' ' + String(d.getDate()).padStart(2, '0');
    const tam = Math.min(w, h) * 0.045;
    ctx.font = `bold ${tam}px Consolas, monospace`; ctx.textAlign = 'right';
    ctx.shadowColor = 'rgba(255,90,20,0.67)'; ctx.shadowBlur = tam * 0.5;
    ctx.fillStyle = 'rgb(255,150,50)'; ctx.fillText(t, w * 0.94, h * 0.93); ctx.shadowBlur = 0;
  }
  if (e.moldura) {
    const l = cv.width, borda = Math.round(l * 0.06), baixo = Math.round(l * 0.24);
    const s = tela(l + 2 * borda, l + borda + baixo), sc = s.getContext('2d');
    sc.fillStyle = 'rgb(246,244,238)'; sc.fillRect(0, 0, s.width, s.height); sc.drawImage(cv, borda, borda);
    cv = s;
  }
  return cv;
}

/** Texto branco com contorno e fundo escuro, como no vídeo. */
function texto(cv, t) {
  const s = String(t.texto || '');
  if (!s) return;
  const w = cv.width, h = cv.height, ctx = cv.getContext('2d');
  const tam = t.tamanho || 'medio';
  const fonte = Math.max(16, Math.min(w, h) * (tam === 'grande' ? 0.085 : tam === 'pequeno' ? 0.045 : 0.062));
  ctx.font = `bold ${fonte}px "Segoe UI", Arial, sans-serif`;
  const linhas = [];
  for (const par of s.split('\n')) {
    let l = '';
    for (const p of par.split(/\s+/).filter(Boolean)) { const x = l ? l + ' ' + p : p; if (ctx.measureText(x).width <= w * 0.9 || !l) l = x; else { linhas.push(l); l = p; } }
    linhas.push(l);
  }
  const lw = Math.max(1, Math.ceil(Math.max(...linhas.map(l => ctx.measureText(l).width)))), al = fonte * 1.18;
  const pad = fonte * 0.35, bw = lw + 2 * pad, bh = linhas.length * al + 2 * pad;
  const pos = t.posicao || 'base';
  const x = (w - bw) / 2, y = pos === 'topo' ? h * 0.05 : pos === 'centro' ? (h - bh) / 2 : h * 0.95 - bh;
  ctx.fillStyle = 'rgba(0,0,0,0.59)'; ctx.beginPath(); ctx.roundRect(x, y, bw, bh, pad); ctx.fill();
  ctx.textAlign = 'center'; ctx.lineJoin = 'round'; ctx.lineWidth = fonte * 0.08; ctx.strokeStyle = 'black'; ctx.fillStyle = 'white';
  linhas.forEach((l, i) => { const yy = y + pad + i * al + fonte * 0.95; ctx.strokeText(l, w / 2, yy); ctx.fillText(l, w / 2, yy); });
}

/** e: {girar, espelhar, corte, zoom, filtro, brilho, contraste, nitidez, camera, dataFoto, textos} */
async function aplicar(cv, e) {
  e = e || {};
  const giro = (((e.girar || 0) % 360) + 360) % 360;
  if (e.espelhar || giro) {
    const troca = giro === 90 || giro === 270;
    const s = tela(troca ? cv.height : cv.width, troca ? cv.width : cv.height), c = s.getContext('2d');
    c.translate(s.width / 2, s.height / 2);
    c.rotate(giro * Math.PI / 180);
    if (e.espelhar) c.scale(-1, 1);
    c.drawImage(cv, -cv.width / 2, -cv.height / 2);
    cv = s;
  }
  cv = await cortar(cv, e.corte || 'original', (e.zoom || 100) / 100);
  cv = cor(cv, e);
  if ((e.nitidez || 0) > 0) cv = nitidez(cv, e.nitidez / 100);
  if (e.camera && estilo(e.camera)) cv = filme(cv, e.camera, e.dataFoto === undefined ? null : !!e.dataFoto);
  for (const t of e.textos || []) texto(cv, t);
  return cv;
}

const jpeg = (cv, q) => Buffer.from(cv.toDataURL('image/jpeg', q || 0.92).split(',')[1], 'base64');
const edicaoDe = s => { if (!s) return null; try { return typeof s === 'string' ? JSON.parse(s) : s; } catch (e) { return null; } };

async function previa(caminho, edicao) {
  const cv = await aplicar(await abrir(caminho, 1000), edicaoDe(edicao));
  return { url: cv.toDataURL('image/jpeg', 0.82), largura: cv.width, altura: cv.height };
}
async function salvar(caminho, edicao, nome, pastaFotos) {
  const cv = await aplicar(await abrir(caminho, 4096), edicaoDe(edicao));
  fs.mkdirSync(pastaFotos, { recursive: true });
  const base = String(nome || 'foto').replace(/\.(jpe?g|png)$/i, '');
  const f = M.nomeLivre(pastaFotos, base, '.jpg');
  fs.writeFileSync(f, jpeg(cv, 0.94));
  return f;
}
/** A foto de pé, editada, até 1920 px e com lados pares, em fotos/clipe-*.jpg. {caminho, nome, largura, altura} */
async function paraClipe(caminho, edicao, pastaDados) {
  let cv = await abrir(caminho, 1920);
  const e = edicaoDe(edicao);
  if (e) cv = await aplicar(cv, e);
  const w = cv.width & ~1, h = cv.height & ~1;
  if (w !== cv.width || h !== cv.height) { const s = tela(Math.max(2, w), Math.max(2, h)); s.getContext('2d').drawImage(cv, 0, 0); cv = s; }
  const pasta = path.join(pastaDados, 'fotos');
  fs.mkdirSync(pasta, { recursive: true });
  const f = path.join(pasta, 'clipe-' + Date.now() + '-' + Math.floor(Math.random() * 1000) + '.jpg');
  fs.writeFileSync(f, jpeg(cv, 0.92));
  return { caminho: f, nome: path.basename(f), largura: cv.width, altura: cv.height };
}
async function paraDescrever(caminho, edicao) {
  const cv = await abrir(caminho, 1024);
  const e = edicaoDe(edicao);
  return e ? aplicar(cv, e) : cv;
}
/** Tamanho da foto de pé. */
async function tamanho(caminho) {
  try {
    const bmp = await createImageBitmap(new Blob([fs.readFileSync(M.caminho(caminho))]), { imageOrientation: 'from-image' });
    const r = [bmp.width, bmp.height]; bmp.close(); return r;
  } catch (e) { const i = M.info(caminho); return [i.largura, i.altura]; }
}

module.exports = { abrir, aplicar, previa, salvar, paraClipe, paraDescrever, tamanho, jpeg, cor, tela };

// Fotos das cartas no computador: as mesmas contas do Fotos.java, PdfBaralho.java e Sozinha.achar do celular,
// feitas com o canvas da página.
const fs = require('fs');

const ORIGINAL = 4000, PRONTA = 1600;

function tela(w, h) { const c = document.createElement('canvas'); c.width = Math.max(1, Math.round(w)); c.height = Math.max(1, Math.round(h)); return c; }

/** Abre uma imagem (com o giro gravado pela câmera) já reduzida para caber em max. */
async function abrir(fonte, max) {
  const dados = Buffer.isBuffer(fonte) ? fonte : fs.readFileSync(fonte);
  let b;
  try { b = await createImageBitmap(new Blob([dados]), { imageOrientation: 'from-image' }); }
  catch (e) { throw new Error('não consegui abrir a imagem'); }
  const s = Math.min(1, (max || ORIGINAL) / Math.max(b.width, b.height));
  const c = tela(b.width * s, b.height * s);
  const x = c.getContext('2d');
  x.imageSmoothingQuality = 'high';
  x.drawImage(b, 0, 0, c.width, c.height);
  b.close();
  return c;
}
function reduzir(c, max) {
  const s = max / Math.max(c.width, c.height);
  if (s >= 1) return c;
  const r = tela(c.width * s, c.height * s), x = r.getContext('2d');
  x.imageSmoothingQuality = 'high';
  x.drawImage(c, 0, 0, r.width, r.height);
  return r;
}
async function jpeg(c, q) {
  const b = await new Promise((ok) => c.toBlob(ok, 'image/jpeg', q || 0.92));
  if (!b) throw new Error('não consegui gravar a imagem');
  return Buffer.from(await b.arrayBuffer());
}
async function png(c) {
  const b = await new Promise((ok) => c.toBlob(ok, 'image/png'));
  return Buffer.from(await b.arrayBuffer());
}
function girar(c, graus) {
  graus = ((graus % 360) + 360) % 360;
  if (!graus) return c;
  const deitado = graus === 90 || graus === 270;
  const r = tela(deitado ? c.height : c.width, deitado ? c.width : c.height), x = r.getContext('2d');
  x.translate(r.width / 2, r.height / 2); x.rotate(graus * Math.PI / 180); x.drawImage(c, -c.width / 2, -c.height / 2);
  return r;
}
function recortar(c, x0, y0, w, h) {
  const r = tela(w, h);
  r.getContext('2d').drawImage(c, -x0, -y0);
  return r;
}
const pixels = (c) => c.getContext('2d', { willReadFrequently: true }).getImageData(0, 0, c.width, c.height);

/** Brilho e contraste de -50 a 50, a mesma conta do ColorMatrix do celular. */
function cor(c, brilho, contraste) {
  if (!brilho && !contraste) return c;
  const k = 1 + Math.max(-50, Math.min(50, contraste)) / 100;
  const t = Math.max(-50, Math.min(50, brilho)) * 2.55 + 128 * (1 - k);
  const tab = new Uint8ClampedArray(256);
  for (let v = 0; v < 256; v++) tab[v] = v * k + t;
  const d = pixels(c), p = d.data;
  for (let i = 0; i < p.length; i += 4) { p[i] = tab[p[i]]; p[i + 1] = tab[p[i + 1]]; p[i + 2] = tab[p[i + 2]]; }
  c.getContext('2d').putImageData(d, 0, 0);
  return c;
}

/** Cor da mesa: mediana das bordas da foto reduzida a 32 x 32. */
function corDaBorda(c) {
  const p = tela(32, 32), x = p.getContext('2d', { willReadFrequently: true });
  x.drawImage(c, 0, 0, 32, 32);
  const d = x.getImageData(0, 0, 32, 32).data;
  const rs = [], gs = [], bs = [];
  for (let k = 0; k < 32; k++) for (const [px, py] of [[k, 0], [k, 31], [0, k], [31, k]]) { const i = (py * 32 + px) * 4; rs.push(d[i]); gs.push(d[i + 1]); bs.push(d[i + 2]); }
  const med = (a) => a.sort((m, n) => m - n)[a.length >> 1];
  return [med(rs), med(gs), med(bs)];
}

/** Homografia que leva os 4 pontos de a para os 4 de b (8 números cada). */
function homografia(a, b) {
  const M = [], v = [];
  for (let k = 0; k < 4; k++) {
    const x = a[2 * k], y = a[2 * k + 1], X = b[2 * k], Y = b[2 * k + 1];
    M.push([x, y, 1, 0, 0, 0, -X * x, -X * y]); v.push(X);
    M.push([0, 0, 0, x, y, 1, -Y * x, -Y * y]); v.push(Y);
  }
  // eliminação de Gauss
  for (let i = 0; i < 8; i++) {
    let p = i;
    for (let r = i + 1; r < 8; r++) if (Math.abs(M[r][i]) > Math.abs(M[p][i])) p = r;
    if (Math.abs(M[p][i]) < 1e-12) return null;
    [M[i], M[p]] = [M[p], M[i]]; [v[i], v[p]] = [v[p], v[i]];
    for (let r = 0; r < 8; r++) {
      if (r === i) continue;
      const f = M[r][i] / M[i][i];
      for (let c = i; c < 8; c++) M[r][c] -= f * M[i][c];
      v[r] -= f * v[i];
    }
  }
  const h = v.map((x, i) => x / M[i][i]);
  h.push(1);
  return h;
}
const dist = (p, i, j) => Math.hypot(p[2 * i] - p[2 * j], p[2 * i + 1] - p[2 * j + 1]);

/** Endireita a carta pelos 4 cantos (frações: cima-esquerda, cima-direita, baixo-direita, baixo-esquerda), com folga. */
function endireitar(c, cantos, folga, max) {
  const W = c.width, H = c.height;
  const src = [];
  for (let k = 0; k < 4; k++) { src.push(cantos[2 * k] * W, cantos[2 * k + 1] * H); }
  const larg = (dist(src, 0, 1) + dist(src, 3, 2)) / 2, alt = (dist(src, 0, 3) + dist(src, 1, 2)) / 2;
  if (larg < 40 || alt < 40) return null;
  const fx = larg * folga, fy = alt * folga;
  const ow0 = larg + 2 * fx, oh0 = alt + 2 * fy;
  const esc = Math.min(1, max / Math.max(ow0, oh0));
  const ow = Math.max(2, Math.round(ow0 * esc)), oh = Math.max(2, Math.round(oh0 * esc));
  const ex = fx * esc, ey = fy * esc;
  const dst = [ex, ey, ow - ex, ey, ow - ex, oh - ey, ex, oh - ey];
  const h = homografia(dst, src); // da saída para a foto
  if (!h) return null;
  const fundo = corDaBorda(c);
  const de = pixels(c).data, r = tela(ow, oh), x = r.getContext('2d'), sai = x.createImageData(ow, oh), p = sai.data;
  for (let y = 0; y < oh; y++) {
    for (let xx = 0; xx < ow; xx++) {
      const z = h[6] * xx + h[7] * y + 1;
      const sx = (h[0] * xx + h[1] * y + h[2]) / z, sy = (h[3] * xx + h[4] * y + h[5]) / z;
      const o = (y * ow + xx) * 4;
      const x0 = Math.floor(sx), y0 = Math.floor(sy);
      if (x0 < 0 || y0 < 0 || x0 >= W - 1 || y0 >= H - 1) { p[o] = fundo[0]; p[o + 1] = fundo[1]; p[o + 2] = fundo[2]; p[o + 3] = 255; continue; }
      const ax = sx - x0, ay = sy - y0, i00 = (y0 * W + x0) * 4, i10 = i00 + 4, i01 = i00 + W * 4, i11 = i01 + 4;
      for (let k = 0; k < 3; k++) {
        const top = de[i00 + k] + (de[i10 + k] - de[i00 + k]) * ax, bot = de[i01 + k] + (de[i11 + k] - de[i01 + k]) * ax;
        p[o + k] = top + (bot - top) * ay;
      }
      p[o + 3] = 255;
    }
  }
  x.putImageData(sai, 0, 0);
  return r;
}

/** O maior bloco de pontos diferentes da cor das bordas (a mesa), como Sozinha.achar. */
function achar(Y, U, V, w, h) {
  const a = { achou: false };
  const by = [], bu = [], bv = [];
  for (let x = 0; x < w; x++) for (const y of [0, 1, h - 2, h - 1]) { const k = y * w + x; by.push(Y[k]); bu.push(U[k]); bv.push(V[k]); }
  for (let y = 2; y < h - 2; y++) for (const x of [0, 1, w - 2, w - 1]) { const k = y * w + x; by.push(Y[k]); bu.push(U[k]); bv.push(V[k]); }
  const med = (v) => v.sort((m, n) => m - n)[v.length >> 1];
  const fy = med(by), fu = med(bu), fv = med(bv);
  const m = new Uint8Array(w * h);
  for (let k = 0; k < w * h; k++) m[k] = Math.abs(Y[k] - fy) + 2 * (Math.abs(U[k] - fu) + Math.abs(V[k] - fv)) > 45 ? 1 : 0;
  const rot = new Int32Array(w * h), fila = new Int32Array(w * h);
  let melhor = 0, melhorRot = 0, atual = 0;
  for (let s = 0; s < w * h; s++) {
    if (!m[s] || rot[s]) continue;
    atual++;
    let ini = 0, fim = 0, cont = 0;
    fila[fim++] = s; rot[s] = atual;
    while (ini < fim) {
      const k = fila[ini++]; cont++;
      const x = k % w, y = (k / w) | 0;
      if (x > 0 && m[k - 1] && !rot[k - 1]) { rot[k - 1] = atual; fila[fim++] = k - 1; }
      if (x < w - 1 && m[k + 1] && !rot[k + 1]) { rot[k + 1] = atual; fila[fim++] = k + 1; }
      if (y > 0 && m[k - w] && !rot[k - w]) { rot[k - w] = atual; fila[fim++] = k - w; }
      if (y < h - 1 && m[k + w] && !rot[k + w]) { rot[k + w] = atual; fila[fim++] = k + w; }
    }
    if (cont > melhor) { melhor = cont; melhorRot = atual; }
  }
  if (melhor < w * h * 0.03) return a;
  a.achou = true; a.x0 = w; a.y0 = h; a.x1 = 0; a.y1 = 0;
  let sMin = Infinity, sMax = -Infinity, dMin = Infinity, dMax = -Infinity;
  const c = new Array(8).fill(0);
  for (let k = 0; k < w * h; k++) {
    if (rot[k] !== melhorRot) continue;
    const x = k % w, y = (k / w) | 0;
    if (x < a.x0) a.x0 = x; if (x > a.x1) a.x1 = x; if (y < a.y0) a.y0 = y; if (y > a.y1) a.y1 = y;
    const s = x + y, d = x - y;
    if (s < sMin) { sMin = s; c[0] = x; c[1] = y; }
    if (d > dMax) { dMax = d; c[2] = x; c[3] = y; }
    if (s > sMax) { sMax = s; c[4] = x; c[5] = y; }
    if (d < dMin) { dMin = d; c[6] = x; c[7] = y; }
  }
  a.cantos = c;
  return a;
}
/** Os 4 cantos da carta na foto (frações) ou null, como Fotos.acharCantos. */
function acharCantos(c) {
  const W = c.width, H = c.height, s = 200 / Math.max(W, H);
  const w = Math.max(8, Math.round(W * s)), h = Math.max(8, Math.round(H * s));
  const p = tela(w, h), x = p.getContext('2d', { willReadFrequently: true });
  x.drawImage(c, 0, 0, w, h);
  const d = x.getImageData(0, 0, w, h).data;
  const Y = new Int32Array(w * h), U = new Int32Array(w * h), V = new Int32Array(w * h);
  for (let k = 0; k < w * h; k++) {
    const r = d[4 * k], g = d[4 * k + 1], b = d[4 * k + 2];
    Y[k] = (77 * r + 150 * g + 29 * b) >> 8;
    U[k] = ((-43 * r - 85 * g + 128 * b) >> 8) + 128;
    V[k] = ((128 * r - 107 * g - 21 * b) >> 8) + 128;
  }
  const a = achar(Y, U, V, w, h);
  if (!a.achou) return null;
  const area = (a.x1 - a.x0 + 1) * (a.y1 - a.y0 + 1) / (w * h);
  if (area < 0.04 || area > 0.97) return null;
  const r = [];
  for (let k = 0; k < 4; k++) r.push((a.cantos[2 * k] + 0.5) / w, (a.cantos[2 * k + 1] + 0.5) / h);
  return r;
}

/** Retângulo da carta sobre um fundo liso (Fotos.acharCarta): [esquerda, cima, direita, baixo] ou null. */
function acharCarta(c) {
  const W = c.width, H = c.height, s = 240 / Math.max(W, H);
  const w = Math.max(8, Math.round(W * s)), h = Math.max(8, Math.round(H * s));
  const t = tela(w, h), x = t.getContext('2d', { willReadFrequently: true });
  x.drawImage(c, 0, 0, w, h);
  const px = x.getImageData(0, 0, w, h).data;
  const rs = [], gs = [], bs = [];
  const pega = (xx, yy) => { const i = (yy * w + xx) * 4; rs.push(px[i]); gs.push(px[i + 1]); bs.push(px[i + 2]); };
  for (let xx = 0; xx < w; xx++) for (const yy of [0, 1, h - 2, h - 1]) pega(xx, yy);
  for (let yy = 0; yy < h; yy++) for (const xx of [0, 1, w - 2, w - 1]) pega(xx, yy);
  const med = (a) => a.sort((m, n) => m - n)[a.length >> 1];
  const fr = med(rs), fg = med(gs), fb = med(bs);
  const porLinha = new Int32Array(h), porColuna = new Int32Array(w);
  for (let yy = 0; yy < h; yy++) for (let xx = 0; xx < w; xx++) {
    const i = (yy * w + xx) * 4, dr = px[i] - fr, dg = px[i + 1] - fg, db = px[i + 2] - fb;
    if (dr * dr + dg * dg + db * db > 55 * 55) { porLinha[yy]++; porColuna[xx]++; }
  }
  const faixa = (cont, tam) => {
    let mi = -1, mf = -1, ini = -1;
    for (let k = 0; k <= cont.length; k++) {
      const cheio = k < cont.length && cont[k] > tam * 0.35;
      if (cheio && ini < 0) ini = k;
      if (!cheio && ini >= 0) { if (k - 1 - ini > mf - mi) { mi = ini; mf = k - 1; } ini = -1; }
    }
    return mi < 0 ? null : [mi, mf];
  };
  const lin = faixa(porLinha, w), col = faixa(porColuna, h);
  if (!lin || !col) return null;
  let e = Math.max(0, Math.floor(col[0] / s)), d = Math.min(W, Math.floor((col[1] + 1) / s));
  let cc = Math.max(0, Math.floor(lin[0] / s)), b = Math.min(H, Math.floor((lin[1] + 1) / s));
  if (d - e < W * 0.15 || b - cc < H * 0.15) return null;
  if (d - e > W * 0.97 && b - cc > H * 0.97) return null;
  return [e, cc, d, b];
}

/** As cartas de uma página de PDF desenhada (PdfBaralho.acharCartas): [[x0, y0, x1, y1] em frações]. */
function acharCartasNaPagina(c) {
  const w = c.width, h = c.height;
  const px = pixels(c).data;
  const rs = [], gs = [], bs = [];
  const pega = (xx, yy) => { const i = (yy * w + xx) * 4; rs.push(px[i]); gs.push(px[i + 1]); bs.push(px[i + 2]); };
  for (let xx = 0; xx < w; xx++) for (const yy of [0, 1, h - 2, h - 1]) pega(xx, yy);
  for (let yy = 0; yy < h; yy++) for (const xx of [0, 1, w - 2, w - 1]) pega(xx, yy);
  const med = (a) => a.sort((m, n) => m - n)[a.length >> 1];
  const fr = med(rs), fg = med(gs), fb = med(bs);
  const m0 = new Uint8Array(w * h);
  let cheios = 0;
  for (let i = 0; i < w * h; i++) {
    const dr = px[4 * i] - fr, dg = px[4 * i + 1] - fg, db = px[4 * i + 2] - fb;
    if (dr * dr + dg * dg + db * db > 40 * 40) { m0[i] = 1; cheios++; }
  }
  const m = new Uint8Array(w * h);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    if (!m0[y * w + x]) continue;
    for (let dy = -1; dy <= 1; dy++) for (let dx = -1; dx <= 1; dx++) {
      const xx = x + dx, yy = y + dy;
      if (xx >= 0 && yy >= 0 && xx < w && yy < h) m[yy * w + xx] = 1;
    }
  }
  const blocos = [], fila = new Int32Array(w * h), visto = new Uint8Array(w * h);
  for (let i = 0; i < m.length; i++) {
    if (!m[i] || visto[i]) continue;
    let ini = 0, fim = 0, x0 = w, y0 = h, x1 = 0, y1 = 0, n = 0;
    fila[fim++] = i; visto[i] = 1;
    while (ini < fim) {
      const p = fila[ini++], x = p % w, y = (p / w) | 0;
      n++;
      if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y;
      if (x > 0 && m[p - 1] && !visto[p - 1]) { visto[p - 1] = 1; fila[fim++] = p - 1; }
      if (x < w - 1 && m[p + 1] && !visto[p + 1]) { visto[p + 1] = 1; fila[fim++] = p + 1; }
      if (y > 0 && m[p - w] && !visto[p - w]) { visto[p - w] = 1; fila[fim++] = p - w; }
      if (y < h - 1 && m[p + w] && !visto[p + w]) { visto[p + w] = 1; fila[fim++] = p + w; }
    }
    const bw = x1 - x0 + 1, bh = y1 - y0 + 1, prop = bw / bh;
    if (bw >= w * 0.08 && bh >= h * 0.08 && bw * bh >= w * h * 0.012 && prop >= 0.35 && prop <= 2.8 && n >= bw * bh * 0.2) blocos.push([x0, y0, x1, y1, n]);
  }
  if (!blocos.length) return cheios > w * h * 0.6 ? [[0, 0, 1, 1]] : [];
  const fora = blocos.filter((a) => !blocos.some((c2) => c2 !== a && a[0] >= c2[0] && a[1] >= c2[1] && a[2] <= c2[2] && a[3] <= c2[3]));
  const area = (a) => (a[2] - a[0] + 1) * (a[3] - a[1] + 1);
  const ord = fora.map(area).sort((x, y) => x - y), mediana = ord[ord.length >> 1];
  const cartas = fora.filter((a) => area(a) >= mediana * 0.45 && area(a) <= mediana * 2.2);
  const altMed = cartas.reduce((s, a) => s + a[3] - a[1], 0) / cartas.length, tol = altMed * 0.5;
  cartas.sort((a, b) => (a[1] + a[3]) / 2 - (b[1] + b[3]) / 2);
  const linhas = [];
  for (const a of cartas) {
    const cy = (a[1] + a[3]) / 2, ult = linhas[linhas.length - 1];
    if (ult && Math.abs(cy - (ult[0][1] + ult[0][3]) / 2) < tol) ult.push(a); else linhas.push([a]);
  }
  const res = [];
  for (const l of linhas) { l.sort((a, b) => a[0] - b[0]); for (const a of l) res.push([a[0] / w, a[1] / h, (a[2] + 1) / w, (a[3] + 1) / h]); }
  return res;
}
/** Grade fixa: a parte com desenho da página dividida em linhas × colunas (PdfBaralho.grade). */
function grade(c, linhas, colunas) {
  const w = c.width, h = c.height, px = pixels(c).data;
  const rs = [], gs = [], bs = [];
  const pega = (xx, yy) => { const i = (yy * w + xx) * 4; rs.push(px[i]); gs.push(px[i + 1]); bs.push(px[i + 2]); };
  for (let xx = 0; xx < w; xx++) for (const yy of [0, 1, h - 2, h - 1]) pega(xx, yy);
  for (let yy = 0; yy < h; yy++) for (const xx of [0, 1, w - 2, w - 1]) pega(xx, yy);
  const med = (a) => a.sort((m, n) => m - n)[a.length >> 1];
  const fr = med(rs), fg = med(gs), fb = med(bs);
  const pl = new Int32Array(h), pc = new Int32Array(w);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const i = (y * w + x) * 4, dr = px[i] - fr, dg = px[i + 1] - fg, db = px[i + 2] - fb;
    if (dr * dr + dg * dg + db * db > 1600) { pl[y]++; pc[x]++; }
  }
  let y0 = 0, y1 = h - 1, x0 = 0, x1 = w - 1;
  while (y0 < h - 1 && pl[y0] < w * 0.02) y0++;
  while (y1 > y0 && pl[y1] < w * 0.02) y1--;
  while (x0 < w - 1 && pc[x0] < h * 0.02) x0++;
  while (x1 > x0 && pc[x1] < h * 0.02) x1--;
  if (x1 - x0 < w * 0.2 || y1 - y0 < h * 0.2) { x0 = 0; y0 = 0; x1 = w - 1; y1 = h - 1; }
  const cw = (x1 - x0 + 1) / colunas, ch = (y1 - y0 + 1) / linhas, r = [];
  for (let l = 0; l < linhas; l++) for (let k = 0; k < colunas; k++) r.push([(x0 + k * cw) / w, (y0 + l * ch) / h, (x0 + (k + 1) * cw) / w, (y0 + (l + 1) * ch) / h]);
  return r;
}

/** Largura e altura de um JPEG lendo só o começo do arquivo. */
function tamanhoJpeg(arquivo) {
  let fd;
  try {
    fd = fs.openSync(arquivo, 'r');
    const b = Buffer.alloc(131072);
    const n = fs.readSync(fd, b, 0, b.length, 0);
    let i = 2;
    while (i + 9 < n) {
      if (b[i] !== 0xff) { i++; continue; }
      const t = b[i + 1];
      if (t >= 0xc0 && t <= 0xcf && t !== 0xc4 && t !== 0xc8 && t !== 0xcc) return { w: b.readUInt16BE(i + 7), h: b.readUInt16BE(i + 5) };
      i += 2 + b.readUInt16BE(i + 2);
    }
  } catch (e) { /* arquivo estranho */ } finally { if (fd !== undefined) fs.closeSync(fd); }
  return { w: 0, h: 0 };
}

module.exports = { ORIGINAL, PRONTA, tela, abrir, reduzir, jpeg, png, girar, recortar, cor, endireitar, acharCantos, acharCarta, acharCartasNaPagina, grade, tamanhoJpeg };
